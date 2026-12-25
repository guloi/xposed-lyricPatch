package com.lyricpatch.ui

import com.lyricpatch.lib.GithubApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/**
 * 查 GitHub 上的版本有没有更新。
 *
 * - 正式版：tag 里带 versionCode（如 v5.14(145)）就比 code，
 *   没有括号才退回比对 versionName
 * - ci：ci 是个会被反复覆盖的预发布，没有版本号可比，
 *   只能拿它的 updated_at 和「当前 APK 的安装时间」比，安装之后又有 push 就算有新版
 */
object UpdateChecker {

    /** ci 发布正文里的 versionCode */
    private val RE_VERSION_CODE = Regex("versionCode\\s*[:：]\\s*(\\d+)")

    /** 正式版 tag 可能带 versionCode：v5.14(145) */
    private val RE_TAG_VERSION = Regex("""^[vV]?(\d+(?:\.\d+)*)""")
    private val RE_TAG_CODE = Regex("""\((\d+)\)""")

    data class Release(
        val tag: String,
        val pageUrl: String,
        /** 发布正文（GitHub release body），当更新日志用 */
        val body: String = "",
        /** 第一个 .apk 附件的下载地址，没有就 null */
        val apkUrl: String? = null,
    ) {
        val isCi: Boolean get() = tag == "ci"
    }

    /** 发布里的 .apk 附件：优先 arm64-v8a，其次第一个 */
    private fun pickApk(o: JSONObject): String? {
        val assets = o.optJSONArray("assets") ?: return null
        var fallback: String? = null
        for (i in 0 until assets.length()) {
            val a = assets.optJSONObject(i) ?: continue
            val name = a.optString("name", "")
            if (!name.endsWith(".apk", ignoreCase = true)) continue
            val url = a.optString("browser_download_url", "")
            if (url.isEmpty()) continue
            if (name.contains("arm64", ignoreCase = true)) return url
            if (fallback == null) fallback = url
        }
        return fallback
    }

    /** 有更新才返回，否则 null */
    suspend fun check(current: String, currentCode: Long, installedAt: Long,
                      includeCi: Boolean): Release? = withContext(Dispatchers.IO) {
        if (includeCi) {
            val ci = checkCi(current, currentCode, installedAt)
            if (ci != null) return@withContext ci
        }
        checkLatest(current, currentCode)
    }

    private fun checkLatest(current: String, currentCode: Long): Release? {
        val json = getJson(GithubApi.LATEST, current) ?: return null
        return runCatching {
            val o = JSONObject(json)
            val tag = o.optString("tag_name", "")
            val page = o.optString("html_url", "")
            if (tag.isEmpty() || page.isEmpty()) return@runCatching null
            val body = o.optString("body", "")
            val apk = pickApk(o)

            val version = RE_TAG_VERSION.find(tag)?.groupValues?.getOrNull(1).orEmpty()
            val code = RE_TAG_CODE.find(tag)?.groupValues?.getOrNull(1)?.toLongOrNull()

            // tag 里的 versionCode 最准；没有才退回比较版本名。
            // v5.14(145) 不能按 5.14(145) 这种版本名去比，会误报。
            val newer = when {
                code != null && currentCode > 0L -> code > currentCode
                version.isNotEmpty() -> isNewer(version, current)
                else -> false
            }
            if (newer) Release(tag, page, body, apk) else null
        }.getOrNull()
    }

    /** ci 构建正文里带着 versionCode，比数字最准 */
    private fun checkCi(current: String, currentCode: Long, installedAt: Long): Release? {
        val json = getJson(GithubApi.LIST, current) ?: return null
        return runCatching {
            val arr = JSONArray(json)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                // 不只看 tag：CI 构建是 prerelease、名字为「CI 构建」或 tag 为空。
                val tag = o.optString("tag_name", "")
                val name = o.optString("name", "")
                if (!o.optBoolean("prerelease", false) && tag.isNotEmpty() &&
                    !tag.equals("ci", ignoreCase = true) && name != "CI 构建"
                ) continue
                val page = o.optString("html_url", "")
                if (page.isEmpty()) return null
                val body = o.optString("body", "")
                val apk = pickApk(o)

                val code = RE_VERSION_CODE
                    .find(o.optString("body", ""))?.groupValues?.getOrNull(1)?.toLongOrNull()
                if (code != null) {
                    return if (currentCode > 0L && code > currentCode) {
                        Release("ci", page, body, apk)
                    } else {
                        null
                    }
                }

                // 旧构建正文里没写 versionCode：退回 updated_at 比安装时间
                val updated = parseIso(o.optString("updated_at", ""))
                return if (installedAt > 0L && updated > installedAt) {
                    Release("ci", page, body, apk)
                } else {
                    null
                }
            }
            null
        }.getOrNull()
    }

    private fun getJson(url: String, current: String): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "LyricPatch/$current")
            }
            conn.inputStream.bufferedReader().use { it.readText() }
        } catch (t: Throwable) {
            null
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    private fun parseIso(text: String): Long {
        if (text.isEmpty()) return 0L
        return runCatching {
            val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
            fmt.timeZone = TimeZone.getTimeZone("UTC")
            fmt.parse(text)?.time ?: 0L
        }.getOrDefault(0L)
    }

    /** a 是否比 b 新：按 . 分段比数字，非数字段按字符串比 */
    fun isNewer(a: String, b: String): Boolean {
        val left = a.split('.', '-', '_')
        val right = b.split('.', '-', '_')
        for (i in 0 until maxOf(left.size, right.size)) {
            val x = left.getOrNull(i)?.toIntOrNull()
            val y = right.getOrNull(i)?.toIntOrNull()
            if (x != null && y != null) {
                if (x != y) return x > y
            } else {
                val sx = left.getOrNull(i).orEmpty()
                val sy = right.getOrNull(i).orEmpty()
                if (sx != sy) return sx > sy
            }
        }
        return false
    }
}
