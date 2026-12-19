package com.lyricpatch.ui

import android.graphics.Rect
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback

/**
 * 设置页的返回动画。
 *
 * 系统预测性返回开关不是每个 ROM 都打开，所以这里除了接系统事件，还在窗口边缘
 * 自己检测左右滑动手势，并合成 [BackEventCompat] 交给 AndroidX OnBackPressedDispatcher。
 * 这样即使系统完全不发 progress，AndroidX 的 handleOnBackProgressed 也能收到进度。
 */
abstract class PredictiveBackActivity : ComponentActivity() {
    private var predictive = false
    private var finishing = false

    private var tracking = false
    private var claimed = false
    private var backStarted = false
    private var startX = 0f
    private var startY = 0f
    private var edge = BackEventCompat.EDGE_LEFT
    private var touchSlop = 0f
    private var edgePx = 0f
    private var bottomGuard = 0f

    private val backCallback = object : OnBackPressedCallback(true) {
        override fun handleOnBackStarted(backEvent: BackEventCompat) {
            if (finishing) return
            predictive = true
            val content = contentView() ?: return
            content.animate().cancel()
            applyProgress(content, 0f)
        }

        override fun handleOnBackProgressed(backEvent: BackEventCompat) {
            if (finishing) return
            predictive = true
            val content = contentView() ?: return
            applyProgress(content, backEvent.progress.coerceIn(0f, 1f))
        }

        override fun handleOnBackCancelled() {
            predictive = false
            if (finishing) return
            val content = contentView() ?: return
            content.animate().cancel()
            content.animate()
                .translationX(0f)
                .alpha(1f)
                .setDuration(140L)
                .start()
        }

        override fun handleOnBackPressed() {
            if (finishing) return
            if (predictive) {
                predictive = false
                finishPredictive()
            } else {
                finishPage()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        touchSlop = ViewConfiguration.get(this).scaledTouchSlop.toFloat()
        edgePx = 24f * resources.displayMetrics.density
        bottomGuard = 48f * resources.displayMetrics.density
        // 立刻加入，避免 Compose 子页面的返回回调后加入反而被这里抢走。
        onBackPressedDispatcher.addCallback(backCallback)
        installGestureExclusions()
    }

    override fun onDestroy() {
        backCallback.remove()
        super.onDestroy()
    }

    private fun installGestureExclusions() {
        val decor = window.decorView
        decor.addOnLayoutChangeListener { view, _, _, _, _, _, _, _, _ ->
            updateGestureExclusions(view)
        }
        decor.post { updateGestureExclusions(decor) }
    }

    /** 把左右边缘让给本类自己做手势，否则系统会把触摸吃掉。 */
    private fun updateGestureExclusions(view: View) {
        val width = view.width
        val height = view.height
        if (width <= 0 || height <= 0) return
        val side = edgePx.toInt().coerceAtLeast(1)
        val bottom = (height - bottomGuard.toInt()).coerceAtLeast(0)
        if (bottom <= 0) return
        view.systemGestureExclusionRects = mutableListOf(
            Rect(0, 0, side, bottom),
            Rect((width - side).coerceAtLeast(0), 0, width, bottom),
        )
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                resetTracking()
                val width = window.decorView.width
                val height = window.decorView.height
                val x = ev.x
                val y = ev.y
                if (width > 0 && height > 0 && ev.pointerCount == 1 &&
                    y <= height - bottomGuard &&
                    (x <= edgePx || x >= width - edgePx)
                ) {
                    tracking = true
                    startX = x
                    startY = y
                    edge = if (x <= edgePx) BackEventCompat.EDGE_LEFT
                    else BackEventCompat.EDGE_RIGHT
                    // 先正常发给页面，保留边缘处的点击；返回 true 保证后续 MOVE 还能收到。
                    super.dispatchTouchEvent(ev)
                    return true
                }
                return super.dispatchTouchEvent(ev)
            }

            MotionEvent.ACTION_MOVE -> {
                if (tracking) {
                    if (ev.pointerCount > 1) {
                        if (claimed) onBackPressedDispatcher.dispatchOnBackCancelled()
                        resetTracking()
                        return super.dispatchTouchEvent(ev)
                    }
                    val x = ev.x
                    val y = ev.y
                    if (!claimed) {
                        val dx = x - startX
                        val dy = y - startY
                        val toward = if (edge == BackEventCompat.EDGE_LEFT) dx else -dx
                        if (toward > touchSlop && kotlin.math.abs(dx) > kotlin.math.abs(dy) * 1.2f) {
                            claimed = true
                            cancelChildGesture(ev)
                            startBack(x, y)
                        }
                    }
                    if (claimed) {
                        val toward = if (edge == BackEventCompat.EDGE_LEFT) x - startX else startX - x
                        val progress = (toward / (window.decorView.width * 0.65f))
                            .coerceIn(0f, 1f)
                        onBackPressedDispatcher.dispatchOnBackProgressed(
                            BackEventCompat(x, y, progress, edge),
                        )
                        return true
                    }
                }
                return super.dispatchTouchEvent(ev)
            }

            MotionEvent.ACTION_UP -> {
                if (tracking) {
                    val x = ev.x
                    val y = ev.y
                    val wasClaimed = claimed
                    if (wasClaimed) {
                        val toward = if (edge == BackEventCompat.EDGE_LEFT) x - startX else startX - x
                        val progress = (toward / (window.decorView.width * 0.65f))
                            .coerceIn(0f, 1f)
                        resetTracking()
                        if (progress >= 0.22f) {
                            onBackPressedDispatcher.onBackPressed()
                        } else {
                            onBackPressedDispatcher.dispatchOnBackCancelled()
                        }
                        return true
                    }
                    resetTracking()
                }
                return super.dispatchTouchEvent(ev)
            }

            MotionEvent.ACTION_CANCEL -> {
                if (claimed) onBackPressedDispatcher.dispatchOnBackCancelled()
                resetTracking()
                return super.dispatchTouchEvent(ev)
            }
        }
        return super.dispatchTouchEvent(ev)
    }

