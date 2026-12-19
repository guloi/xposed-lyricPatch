package com.lyricpatch.pages.highlight

import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lyricpatch.lib.bouncyTextField

/**
 * 脚本编辑器：左侧行号、注释标灰；长行不折行，改为横向滚动，
 * 避免视觉换行和逻辑行号混在一起。
 */
@Composable
internal fun ScriptEditor(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    errorLine: Int = 0,
) {
    val codeStyle = MaterialTheme.typography.bodyMedium.copy(
        fontFamily = FontFamily.Monospace,
        lineHeight = 22.sp,
    )
    val commentColor = MaterialTheme.colorScheme.outline
    val lineCount = value.count { it == '\n' } + 1
    val errorColor = MaterialTheme.colorScheme.error
    val lineNumbers = remember(lineCount, errorLine, errorColor) {
        buildAnnotatedString {
            for (line in 1..lineCount) {
                if (line > 1) append('\n')
                if (line == errorLine) {
                    withStyle(SpanStyle(color = errorColor)) { append(line.toString()) }
                } else {
                    append(line.toString())
                }
            }
        }
    }
    val transformation = remember(commentColor) { CommentTransformation(commentColor) }
    val horizontal = rememberScrollState()

    Column(modifier) {
        Text(
            "脚本",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 12.dp, bottom = 4.dp),
        )
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 130.dp)
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(4.dp))
                .padding(vertical = 12.dp)
                .bouncyTextField(),
        ) {
            Text(
                lineNumbers,
                style = codeStyle,
                color = MaterialTheme.colorScheme.outline,
                textAlign = TextAlign.End,
                modifier = Modifier.width(34.dp).padding(start = 4.dp, end = 8.dp),
            )
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                textStyle = codeStyle.copy(color = MaterialTheme.colorScheme.onSurface),
                visualTransformation = transformation,
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                maxLines = 32,
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(horizontal)
                    .padding(end = 12.dp),
            )
        }
    }
}

/** 只给注释上灰；代码本体继续使用编辑器默认文字颜色。 */
private class CommentTransformation(private val color: Color) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val styled = AnnotatedString.Builder()
        styled.append(raw)
        var i = 0
        val n = raw.length
        while (i < n) {
            val c = raw[i]
            if (c == '#') {
                val start = i
                while (i < n && raw[i] != '\n') i++
                styled.addStyle(SpanStyle(color = color), start, i)
                continue
            }
            if (c == '/' && i + 1 < n && raw[i + 1] == '/') {
                val start = i
                i += 2
                while (i < n && raw[i] != '\n') i++
                styled.addStyle(SpanStyle(color = color), start, i)
                continue
            }
            if (c == '/' && i + 1 < n && raw[i + 1] == '*') {
                val start = i
                i += 2
                while (i < n) {
                    if (raw[i] == '*' && i + 1 < n && raw[i + 1] == '/') {
                        i += 2
                        break
                    }
                    i++
                }
                styled.addStyle(SpanStyle(color = color), start, i)
                continue
            }
            i++
        }
        return TransformedText(styled.toAnnotatedString(), OffsetMapping.Identity)
    }
}
