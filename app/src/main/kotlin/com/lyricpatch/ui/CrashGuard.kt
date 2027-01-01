package com.lyricpatch.ui

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.lyricpatch.R
import com.lyricpatch.lib.ConfKeys
import com.lyricpatch.lib.debug.AppLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * SystemUI 崩溃记录。
 *
 * 模块侧在 SystemUI 崩溃时发一条广播（见 LyricPatchModule 的崩溃钩子），
 * 这里负责：落一份日志、把总开关关掉、发通知。
 * 日志文件在 App 私有目录，下次打开 App（或从后台切回来）时 MainPage 取走并弹出来。
 */
object SystemUiCrashStore {

    private const val FILE = "systemui_crash.log"

    private fun file(context: Context) = File(context.filesDir, FILE)

    /** 取走并删除日志；没有就返回 null */
    fun take(context: Context): String? = runCatching {
        val f = file(context)
        if (!f.exists()) return null
        val text = f.readText()
        f.delete()
        text.ifBlank { null }
    }.getOrNull()

    fun save(context: Context, text: String) {
        runCatching {
            file(context).writeText(text.take(200_000))
        }
    }
}

/** SystemUI 崩溃广播的接收器：写日志、关总开关、发通知 */
class CrashGuardReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_CRASH) return
        val stack = intent.getStringExtra(EXTRA_STACK).orEmpty()
        val thread = intent.getStringExtra(EXTRA_THREAD).orEmpty()
        val at = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).format(Date())
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val text = "时间：$at\n线程：$thread\n\n$stack"
                SystemUiCrashStore.save(context, text)
                AppLog.ensureLoaded(context)
                AppLog.error("SystemUI 崩溃\n$text")
                disableModule(context)
                notifyCrash(context, stack)
                // 已经在 App 里的话立刻弹出来，不用等切后台再回来
                runCatching {
                    context.sendBroadcast(Intent(ACTION_LOGGED).setPackage(context.packageName))
                }
            } finally {
                pending.finish()
            }
        }
    }

    /** 崩溃后先把总开关关掉，SystemUI 重启后模块就是惰性的，不会再崩一次 */
    private fun disableModule(context: Context) {
        runCatching {
            val values = ConfigStore.load(context).values.toMutableMap()
            if (values[ConfKeys.ENABLED] == "false") return
            values[ConfKeys.ENABLED] = "false"
            ConfigStore.save(context, values)
        }
    }

    private fun notifyCrash(context: Context, stack: String) {
        runCatching {
            if (ContextCompat.checkSelfPermission(
                    context, Manifest.permission.POST_NOTIFICATIONS,
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                return
            }
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, "崩溃保护", NotificationManager.IMPORTANCE_HIGH),
            )
            val open = Intent(context, HomeActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            val pending = PendingIntent.getActivity(
                context, 1, open,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val notification = NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle("SystemUI 崩溃了!")
                .setContentText("已自动关闭 LyricPatch 总开关，点开看崩溃日志")
                .setStyle(
                    NotificationCompat.BigTextStyle()
                        .bigText(stack.take(300).ifBlank { "没有拿到崩溃堆栈" }),
                )
                .setAutoCancel(true)
                .setContentIntent(pending)
                .build()
            manager.notify(NOTIFY_ID, notification)
        }
    }

    companion object {
        const val ACTION_CRASH = "com.lyricpatch.SYSTEMUI_CRASH"
        const val ACTION_LOGGED = "com.lyricpatch.CRASH_LOGGED"
        const val EXTRA_STACK = "stack"
        const val EXTRA_THREAD = "thread"
        private const val CHANNEL = "crash_guard"
        private const val NOTIFY_ID = 1001
    }
}
