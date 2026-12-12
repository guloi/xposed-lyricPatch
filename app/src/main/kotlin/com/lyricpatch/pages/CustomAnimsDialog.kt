package com.lyricpatch.pages

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lyricpatch.lib.BouncyTextButton
import com.lyricpatch.lib.ConfKeys
import com.lyricpatch.lib.bouncy
import com.lyricpatch.lib.MotionDialog
import com.lyricpatch.lib.RowDivider
import com.lyricpatch.lib.SliderRow
import com.lyricpatch.lib.ValueRow
import com.lyricpatch.lib.bouncyClick
import com.lyricpatch.lib.custom.CustomAnim
import com.lyricpatch.lib.custom.EASING_OPTIONS
import com.lyricpatch.lib.rememberDialogMotion
import com.lyricpatch.ui.ConfigSession
import org.json.JSONObject
import kotlin.math.roundToInt

/**
 * 自定义行动画：列表 / 编辑 / JSON 三个页面都在同一个弹窗里，
 * 不叠第二层 Dialog，关掉的时候不会闪。
 */
@Composable
fun CustomAnimsDialog(onDismiss: () -> Unit) {
    val motion = rememberDialogMotion(onDismiss)
    val context = LocalContext.current
    val list = remember { CustomAnim.parse(ConfigSession.raw(CustomAnim.KEY)).toMutableStateList() }
    var page by remember { mutableStateOf(0) }
    var draft by remember { mutableStateOf<CustomAnim?>(null) }
    var jsonText by remember { mutableStateOf("") }
    var jsonError by remember { mutableStateOf<String?>(null) }
    // 从列表进编辑器返回列表，从叠加页进编辑器返回叠加页
    var afterEdit by remember { mutableStateOf(0) }
    val stackSelected = remember {
        mutableStateListOf<Int>().apply {
            val raw = ConfigSession.raw(ConfKeys.LYRIC_LINE_ANIM)
            if (raw.startsWith("custom:")) {
                addAll(raw.removePrefix("custom:").split(",").mapNotNull { it.trim().toIntOrNull() })
            }
        }
    }

    fun persist() {
        ConfigSession.set(CustomAnim.KEY, CustomAnim.encode(list.toList()))
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val text = CustomAnim.encode(list.toList())
        runCatching {
            context.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray()) }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val text = runCatching {
            context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
        }.getOrNull()
        if (text.isNullOrBlank()) {
            jsonError = "读不到文件内容"
            jsonText = text.orEmpty()
            page = 2
            return@rememberLauncherForActivityResult
        }
        val parsed = parseImport(text)
        if (parsed.isEmpty()) {
            jsonError = "没解析出动画，检查一下 JSON 格式"
            jsonText = text
            page = 2
            return@rememberLauncherForActivityResult
        }
        var next = CustomAnim.newId(list)
        parsed.forEach { anim ->
            list.add(anim.copy(id = next, name = anim.name.ifBlank { "导入 $next" }))
            next++
        }
        persist()
        page = 0
    }

    MotionDialog(motion, onDismissRequest = { motion.close() }, wide = true) {
        // 列表 / 编辑 / JSON 三页之间滑动 + 弹簧淡入，不是硬切
        AnimatedContent(
            targetState = page,
            transitionSpec = {
                val dir = if (targetState > initialState) 1 else -1
                (slideInHorizontally(animationSpec = bouncy(), initialOffsetX = { it * dir / 6 }) +
                    fadeIn(animationSpec = bouncy())) togetherWith
                    (slideOutHorizontally(animationSpec = bouncy(), targetOffsetX = { -it * dir / 6 }) +
                        fadeOut(animationSpec = bouncy()))
            },
            label = "anim-page",
        ) { current ->
            Column(Modifier.fillMaxWidth().animateContentSize(animationSpec = bouncy())) {
        when (current) {
            1 -> {
                draft?.let { anim ->
                    AnimEditorPage(
                        anim = anim,
                        onCancel = { page = afterEdit },
                        onSave = { updated ->
                            val index = list.indexOfFirst { it.id == updated.id }
                            if (index >= 0) list[index] = updated else list.add(updated)
                            persist()
                            page = afterEdit
                        },
                    )
                }
            }

            3 -> {
                StackEditorPage(
                    anims = list.toList(),
                    selected = stackSelected,
                    onToggle = { id, on ->
                        if (on) {
                            if (id !in stackSelected) stackSelected.add(id)
                        } else {
                            stackSelected.remove(id)
                        }
                    },
                    onEdit = { a ->
                        draft = a
                        afterEdit = 3
                        page = 1
                    },
                    onBack = { page = 0 },
                    onApply = {
                        val ids = stackSelected.toList()
                        ConfigSession.set(
                            ConfKeys.LYRIC_LINE_ANIM,
                            if (ids.isEmpty()) "fade" else "custom:" + ids.joinToString(","),
                        )
                        page = 0
                    },
                )
            }

            2 -> {
                JsonPage(
                    text = jsonText,
                    error = jsonError,
                    onChange = {
                        jsonText = it
                        jsonError = null
                    },
                    onFromList = { jsonText = CustomAnim.encode(list.toList()); jsonError = null },
                    onCancel = { page = 0 },
                    onApply = {
                        val parsed = parseImport(jsonText)
                        if (parsed.isEmpty()) {
                            jsonError = "没解析出动画，检查一下 JSON 格式"
                        } else {
                            list.clear()
                            var next = 1
                            parsed.forEach { anim ->
                                list.add(anim.copy(id = next, name = anim.name.ifBlank { "自定义 $next" }))
                                next++
                            }
                            persist()
                            page = 0
                        }
                    },
                )
            }

            else -> {
                Text("自定义动画", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(4.dp))
                Text(
                    "可以加多条，也能直接编辑 JSON 或从文件导入。保存后回「行切换动画」按名字选。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                if (list.isEmpty()) {
                    Text(
                        "还没有自定义动画，点「新增」开始",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 20.dp),
                    )
                } else {
                    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 300.dp)) {
                        items(list, key = { it.id }) { anim ->
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        anim.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        anim.summary(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                BouncyTextButton(
                                    onClick = {
                                        draft = anim
                                        afterEdit = 0
                                        page = 1
                                    },
                                ) { Text("编辑") }
                                BouncyTextButton(
                                    onClick = {
                                        list.remove(anim)
                                        persist()
                                    },
                                ) { Text("删除") }
                            }
                            RowDivider()
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    BouncyTextButton(
                        onClick = {
                            // 先只建草稿，保存时才进列表：点取消不该留下任何一条
                            draft = CustomAnim.default(CustomAnim.newId(list))
                            afterEdit = 0
                            page = 1
                        },
                    ) { Text("新增") }
                    BouncyTextButton(
                        onClick = {
                            jsonText = CustomAnim.encode(list.toList())
                            jsonError = null
                            page = 2
                        },
                    ) { Text("JSON") }
                    BouncyTextButton(
                        onClick = { page = 3 },
                    ) { Text("叠加") }
                    BouncyTextButton(
                        onClick = { runCatching { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) } },
                    ) { Text("导入") }
                    BouncyTextButton(
                        onClick = { runCatching { exportLauncher.launch("lyricpatch-anims.json") } },
                    ) { Text("导出") }
                }
                Row {
                    BouncyTextButton(onClick = { motion.close() }) { Text("完成") }
                }
            }
        }
            }
        }
    }
}

@Composable
private fun ColumnScope.JsonPage(
    text: String,
    error: String?,
    onChange: (String) -> Unit,
    onFromList: () -> Unit,
    onCancel: () -> Unit,
    onApply: () -> Unit,
) {
    Text("编辑 JSON", style = MaterialTheme.typography.titleLarge)
    Spacer(Modifier.height(4.dp))
    Text(
        "数组里每条字段：name, dx, dy, scale, alpha, rotation, ms, delay, pivotX, pivotY, easing。",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(10.dp))
    OutlinedTextField(
        value = text,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth().heightIn(min = 180.dp, max = 300.dp),
        textStyle = TextStyle(fontFamily = FontFamily.Monospace),
        maxLines = 14,
    )
    if (error != null) {
        Spacer(Modifier.height(6.dp))
        Text(error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
    }
    Spacer(Modifier.height(10.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        BouncyTextButton(onClick = onFromList) { Text("从列表生成") }
        BouncyTextButton(onClick = onCancel) { Text("取消") }
        BouncyTextButton(onClick = onApply) { Text("应用") }
    }
}

/** 导入/粘贴：数组、单个对象、{"anims":[...]} 都认 */
private fun parseImport(text: String): List<CustomAnim> {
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