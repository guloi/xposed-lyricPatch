# LyricPatch

给 DerpFest（Android 17）的 SystemUI 状态栏歌词补数据源、补逐字、换字体和加动画的 LSPosed 模块，基于 libxposed API 102。

> ⚠ 测试使用：只在 **DerpFest v17 `giuliac-Official-Stable(20261116)`** 上验证过，其他 ROM / 版本不保证可用。

- 源：网易云 / LRCLIB / QQ / 酷狗 / 自定义 HTTP，按列表顺序回退
- 逐字：真逐字优先；没有时按行时间轴估算或合成，补逐字时可优先问支持 TTML 的源
- 显示：自定义字体（ttf / otf / ttc）与字重；长句自动滚动
- 动画：歌词行切换（淡入 / 上滑 / 下滑 / 左滑 / 右滑 / 缩放 / 弹入）、逐字渐变高亮、界面弹簧动效
- 返回：App 自己识别左右边缘滑动，并合成 AndroidX BackEvent 进度驱动页面动画；不依赖系统预测性返回开关
- 脚本：逐字高亮支持多行数学脚本、简单 `if` / `else`；可读取当前歌曲封面的莫奈主色 / 辅色 / 三色常量，App 预览与状态栏同一套引擎
- 图标：支持启动器的系统主题图标（Android 13+ monochrome 单色层，由系统主题色着色；需要在启动器开启「主题图标」）
- 配置是扁平 JSON，改完直接写盘；SystemUI 通过 ContentProvider 读取，不用重启

## 安装

1. 安装 APK（CI 产物在 `ci` release：`LyricPatch-<版本>-<code>.apk`；模块页和 module.prop 会标注 `ci`）
2. LSPosed 里启用「歌词补丁」，作用域勾选 **系统界面**（模块已声明 `staticScope=true`，一般会自动勾上）
3. 重启 SystemUI（或重启手机）
   - 之后只改代码：装新 APK 会自动热更新，不用再重启
4. 确认总开关：

```bash
adb shell settings get secure status_bar_show_lyric   # 需要是 1
```

「歌词源」留空即可，内置源会作垫底。

## 设置

首页只放状态信息和入口；设置分 7 个分类：

| 分类 | 内容 |
|---|---|
| 全部 | 所有设置（不含外观） |
| 歌词 | 歌词源、备用源、翻译源 |
| 显示 | 逐字来源、长句滚动、字体 |
| 动画 | 歌词行切换、逐字高亮、界面动画时长 |
| 应用 | 白名单 / 黑名单 |
| 外观 | 取色、色彩风格（含 SPEC 2026）、底栏样式、页面过渡、回弹幅度、按压弹动 |
| 模块 | 运行日志、导出 / 导入、重置、调试 |

设置页右上角有搜索按钮；长按底栏「设置」也能打开设置搜索。

### 运行日志

设置 → 模块 → 调试 → 运行日志。日志只保留最近 80 条，超过后自动删除旧记录。

- 每条默认折叠，点开看完整内容；每条可单独复制，右上角可复制全部或清空（需要确认）。
- 包含 App 事件、hook 随报活回传的日志、SystemUI / App 崩溃记录；hook 的详细调试日志仍在 logcat。
- hook 状态只在打开页面或回到前台时检查一次，不再每 10 秒轮询。

### 字体

- 「自定义字体」打开后，用系统文件选择器选一个 ttf / otf / ttc，会复制到应用私有目录
- 「字重」100–900（400 常规、700 粗体），对自定义字体和系统字体都生效
- 字体在 SystemUI 的下一次绘制生效，不需要重启；「恢复默认字体」一键还原

### 歌词动画

- 行切换动画：关闭 / 淡入 / 上滑 / 下滑 / 左滑 / 右滑 / 缩放 / 弹入，时长 120–600ms
- 整句弹入：换行时整句带一点缩放
- 逐字高亮：关闭 / 颜色渐变 / 渐变 + 弹动。有真逐字时按已唱进度染色，没有真逐字时整句染成渐变
- 界面动画：App 内弹簧动画的速度倍率（50–200%）

### 自定义高亮脚本

逐字高亮可选「脚本控制」，逐词执行。每行 `name = 表达式`，内置 `t / i / n / p`，可输出 `alpha / mix / hue / light / r / g / b`，还可输出整行背景 `lyric_bg / lyric_bg_color_1 / lyric_bg_color_2 / lyric_bg_alpha / lyric_bg_radius`，以及翻译副标题独立颜色 `translation_r/g/b`（或 `translation_color`）、`translation_alpha`、`translation_hue/light`（没写时保持翻译原色）；支持 `if (条件) { ... } else { ... }`、`else if`；也支持单行 `if (条件) alpha = 1`、紧凑块 `if (条件) { alpha = 1 }`；同一行多条赋值用 `;` 分隔，`else` / `else if` 可以另起一行。注释支持 `#`、`//` 行内注释和 `/* ... */` 块注释。

脚本还能用 `rgb(r,g,b)` 构造颜色并读取当前歌曲封面的莫奈色：`pr/pg/pb`、`ph/pl`（主色），`sr/sg/sb`、`sh/sl`（辅色），`tr/tg/tb`、`th/tl`（三色），RGB 0~1、色相 0~360、明度 0~1。没有封面时回退播放器图标；App 预览与状态栏使用同一份种子色。

翻译副标题可在 设置 → 歌词 → 翻译 → 自定义翻译颜色 里单独配色和不透明度；脚本的输出优先。

