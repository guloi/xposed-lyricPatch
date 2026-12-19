package com.lyricpatch.lib.debug

import android.content.Context
import androidx.compose.runtime.mutableStateListOf
import org.json.JSONObject
import java.io.File

/** 一条运行日志；UI 默认折叠，点开后显示完整文本。 */
data class AppLogEntry(
    val id: Long,
    val time: Long,
    val level: String,
    val message: String,
    val source: String = "app",
)

/**
 * App 内运行日志。
 *
 * 只保留最近 80 条，JSON Lines 追加写入私有目录；超过 80 条时自动裁剪旧日志。
 * hook 报活、崩溃和配置错误都会记进去；SystemUI 的详细调试日志仍在 logcat。
 */
object AppLog {

    private const val FILE_NAME = "app_logs.jsonl"
    private const val MAX_ENTRIES = 80
    private const val TRIM_SLACK = 0
    private const val MAX_MESSAGE = 16_000
    private val lock = Any()

    private var file: File? = null
    private var loaded = false
    private var nextId = 1L
    private var fileCount = 0

    val entries = mutableStateListOf<AppLogEntry>()

    fun ensureLoaded(context: Context) {
        synchronized(lock) {
            if (loaded) return
            loaded = true
            val target = File(context.applicationContext.filesDir, FILE_NAME)
            file = target
            if (!target.isFile) return
            val parsed = runCatching {
                target.readLines().mapNotNull { parseEntry(it) }
            }.getOrDefault(emptyList())
            // 旧版本每次报活都会写一条“已连接”，升级时顺手清掉这堆噪声。
            val filtered = parsed.filterNot {
                it.source == "app" && it.message.startsWith("SystemUI hook 已连接")
            }
            // provider 短暂不可用时 hook 会连续发相同警告，只留第一条。
            val kept = ArrayList<AppLogEntry>(filtered.size)
            for (entry in filtered) {
                val last = kept.lastOrNull()
                if (last != null && isRepeatedHook(last, entry)) continue
                kept.add(entry)
            }
            val limited = kept.takeLast(MAX_ENTRIES)
            // 日志 id 只保留 1..80，不随运行时间无限递增；载入旧文件时顺手重排。
            val reindexed = limited.mapIndexed { index, entry ->
                if (entry.id == index + 1L) entry else entry.copy(id = index + 1L)
            }
            val idsChanged = kept.size != limited.size ||
                limited.zip(reindexed).any { (old, new) -> old.id != new.id }
            fileCount = reindexed.size
            entries.clear()
            entries.addAll(reindexed)
            nextId = if (entries.size >= MAX_ENTRIES) 1L else entries.size.toLong() + 1L
            if (kept.size != parsed.size || idsChanged) rewriteLocked()
        }
    }

    fun info(message: String) = record("info", "app", message, System.currentTimeMillis())

    fun warn(message: String) = record("warn", "app", message, System.currentTimeMillis())

    fun error(message: String) = record("error", "app", message, System.currentTimeMillis())

    fun crash(message: String) = record("crash", "app", message, System.currentTimeMillis())

    /** 清空全部运行日志（内存和磁盘）。 */
    fun clear() {
        synchronized(lock) {
            entries.clear()
            nextId = 1L
            fileCount = 0
            val target = file ?: return
            runCatching {
                target.parentFile?.mkdirs()
                target.writeText("")
            }
        }
    }

    /** SystemUI hook 随报活一起送来的日志。 */
    fun hook(level: String, time: Long, message: String) {
        record(level.ifBlank { "info" }, "hook", message, if (time > 0L) time else System.currentTimeMillis())
    }

    private fun record(level: String, source: String, message: String, time: Long) {
        synchronized(lock) {
            val text = message.take(MAX_MESSAGE)
            val previous = entries.lastOrNull()
            if (source == "hook" && previous != null &&
                isRepeatedHook(previous, AppLogEntry(0L, time, level, text, source))
            ) {
                return
            }
            val entry = AppLogEntry(
                id = nextId,
                time = time,
                level = level,
                message = text,
                source = source,
            )
            nextId = (nextId % MAX_ENTRIES) + 1L
            entries.add(entry)
            while (entries.size > MAX_ENTRIES) entries.removeAt(0)
            appendLocked(entry)
            if (fileCount > MAX_ENTRIES + TRIM_SLACK) rewriteLocked()
        }
    }

    private fun appendLocked(entry: AppLogEntry) {
        val target = file ?: return
        runCatching {
            target.parentFile?.mkdirs()
            target.appendText(entry.toJson().toString() + "\n", Charsets.UTF_8)
            fileCount++
        }
    }

    private fun rewriteLocked() {
        val target = file ?: return
        runCatching {
            target.parentFile?.mkdirs()
            target.bufferedWriter(Charsets.UTF_8).use { writer ->
                entries.forEach { writer.write(it.toJson().toString()); writer.newLine() }
            }
            fileCount = entries.size
        }
    }

    private fun isRepeatedHook(a: AppLogEntry, b: AppLogEntry): Boolean {
        if (a.source != "hook" || b.source != "hook") return false
        if (a.level != b.level || a.message != b.message) return false
        return kotlin.math.abs(a.time - b.time) <= 10_000L
    }

    private fun parseEntry(line: String): AppLogEntry? = runCatching {
        if (line.isBlank()) return@runCatching null
        val o = JSONObject(line)
        val message = o.optString("msg", "")
        if (message.isEmpty()) return@runCatching null
        AppLogEntry(
            id = o.optLong("id", 0L),
            time = o.optLong("at", 0L),
            level = o.optString("level", "info"),
            message = message,
            source = o.optString("source", "app"),
        )
    }.getOrNull()

    private fun AppLogEntry.toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("at", time)
        put("level", level)
        put("msg", message)
        put("source", source)
    }
}