    private fun startBack(x: Float, y: Float) {
        if (backStarted) return
        backStarted = true
        onBackPressedDispatcher.dispatchOnBackStarted(
            BackEventCompat(x, y, 0f, edge),
        )
    }

    private fun cancelChildGesture(ev: MotionEvent) {
        val cancel = MotionEvent.obtain(ev)
        cancel.setAction(MotionEvent.ACTION_CANCEL)
        super.dispatchTouchEvent(cancel)
        cancel.recycle()
    }

    private fun resetTracking() {
        tracking = false
        claimed = false
        backStarted = false
        startX = 0f
        startY = 0f
    }

    /** 页面里的返回按钮/完成按钮走这里。 */
    protected fun finishPage() {
        if (finishing) return
        val content = contentView()
        if (content == null || !UiPrefs.pageTransition) {
            finishing = true
            finish()
            return
        }
        finishing = true
        content.animate().cancel()
        finishWithAnimation(content, 200L)
    }

    private fun finishPredictive() {
        if (finishing) return
        finishing = true
        val content = contentView()
        if (content == null) {
            finishWithoutTransition()
            return
        }
        content.animate().cancel()
        finishWithAnimation(content, 120L)
    }

    private fun finishWithAnimation(content: View, duration: Long) {
        content.animate()
            .translationX(content.width * 0.12f)
            .alpha(0f)
            .setDuration(duration)
            .withEndAction { finishWithoutTransition() }
            .start()
    }

    private fun finishWithoutTransition() {
        // 自己已经播完动画，不再让系统叠一层关闭过渡。
        overrideActivityTransition(android.app.Activity.OVERRIDE_TRANSITION_CLOSE, 0, 0)
        finish()
    }

    private fun applyProgress(content: View, progress: Float) {
        content.translationX = content.width * 0.12f * progress
        content.alpha = 1f - progress * 0.9f
    }

    private fun contentView(): View? = findViewById(android.R.id.content)
}
