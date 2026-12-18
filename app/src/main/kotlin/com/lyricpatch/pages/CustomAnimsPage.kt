package com.lyricpatch.pages

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lyricpatch.lib.BouncyTextButton
import com.lyricpatch.lib.ConfKeys
import com.lyricpatch.lib.PageTopBar
import com.lyricpatch.lib.RowDivider
import com.lyricpatch.lib.SettingsCard
import com.lyricpatch.lib.StaggeredReveal
import com.lyricpatch.lib.bouncy
import com.lyricpatch.lib.bouncyClick
import com.lyricpatch.lib.custom.CustomAnim
import com.lyricpatch.ui.ConfigSession
import com.lyricpatch.ui.UiPrefs
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * 自定义行动画编辑器独立页：列表 / 编辑 / 叠加 / JSON 都在这一页里。
 * 列表页返回设置分类，其它子页返回各自上一级。
 */
@Composable
fun CustomAnimsPage(
    onBack: () -> Unit,
    initialPage: Int = 0,
) {
    val context = LocalContext.current
    val session = remember { ConfigSession.also { it.attach(context) } }

    // 正常从设置页进入时已经加载过；直接打开页面时兜底读一次
    LaunchedEffect(Unit) {
        if (!session.loaded) session.load()
    }

    if (!session.loaded) {
        CustomAnimsLoading(onBack)
        return
    }

    CustomAnimsContent(onBack, initialPage)
}

@Composable
private fun CustomAnimsLoading(onBack: () -> Unit) {
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            PageTopBar(
                title = "自定义动画",
                subtitle = "正在读取配置…",
                onBack = onBack,
            )
        },
    ) { inner ->
        Box(
            Modifier.fillMaxSize().padding(inner),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator()
        }
    }
}

