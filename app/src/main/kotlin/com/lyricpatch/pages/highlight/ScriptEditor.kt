package com.lyricpatch.pages.highlight

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.lyricpatch.lib.custom.Script

/**
 * 脚本编辑器：左侧逻辑行号、注释标灰、错误行高亮；超出宽度的部分自动换行。
 * 换行后的续行不重复显示行号，但行号仍与第一条视觉行对齐。
 */
@Composable
internal fun ScriptEditor(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    errors: List<Script.Check> = emptyList(),
) {
    val codeStyle = MaterialTheme.typography.bodyMedium.copy(
        fontFamily = FontFamily.Monospace,
        lineHeight = 22.sp,
    )
    val commentColor = MaterialTheme.colorScheme.outline
    val errorColor = MaterialTheme.colorScheme.error
    val markColor = MaterialTheme.colorScheme.primary
    val errorLines = remember(errors) { errors.map { it.line }.toSet() }
    val logicalStarts = remember(value) {
        val starts = HashMap<Int, Int>()
        var number = 1
        starts[0] = number
        for (i in value.indices) {
            if (value[i] == '\n') {
                number++
                starts[i + 1] = number
            }
        }
        starts
    }
    var visualStarts by remember { mutableStateOf(IntArray(0)) }
    val lineNumbers = remember(visualStarts, logicalStarts, errorLines, errorColor) {
        buildAnnotatedString {
            visualStarts.forEachIndexed { index, start ->
                if (index > 0) append('\n')
                val logicalLine = logicalStarts[start] ?: return@forEachIndexed
                if (logicalLine in errorLines) {
                    withStyle(SpanStyle(color = errorColor)) { append(logicalLine.toString()) }
                } else {
                    append(logicalLine.toString())
                }
            }
        }
    }
    val transformation = remember(commentColor, errorColor, errors, markColor) {
        CommentTransformation(commentColor, errorColor, errors, markColor)
    }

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
                onTextLayout = { result ->
                    val starts = IntArray(result.lineCount) { result.getLineStart(it) }
                    if (!starts.contentEquals(visualStarts)) {
                        visualStarts = starts
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp),
            )
        }
    }
}

/** 给注释上灰，并给出错行铺一层很淡的红色底。 */
private class CommentTransformation(
    private val color: Color,
    private val errorColor: Color,
    private val errors: List<Script.Check>,
    private val markColor: Color,
) : VisualTransformation {

    private fun lineRange(raw: String, lineNumber: Int): IntArray? {
        var start = 0
        var line = 1
        while (line < lineNumber && start < raw.length) {
            val newline = raw.indexOf('\n', start)
            if (newline < 0) return null
            start = newline + 1
            line++
        }
        if (line != lineNumber || start >= raw.length) return null
        val newline = raw.indexOf('\n', start)
        return intArrayOf(start, if (newline < 0) raw.length else newline)
    }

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
        val highlightedLines = HashSet<Int>()
        for (issue in errors) {
            val range = lineRange(raw, issue.line) ?: continue
            val lineStart = range[0]
            val lineEnd = range[1]
            if (highlightedLines.add(issue.line) && lineEnd > lineStart) {
                styled.addStyle(
                    SpanStyle(background = errorColor.copy(alpha = 0.10f)),
                    lineStart,
                    lineEnd,
                )
            }
            if (issue.column != 0 && lineEnd > lineStart) {
                val rawLine = raw.substring(lineStart, lineEnd)
                val at = if (issue.column > 0) {
                    var pos = (lineStart + issue.column - 1).coerceIn(lineStart, lineEnd - 1)
                    if (raw[pos - lineStart].isWhitespace()) {
                        var next = pos
                        while (next < lineEnd && raw[next - lineStart].isWhitespace()) next++
                        if (next < lineEnd) {
                            pos = next
                        } else {
                            var prev = pos
                            while (prev > lineStart && raw[prev - lineStart].isWhitespace()) prev--
                            pos = prev
                        }
                    }
                    pos
                } else {
                    val last = rawLine.indexOfLast { !it.isWhitespace() }
                        .let { if (it < 0) rawLine.lastIndex else it }
                    (lineStart + last).coerceIn(lineStart, lineEnd - 1)
                }
                var endAt = at + 1
                if (issue.column > 0 && issue.endColumn > issue.column) {
                    endAt = (lineStart + issue.endColumn).coerceIn(at + 1, lineEnd)
                }
                styled.addStyle(
                    SpanStyle(
                        color = markColor,
                        background = markColor.copy(alpha = 0.18f),
                    ),
                    at,
                    endAt.coerceAtMost(lineEnd),
                )
            }
        }
        return TransformedText(styled.toAnnotatedString(), OffsetMapping.Identity)
    }
}
