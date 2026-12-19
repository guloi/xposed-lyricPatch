package com.lyricpatch.pages.dialog

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import com.lyricpatch.lib.BouncyTextButton
import com.lyricpatch.lib.DialogWindowSync
import com.lyricpatch.lib.rememberDialogMotion

@Composable
fun CrashLogDialog(
    title: String,
    text: String,
    onDismiss: () -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    val motion = rememberDialogMotion(onDismiss)
    AlertDialog(
        onDismissRequest = { motion.close() },
        modifier = motion.modifier,
        confirmButton = {
            BouncyTextButton(onClick = { motion.close() }) { Text("知道了") }
        },
        dismissButton = {
            BouncyTextButton(
                onClick = {
                    motion.close {
                        clipboard.setText(AnnotatedString(text))
                    }
                },
            ) { Text("复制") }
        },
        title = {
            DialogWindowSync(motion)
            Text(title)
        },
        text = {
            Text(
                text,
                style = MaterialTheme.typography.bodySmall
                    .copy(fontFamily = FontFamily.Monospace),
                modifier = Modifier.verticalScroll(rememberScrollState()),
            )
        },
    )
}