@Composable
private fun CustomAnimsContent(onBack: () -> Unit, initialPage: Int) {
    val context = LocalContext.current
    val list = remember { CustomAnim.parse(ConfigSession.raw(CustomAnim.KEY)).toMutableStateList() }
    var page by remember { mutableIntStateOf(initialPage.coerceIn(0, 3)) }
    var draft by remember { mutableStateOf<CustomAnim?>(null) }
    var jsonText by remember { mutableStateOf("") }
    var jsonError by remember { mutableStateOf<String?>(null) }
    var isNew by remember { mutableStateOf(false) }
    // 从列表进编辑器返回列表，从叠加页进编辑器返回叠加页
    var afterEdit by remember { mutableIntStateOf(0) }
    val pageMotion = remember { Animatable(1f) }
    var lastPage by remember { mutableIntStateOf(page) }
    var motionDirection by remember { mutableIntStateOf(1) }
    var firstPage by remember { mutableStateOf(true) }
    val scope = rememberCoroutineScope()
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

    /** 切换子页时只让新页做入场过渡，旧页立即退出，避免旧页挡住点击。 */
    fun goTo(target: Int) {
        if (target == page) return
        scope.launch {
            pageMotion.snapTo(if (UiPrefs.pageTransition) 0f else 1f)
            page = target
        }
    }

    LaunchedEffect(page) {
        if (firstPage) {
            firstPage = false
            lastPage = page
            pageMotion.snapTo(1f)
            return@LaunchedEffect
        }
        motionDirection = if (page >= lastPage) 1 else -1
        lastPage = page
        if (UiPrefs.pageTransition) {
            pageMotion.snapTo(0f)
            pageMotion.animateTo(1f, bouncy())
        } else {
            pageMotion.snapTo(1f)
        }
    }

    fun leaveSubpage() {
        jsonError = null
        goTo(if (page == 1) afterEdit else 0)
    }

    val goBack: () -> Unit = {
        if (page == 0) onBack() else leaveSubpage()
    }

    // 编辑 / 叠加 / JSON 页的系统返回先回上一级，列表页再退出页面
    BackHandler(enabled = page != 0) { leaveSubpage() }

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
            goTo(2)
            return@rememberLauncherForActivityResult
        }
        val parsed = parseImport(text)
        if (parsed.isEmpty()) {
            jsonError = "没解析出动画，检查一下 JSON 格式"
            jsonText = text
            goTo(2)
            return@rememberLauncherForActivityResult
        }
        var next = CustomAnim.newId(list)
        parsed.forEach { anim ->
            list.add(anim.copy(id = next, name = anim.name.ifBlank { "导入 $next" }))
            next++
        }
        persist()
        leaveSubpage()
    }

    val title = when {
        page == 1 && isNew -> "添加动画"
        page == 1 -> "编辑动画"
        page == 2 -> "编辑 JSON"
        page == 3 -> "叠加动画"
        else -> "自定义动画"
    }
    val subtitle = when {
        page == 1 && isNew -> "新建一条自定义行动画"
        page == 1 -> "调整位移、缩放、透明度、旋转、时长和缓动"
        page == 2 -> "直接编辑动画 JSON"
        page == 3 -> "选择多条同时播放并预览"
        else -> if (list.isEmpty()) "自定义行动画" else "自定义行动画 · ${list.size} 条"
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            PageTopBar(
                title = title,
                subtitle = subtitle,
                onBack = goBack,
            )
        },
    ) { inner ->
        // 直接切换页面，避免旧页面在过渡期间挡住新页面的点击
        Box(
            Modifier.fillMaxSize().padding(inner).graphicsLayer {
                val p = pageMotion.value.coerceIn(0f, 1f)
                alpha = p
                translationX = (1f - p) * motionDirection * 20.dp.toPx()
            },
        ) {
            when (page) {
                1 -> {
                    draft?.let { anim ->
                        AnimEditorPage(
                            anim = anim,
                            onCancel = { goTo(afterEdit) },
                            onSave = { updated ->
                                val index = list.indexOfFirst { it.id == updated.id }
                                if (index >= 0) list[index] = updated else list.add(updated)
                                persist()
                                isNew = false
                                goTo(afterEdit)
                            },
                            saveLabel = if (isNew) "添加" else "保存",
                        )
                    }
                }

                2 -> {
                    JsonPage(
                        text = jsonText,
                        error = jsonError,
                        onChange = {
                            jsonText = it
                            jsonError = null
                        },
                        onFromList = {
                            jsonText = CustomAnim.encode(list.toList())
                            jsonError = null
                        },
                        onCancel = { leaveSubpage() },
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
                                goTo(0)
                            }
                        },
                    )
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
                        onEdit = { anim ->
                            draft = anim
                            isNew = false
                            afterEdit = 3
                            goTo(1)
                        },
                        onBack = { goTo(0) },
                        onApply = {
                            val ids = stackSelected.toList()
                            ConfigSession.set(
                                ConfKeys.LYRIC_LINE_ANIM,
                                if (ids.isEmpty()) "fade" else "custom:" + ids.joinToString(","),
                            )
                            goTo(0)
                        },
                    )
                }

                else -> {
                    AnimListPage(
                        list = list,
                        onEdit = { anim ->
                            draft = anim
                            isNew = false
                            afterEdit = 0
                            goTo(1)
                        },
                        onDelete = { anim ->
                            list.remove(anim)
                            persist()
                        },
                        onAdd = {
                            // 先只建草稿，保存时才进列表：点取消不该留下任何一条
                            draft = CustomAnim.default(CustomAnim.newId(list))
                            isNew = true
                            afterEdit = 0
                            goTo(1)
                        },
                        onJson = {
                            jsonText = CustomAnim.encode(list.toList())
                            jsonError = null
                            goTo(2)
                        },
                        onStack = { goTo(3) },
                        onImport = {
                            runCatching {
                                importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                            }
                        },
                        onExport = {
                            runCatching { exportLauncher.launch("lyricpatch-anims.json") }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun AnimListPage(
    list: List<CustomAnim>,
    onEdit: (CustomAnim) -> Unit,
    onDelete: (CustomAnim) -> Unit,
    onAdd: () -> Unit,
    onJson: () -> Unit,
    onStack: () -> Unit,
    onImport: () -> Unit,
    onExport: () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(top = 4.dp, bottom = 12.dp),
        ) {
            item {
                Text(
                    "可以加多条，也能直接编辑 JSON、叠加或从文件导入。保存后回「行切换动画」按名字选。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(
                        start = 36.dp,
                        end = 36.dp,
                        top = 8.dp,
                        bottom = 10.dp,
                    ),
                )
            }
            item {
                if (list.isEmpty()) {
                    SettingsCard {
                        Text(
                            "还没有自定义动画，点「添加动画」开始",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 32.dp),
                        )
                    }
                } else {
                    SettingsCard {
                        Column(Modifier.fillMaxWidth().animateContentSize(animationSpec = bouncy())) {
                            list.forEachIndexed { index, anim ->
                                StaggeredReveal(index) {
                                    Column {
                                        if (index > 0) RowDivider()
                                        Row(
                                            Modifier.fillMaxWidth()
                                                .bouncyClick { onEdit(anim) }
                                                .padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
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
                                            Text(
                                                "编辑",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                            )
                                            BouncyTextButton(
                                                onClick = { onDelete(anim) },
                                            ) { Text("删除") }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BouncyTextButton(onClick = onAdd) { Text("添加动画") }
            BouncyTextButton(onClick = onJson) { Text("JSON") }
            BouncyTextButton(onClick = onStack) { Text("叠加") }
            BouncyTextButton(onClick = onImport) { Text("导入") }
            BouncyTextButton(onClick = onExport) { Text("导出") }
        }
    }
}

@Composable
private fun JsonPage(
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
            modifier = Modifier.fillMaxWidth().weight(1f).padding(horizontal = 20.dp),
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
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BouncyTextButton(onClick = onFromList) { Text("从列表生成") }
            BouncyTextButton(onClick = onCancel) { Text("取消") }
            BouncyTextButton(onClick = onApply) { Text("应用") }
        }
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
