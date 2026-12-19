package com.lyricpatch.pages.anim

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.lyricpatch.lib.PageAction
import com.lyricpatch.lib.PageActionRow
import com.lyricpatch.lib.bouncyTextField
import com.lyricpatch.lib.custom.CustomAnim
import org.json.JSONObject

@Composable
internal fun JsonPage(
    text: String,
    error: String?,
    onChange: (String) -> Unit,
    onFromList: () -> Unit,
    onCancel: () -> Unit,
    onApply: () -> Unit,
) {
    Column(Modifier.fillMaxSize().imePadding()) {
        Text(
            "数组里每条字段：name, dx, dy, scale, alpha, rotation, ms, delay, pivotX, pivotY, easing；缓动用 bezier、exprs、exprMode 时也照样保留。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp),
        )
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = text,
            onValueChange = onChange,
            modifier = Modifier.fillMaxWidth().weight(1f).padding(horizontal = 20.dp)
                .bouncyTextField(),
            textStyle = TextStyle(fontFamily = FontFamily.Monospace),
        )
        if (error != null) {
            Spacer(Modifier.height(6.dp))
            Text(
                error,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
        }
        PageActionRow(
            actions = listOf(
                PageAction("从列表生成", onClick = onFromList),
                PageAction("取消", onClick = onCancel),
                PageAction("应用", onClick = onApply),
            ),
            spacing = 4.dp,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        )
    }
}

/** 导入/粘贴：数组、单个对象、{"anims":[...]} 都认 */
internal fun parseImport(text: String): List<CustomAnim> {
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return emptyList()
    if (trimmed.startsWith("[")) return CustomAnim.parse(trimmed)
    return runCatching {
        val obj = JSONObject(trimmed)
        val array = obj.optJSONArray("anims") ?: obj.optJSONArray("custom_anims")
        if (array != null) {
            CustomAnim.parse(array.toString())
        } else {
            listOfNotNull(CustomAnim.fromJson(obj))
        }
    }.getOrElse { emptyList() }
}
