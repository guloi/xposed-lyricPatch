package com.lyricpatch.pages.dialog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.lyricpatch.lib.BouncyTextButton
import com.lyricpatch.lib.bouncyTextField
import com.lyricpatch.lib.rememberDialogMotion
import com.lyricpatch.lib.touchDebug

@Composable
fun NumberInputDialog(
    title: String,
    subtitle: String?,
    initial: Int,
    min: Int,
    max: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    var text by remember {
        mutableStateOf(
            TextFieldValue(
                text = initial.toString(),
                selection = TextRange(0, initial.toString().length),
            )
        )
    }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    val parsed = text.text.trim().toIntOrNull()
    val valid = parsed != null && parsed in min..max

    val motion = rememberDialogMotion(onDismiss)
    MotionDialog(motion = motion, onDismissRequest = { motion.close() }) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            modifier = Modifier.fillMaxWidth().touchDebug().focusRequester(focusRequester)
                .bouncyTextField(),
            singleLine = true,
            isError = text.text.isNotBlank() && !valid,
            shape = MaterialTheme.shapes.medium,
            keyboardOptions = KeyboardOptions(
                keyboardType = if (min < 0) KeyboardType.Text else KeyboardType.Number,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(
                onDone = {
                    parsed?.takeIf { it in min..max }?.let { value ->
                        motion.close { onConfirm(value) }
                    }
                },
            ),
            supportingText = {
                Text(
                    if (valid) "范围 $min–$max" else "请输入 $min–$max 之间的整数",
                    style = MaterialTheme.typography.bodySmall,
                )
            },
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BouncyTextButton(onClick = { motion.close() }) { Text("取消") }
            Spacer(Modifier.width(8.dp))
            BouncyTextButton(
                enabled = valid,
                onClick = {
                    parsed?.let { value -> motion.close { onConfirm(value) } }
                },
            ) { Text("确定") }
        }
    }
}
