package com.lyricpatch.ui

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import com.lyricpatch.lib.debug.AppLog
import java.io.File

/**
 * 模块 App ↔ SystemUI 的配置通道，另外兼一个“心跳”接口。
 *
 *  - read   ：SystemUI 侧的 hook 来拿配置文本（JSON；没有 JSON 时退回旧 conf）
 *  - report ：hook 装上了 / 收到 ping 时回写一次，界面拿它显示“已启用”
 *  - status ：（可选）读当前报活信息
 *
 * 内容只有歌词源 / 开关，不含隐私，所以没设权限（设了 SystemUI 也拿不到）。
 */
class ConfigProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        val reply = Bundle()
        when (method) {
            ConfigStore.METHOD_READ -> read(reply)
            ConfigStore.METHOD_REPORT -> {
                val ctx = context
                val previousVersion = lastReportVersion
                val previousAt = lastReportAt
                lastReportAt = SystemClock.elapsedRealtime()
                lastReportVersion = extras?.getString("version").orEmpty()
                if (ctx != null && extras != null && extras.containsKey("cover")) {
                    CoverSeedStore.update(ctx, extras.getInt("cover", 0))
                }
                if (ctx != null) {
                    AppLog.ensureLoaded(ctx)
                    if (previousAt == 0L || previousVersion != lastReportVersion) {
                        AppLog.info("SystemUI hook 已连接 v" + lastReportVersion.ifBlank { "?" })
                    }
                    extras?.getStringArray("logs")?.forEach { line ->
                        val parts = line.split('|', limit = 3)
                        if (parts.size == 3) {
                            AppLog.hook(
                                level = parts[0],
                                time = parts[1].toLongOrNull() ?: 0L,
                                message = parts[2],
                            )
                        }
                    }
                }
                reply.putBoolean("ok", true)
            }
            ConfigStore.METHOD_STATUS -> {
                reply.putBoolean("ok", true)
                reply.putLong("at", lastReportAt)
                reply.putString("version", lastReportVersion)
            }
            else -> reply.putBoolean("ok", false)
        }
        return reply
    }

    private fun read(reply: Bundle) {
        val ctx = context
        if (ctx == null) {
            reply.putBoolean("ok", false)
            return
        }
        val raw = ConfigStore.rawText(ctx)
        reply.putBoolean("ok", true)
        reply.putString("text", raw.text)
        reply.putLong("mtime", raw.mtime)
        reply.putString("format", if (raw.json) "json" else "conf")
    }

    /**
     * 自定义字体：SystemUI 侧的 hook 通过 content://.../font 拿字体字节，
     * 复制到自己的缓存目录后再 Typeface.createFromFile。
     */
    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? {
        val ctx = context ?: return null
        if (uri.lastPathSegment == ConfigStore.FONT_PATH) {
            val file = File(ctx.filesDir, ConfigStore.FONT_FILE)
            if (file.exists() && file.length() > 0L) {
                return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            }
        }
        return super.openFile(uri, mode)
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? = null

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = 0

    companion object {
        /** hook 侧最近一次报活的时间（elapsedRealtime，同一台机器可比） */
        @Volatile
        var lastReportAt: Long = 0L
            private set

        @Volatile
        var lastReportVersion: String = ""
            private set
    }
}
