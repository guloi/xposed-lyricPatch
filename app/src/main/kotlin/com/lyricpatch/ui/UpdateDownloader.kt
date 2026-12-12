package com.lyricpatch.ui

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * 应用内下载更新包：写到 cacheDir 里，下载完交给 FileProvider 安装。
 * 只下 .apk 附件，进度按已下载字节 / 总字节回调。
 */
object UpdateDownloader {

    /** @return 下载好的 apk；失败返回 null */
    suspend fun download(
        context: Context,
        url: String,
        onProgress: suspend (Float) -> Unit,
    ): File? = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = true
                setRequestProperty("Accept", "application/octet-stream")
                setRequestProperty("User-Agent", "LyricPatch/updater")
            }
            val code = conn.responseCode
            if (code !in 200..299) return@withContext null

            val total = conn.contentLengthLong.takeIf { it > 0L }
            val dir = File(context.cacheDir, "update").apply { mkdirs() }
            val file = File(dir, "lyricpatch.apk")
            conn.inputStream.use { input ->
                file.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
                    var lastReport = 0f
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        out.write(buf, 0, n)
                        done += n
                        if (total != null) {
                            val p = (done.toFloat() / total).coerceIn(0f, 1f)
                            if (p - lastReport >= 0.01f || done == total) {
                                lastReport = p
                                // 进度回调切回主线程，Compose 状态只在主线程写
                                withContext(Dispatchers.Main) { onProgress(p) }
                            }
                        }
                    }
                }
            }
            if (total != null) withContext(Dispatchers.Main) { onProgress(1f) }
            file.takeIf { it.length() > 0L }
        } catch (t: Throwable) {
            null
        } finally {
            runCatching { conn?.disconnect() }
        }
    }
}
