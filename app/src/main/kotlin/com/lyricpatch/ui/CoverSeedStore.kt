package com.lyricpatch.ui

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.lyricpatch.core.CoverMonet

/**
 * SystemUI 算出的歌曲封面种子色。
 *
 * 只在换歌时通过 ConfigProvider 的 report 通道写进来；App 预览用同一个种子色
 * 重新生成莫奈主/辅/三色，保证状态栏脚本和预览一致。
 */
object CoverSeedStore {

    private const val PREFS = "cover_monet"
    private const val KEY_SEED = "seed"
    private val MAIN = Handler(Looper.getMainLooper())

    var seed by mutableIntStateOf(CoverMonet.DEFAULT_SEED)
        private set

    @Volatile
    private var loaded = false

    fun ensureLoaded(context: Context) {
        if (loaded) return
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val saved = prefs.getInt(KEY_SEED, CoverMonet.DEFAULT_SEED)
        seed = if (saved == 0) CoverMonet.DEFAULT_SEED else saved
        loaded = true
    }

    fun update(context: Context, value: Int) {
        ensureLoaded(context)
        val safe = if (value == 0) CoverMonet.DEFAULT_SEED else value
        if (safe == seed) return
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.edit().putInt(KEY_SEED, safe).apply()
        if (Looper.myLooper() == Looper.getMainLooper()) {
            seed = safe
        } else {
            MAIN.post { seed = safe }
        }
    }
}