脚本编辑器左侧显示行号，注释会标灰，超出宽度会自动换行；括号没闭合时手动换行会接着上一行，不会拆断表达式；编辑框下方一次检查整段脚本并列出所有错误；每个错误行标红，出错片段用莫奈强调色标出并显示原因。脚本由内置解释器执行，只支持数学表达式、变量赋值和简单条件，不联网、不读写文件、不反射、不执行任意代码。完整变量、函数和示例见文档的「动画与高亮 → 脚本」。

## 配置

配置在模块自己的内部存储：

```
/data/user/0/com.lyricpatch/files/lyricpatch.json
```

```json
{
  "providers": ["netease", "lrclib"],
  "translation": true,
  "word_scroll_delay": 500,
  "prefer_ttml": true,
  "custom_font": false,
  "font_weight": 400,
  "lyric_line_anim": "fade",
  "lyric_anim_ms": 260,
  "word_highlight": "off"
}
```

- 扁平 JSON：键直接放顶层，没有 `schema` / `values` 这层私有包装
- 值用原生类型：列表写数组，开关写 `true` / `false`，数字写数字，其余写字符串
- 缺的键自动补默认值，手写的未知键会保留
- 先写 `.tmp` 再 `rename`，SystemUI 不会读到半截文件
- 只读扁平 JSON；不再兼容旧 `lyricpatch.conf` 或嵌套 `values` 格式
- 第一次打开 App 时自动生成

## 翻译与自定义源

翻译可以和主歌词分开，比如歌词走 LRCLIB、翻译走网易云：

```json
{
  "providers": ["lrclib"],
  "translation_providers": ["netease"]
}
```

翻译会按主歌词的时间轴重新对齐，避免跨源时间差导致整行没翻译。

自定义源直接写进 `providers` 数组：

```json
{
  "providers": ["netease", "https://example.com", "lrclib"]
}
```

请求与响应和 ROM 内置 `HttpLyricSource` 一致：

```
GET {base}/v1/lyrics?title=&artist=&album=&durationMs=&sourcePackage=&mediaId=
```

```json
{"lrc":"[00:01.00]...","tlyric":"...","yrc":"..."}
```

- 原词也认 `lyric` / `original`，翻译也认 `translation` / `translated`，都可以嵌套成 `{"lrc":{"lyric":"..."}}`
- 请求会带 `fmt=ttml`：服务端支持时直接返回 TTML，能拿到真逐字；不支持会忽略这个参数
- 「显示 → 逐字 → 优先 TTML」打开时，补逐字会先问这些支持 TTML 的源
- 翻译 URL 支持占位符：`{title}` `{artist}` `{album}` `{durationMs}` `{mediaId}` `{sourcePackage}`

## 构建

```bash
chmod +x gradlew            # 仓库里的 gradlew 没带可执行位
./gradlew assembleRelease
# app/build/outputs/apk/release/app-release.apk
```

| 项 | 版本 |
|---|---|
| compileSdk / targetSdk | 37 |
| minSdk | 37 |
| AGP / Gradle | 9.0.0 / 9.3.0 |
| Kotlin | 2.2.0（AGP 内置） |
| Compose BOM | 2024.12.01 |

需要 JDK 17+。发布包约 1.1 MB：dex 压缩存储、只保留中文资源、去掉 x86 原生库。

## 调试

```bash
adb logcat -s LyricPatch LyricViewController AppleMusicLyricSource LrcLibLyricSource
```

日志级别在「模块 → 调试」里改：`silent` 不打日志，`info` 只打关键事件，`debug` 带取词和翻译对齐，`verbose` 连每帧都打。

## 代码结构

```
app/src/main/java/com/lyricpatch/
├─ LyricPatchModule.java   入口与钩子安装
├─ hook/                   源代理、长句滚动、歌词外观（字体 / 动画 / 高亮）
├─ core/                   配置、日志、文本、表达式、脚本、封面莫奈取色
├─ source/                 歌词源、翻译、TTML / 逐字格式转换
└─ lib/                    Version（唯一版本源）

app/src/main/kotlin/com/lyricpatch/
├─ lib/                    键名、动效、可复用 UI 组件
├─ lib/custom/             自定义动画、缓动、表达式和脚本预览适配
├─ lib/color/              颜色模型和配色选项
├─ lib/list/               固定选项表（颜色风格、日志级别、动画样式…）
├─ lib/debug/              本机调试日志
├─ pages/home|settings|highlight|anim|common|dialog
│                          页面按功能分类；所有弹窗在 pages/dialog
└─ ui/                     Activity / 主题 / 配置读写
```

约定：

1. 第三方歌词接口只改 `lib/api.kt`，请求和解析留在 `source/`
2. 和 SystemUI 交互的代码放 `hook/`，Java 通用基础放 `core/`
3. 新增配置项先加 `ConfKeys`（同步 `ConfigStore.ORDER` / `DEFAULTS`），界面偏好加 `UiKeys`
4. 动效统一走 `lib/Motion.kt`：弹簧、按压反馈、弹窗进出场都在那里，别在页面里手写 `tween`
5. 给 SystemUI 用的钩子只读 volatile 快照，不在 `onDraw` 里读配置、读文件或建字体
6. 页面按功能放 `pages/<category>/`，所有弹窗放 `pages/dialog/`；脚本只保留 `core/Script.java` 一份，App 预览直接复用它
