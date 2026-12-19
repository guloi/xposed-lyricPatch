package com.lyricpatch.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.mutableIntStateOf
import com.lyricpatch.lib.debug.CrashLogger
import com.lyricpatch.lib.debug.AppLog
import com.lyricpatch.pages.home.MainPage

/**
 * App 主界面容器：底部导航在 [MainPage] 里，首页与设置分类共用这一个 Activity。
 *
 * onResume 递增 reloadKey，从分类设置页返回时重新读一次配置；
 * 首次 onResume 不递增，交给 MainPage 的初次加载。
 */
class HomeActivity : PredictiveBackActivity() {

    private val reloadKey = mutableIntStateOf(0)
    private var firstResume = true

    private val notifyPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        CrashLogger.install(this)
        runCatching {
            val version = packageManager.getPackageInfo(packageName, 0).versionName ?: "?"
            AppLog.info("App 启动 v$version")
        }
        askNotificationPermission()
        UiPrefs.load(this)
        setContent {
            LyricPatchTheme {
                Box(
                    Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
                ) {
                    MainPage(reloadKey = reloadKey.intValue)
                }
            }
        }
    }

    /** 崩溃保护要发通知，Android 13+ 得先要权限；拒绝也不影响崩溃日志和总开关 */
    private fun askNotificationPermission() {
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
            == PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        runCatching { notifyPermission.launch(Manifest.permission.POST_NOTIFICATIONS) }
    }

    override fun onResume() {
        super.onResume()
        if (firstResume) {
            firstResume = false
        } else {
            reloadKey.intValue++
        }
    }
}
