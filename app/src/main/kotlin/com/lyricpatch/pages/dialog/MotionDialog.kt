package com.lyricpatch.pages.dialog

import com.lyricpatch.lib.DialogMotion
import com.lyricpatch.lib.DialogScrim
import com.lyricpatch.lib.dialogWindowOf
import com.lyricpatch.lib.imeBounce
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/**
 * 带键盘缓动的弹窗容器。
 *
 * 普通 Dialog 在键盘弹起时由窗口自己平移 / 缩放，位置是一下跳上去的；
 * 这里把窗口铺满全屏并关掉窗口自己的键盘避让（SOFT_INPUT_ADJUST_NOTHING），
 * 位移交给 [imeBounce]：按 IME 高度算偏移，用和全局一致的弹簧缓动抬上去。
 *
 * 全屏窗口下系统不再负责“点空白关闭”，所以自己铺一层透明遮罩处理。
 */
@Composable
fun MotionDialog(
    motion: DialogMotion,
    onDismissRequest: () -> Unit,
    wide: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        val view = LocalView.current
        val depth = DialogScrim.depth
        val ime = WindowInsets.ime.getBottom(LocalDensity.current)
        // 键盘弹出/收起时把弹窗窗口重新钉回全屏，避免遮罩只盖住上半截。
        LaunchedEffect(view, depth, ime) {
            // 弹窗的 window 不是一开始就有：Dialog 要等第一次组合之后才把窗口挂到 view 上，
            // 这时候 dialogWindowOf(view) 还是 null。以前只取一次，经常取空，
            // 结果就是窗口没被撑开、状态栏那一条永远不跟着变暗。
            var window = dialogWindowOf(view)
            var tries = 0
            while (window == null && tries < 10) {
                withFrameNanos { }
                window = dialogWindowOf(view)
                tries++
            }
            if (window == null) return@LaunchedEffect

            // 窗口别自己躲键盘，位置动画由下面的 imeBounce 负责
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING)
            // 顶层弹窗用窗口 dim 压暗下面那层弹窗，避免键盘/窗口高度变化时遮罩漏边。
            window.setDimAmount(if (depth > 1) 0.6f else 0f)
            // 弹窗窗口默认被系统栏挤在“内容区”里，遮罩只能盖住状态栏下面那一块。
            // 让窗口按整块屏幕布局，遮罩才能连状态栏、导航栏一起压暗；
            // 里面的卡片再用 safeDrawing 内边距躲开系统栏，别被状态栏压住。
            window.addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN)
            window.setLayout(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
            )
            // Compose 后面还可能再 setLayout 一次，等它画完再钉一遍
            withFrameNanos { }
            window.setLayout(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
            )
        }
        Box(Modifier.fillMaxSize()) {
            // 叠了两层弹窗时，Activity 层的遮罩在第一层弹窗后面，压不暗第一层；
            // 上层弹窗自己铺一层遮罩，让取色器和数值输入弹窗有清楚的前后层次。
            if (DialogScrim.depth > 1) {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)))
            }
            // 变暗交给 Activity 层的 DialogScrimOverlay：弹窗窗口盖不到状态栏那一条。
            // 这里只留“点空白关闭”的透明层
            Box(
                Modifier.fillMaxSize().pointerInput(Unit) {
                    detectTapGestures { onDismissRequest() }
                },
            )
            Box(
                Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = 24.dp, vertical = 24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    modifier = Modifier
                        .widthIn(max = 560.dp)
                        // 和之前 AlertDialog 的宽度接近：屏幕两边留白，别铺满。
                        // 编辑器这类要拖曲线的弹窗用 wide，占满大半屏幕。
                        .fillMaxWidth(if (wide) 0.94f else 0.72f)
                        .imeBounce()
                        .then(motion.modifier)
                        // 卡片范围里的空白点按不要漏到遮罩上，否则点卡片空处会误关闭
                        .pointerInput(Unit) { detectTapGestures { } },
                    shape = MaterialTheme.shapes.extraLarge,
                    // 用基础 surface，不加 tonal elevation：弹窗底色和之前一样偏深
                    color = MaterialTheme.colorScheme.surface,
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 20.dp),
                        content = content,
                    )
                }
            }
        }
    }
}
