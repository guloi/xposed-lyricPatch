package com.lyricpatch.pages.dialog

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.lyricpatch.lib.BouncyTextButton
import com.lyricpatch.lib.DialogWindowSync
import com.lyricpatch.lib.rememberDialogMotion

@Composable
fun ClearLogsDialog(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val motion = rememberDialogMotion(onDismiss)
    AlertDialog(
        onDismissRequest = { motion.close() },
        modifier = motion.modifier,
        icon = { Icon(Icons.Outlined.Warning, contentDescription = null) },
        title = {
            DialogWindowSync(motion)
            Text("清空运行日志？")
        },
        text = {
            Text("App / hook 日志和崩溃记录都会删除，不能撤销。")
        },
        confirmButton = {
            BouncyTextButton(
                onClick = { motion.close(onConfirm) },
                colors = ButtonDefaults.textButtonColors(
                    contentColor = MaterialTheme.colorScheme.error,
                ),
            ) { Text("清空") }
        },
        dismissButton = {
            BouncyTextButton(onClick = { motion.close() }) { Text("取消") }
        },
    )
}
