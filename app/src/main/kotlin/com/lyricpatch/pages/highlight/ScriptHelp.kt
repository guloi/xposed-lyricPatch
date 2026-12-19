package com.lyricpatch.pages.highlight

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
internal fun ScriptHelpCard() {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Text(
                "脚本帮助",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                "每行 name = 表达式，也可以写 let。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp),
            )
            Spacer(Modifier.height(6.dp))
            HelpRow("注释", "# / // 行内注释；/* ... */ 块注释")
            HelpRow("编辑器", "左侧行号；注释标灰；超出宽度自动换行；括号未闭合时自动续行；下方一次检查整段脚本的所有错误")
            HelpRow("变量", "t 当前词进度 · i 词序号 · n 总词数 · p 整行进度 · pi / e")
            HelpRow("输出", "alpha 透明度 · mix 混色 · hue 色相 · light 明度 · r / g / b 直接指定颜色（0~1）\n背景（整行）：lyric_bg、lyric_bg_color_1/2、lyric_bg_alpha、lyric_bg_radius\n翻译：translation_r/g/b、translation_color、translation_alpha、translation_hue/light")
            HelpRow("条件", "if (条件) { ... } else { ... }、else if；也可以单行 / 紧凑块；同一行多条赋值用 ; 分隔，else 可以另起一行")
            HelpRow(
                "莫奈色",
                "主色 pr pg pb · ph pl\n辅色 sr sg sb · sh sl\n三色 tr tg tb · th tl\nRGB 0~1，色相 0~360，明度 0~1",
            )
            HelpRow("函数", "sin/cos、min/max/clamp、select(cond,a,b)、rgb(r,g,b) 等")
            Text(
                "无封面时用播放器图标取色；else 可以写在 } 同一行或下一行。背景是整行配置，取 i=0 的求值；翻译颜色也是整行取 i=0，没写时保持翻译原色；也可在 设置 → 歌词 → 翻译 → 自定义翻译颜色 里配置，脚本输出优先。语法检查会列出所有错误行和原因；表达式错误还会给出大致字符位置，出错片段用当前主题的莫奈强调色标出。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

@Composable
private fun HelpRow(label: String, text: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.width(52.dp),
        )
        Text(
            text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
    }
}
