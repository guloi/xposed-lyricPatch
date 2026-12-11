# LyricPatch

给 DerpFest（Android 17）的 SystemUI 状态栏歌词补源、补逐字的 LSPosed 模块，libxposed API 102。

- 往 `LyricSourceFactory#create` 的源列表里插入自己的源：网易云 / LRCLIB / QQ / 酷狗 / 自定义 HTTP
- 没有真逐字时按字数和行间隙估算；长间奏只算一个合理的演唱时长，不会把高亮拖到下一句
- 配置存扁平 JSON，改完立即保存，并让 SystemUI 重新取当前这首歌的歌词
- 首页只放状态信息；设置分「全部 / 歌词 / 显示 / 应用 / 外观 / 模块」

## 安装

1. 安装 APK
2. LSPosed 里启用「歌词补丁」，作用域勾选 **系统界面**
3. 重启 SystemUI（或重启手机）
   - 之后只改代码：装新 APK 会自动热更新，不用再重启
4. 确认总开关：

```bash
adb shell settings get secure status_bar_show_lyric   # 需要是 1
```

「歌词源」留空即可，内置源会作垫底。

## 构建

```bash
chmod +x gradlew            # 仓库里的 gradlew 没带可执行位
./gradlew assembleRelease
# app/build/outputs/apk/release/app-release.apk
```

| 项 | 版本 |
|---|---|
| compileSdk / targetSdk | 37 |
| minSdk | 29 |
| AGP / Gradle | 9.0.0 / 9.3.0 |
| Kotlin | 2.2.0（AGP 内置） |
| Compose BOM | 2024.12.01 |

需要 JDK 17+。

## 配置

配置在模块自己的内部存储：

```
/data/user/0/com.lyricpatch/files/lyricpatch.json
```

```json
{
  "providers": ["netease", "lrclib"],
  "translation": true,
  "word_scroll_delay": 500
}
```

- 扁平 JSON：键直接放顶层，没有 `schema` / `values` 这层私有包装，别的工具可以直接读写
- 值用原生类型：列表写数组，开关写 `true` / `false`，数字写数字，其余写字符串
- 旧的嵌套 `{"values": {...}}`、全字符串写法仍能读，下次保存时自动改写
- 缺的键自动补默认值，手写的未知键会保留
- 先写 `.tmp` 再 `rename`，SystemUI 不会读到半截文件
- 第一次打开 App 时自动生成；旧 `lyricpatch.conf` 会自动迁移
- 设置项改动即时保存并广播，SystemUI 收到后重新取当前歌词
- 「外观」里有取色、底栏样式、悬浮底栏、首页渐变、切换 / 过渡动画等选项
- 「模块 → 其他设置」可导出配置包（zip，含 JSON 与外观）、导入 zip / JSON 或恢复默认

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
- 请求会带 `fmt=ttml`：服务端支持时直接返回 TTML，能拿到真逐字，不支持会忽略这个参数
- 翻译 URL 支持占位符：`{title}` `{artist}` `{album}` `{durationMs}` `{mediaId}` `{sourcePackage}`

## 调试

```bash
adb logcat -s LyricPatch LyricViewController AppleMusicLyricSource LrcLibLyricSource
```

日志级别在「模块 → 调试」里改：`silent` 不打日志，`info` 只打关键事件，`debug` 带取词和翻译对齐，`verbose` 连每帧都打。

## 代码结构

```
app/src/main/java/com/lyricpatch/
├─ LyricPatchModule.java   入口与钩子安装
├─ hook/                   源代理、逐字长句滚动
├─ source/                 歌词源、翻译、逐字格式转换
└─ lib/                    Util、Version

app/src/main/kotlin/com/lyricpatch/
├─ lib/                    Api.kt、键名、可复用 UI 组件
├─ pages/                  页面
└─ ui/                     Activity / 主题 / 配置读写
```

约定：

1. 第三方歌词接口只改 `lib/Api.kt`，请求和解析留在 `source/`
2. 和 SystemUI 交互的代码放 `hook/`，通用工具放 `lib/`
3. 新增配置项先加 `ConfKeys`（同步 `ConfigStore.ORDER` / `DEFAULTS`），界面偏好加 `UiKeys`
