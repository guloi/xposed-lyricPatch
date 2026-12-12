package com.lyricpatch.lib

import android.view.WindowManager
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider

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
        LaunchedEffect(view) {
            // 窗口别自己躲键盘，位置动画由下面的 imeBounce 负责
            (view.parent as? DialogWindowProvider)?.window?.setSoftInputMode(
                WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING,
            )
        }
        Box(Modifier.fillMaxSize()) {
            // 遮罩：只负责“点空白关闭”，视觉上的变暗还是窗口的 dim
            Box(
                Modifier.fillMaxSize().pointerInput(Unit) {
                    detectTapGestures { onDismissRequest() }
                },
            )
            Box(
                Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    modifier = Modifier
                        .widthIn(max = 560.dp)
                        // 和之前 AlertDialog 的宽度接近：屏幕两边留白，别铺满
                        .fillMaxWidth(0.72f)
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
