# 重写计划（rewrite 分支）

目标：在保持功能、外观、动画一致的前提下，把 LyricPatch 的代码重新组织一遍，
顺手把取词 / 逐字里的老问题修掉。正式版本仍走 `master`，本分支验证通过后再合并。

## 原则

1. **行为不变**：配置键、模块入口、ContentProvider、广播、hook 目标类全部保持原样，
   这样 SystemUI 侧、已安装的老版本和网页文档都不用跟着改。
2. **逻辑先照搬再改**：与 SystemUI 内部结构相关的反射代码属于“经验数据”，
   重写时逐行对照搬运；只有明确要改的地方（取词、逐字）才动逻辑。
3. **能测的先测**：纯 JVM 逻辑（文本归一化、相似度、LRC/TTML/逐字解析）写成单测，
   CI 每次构建都跑；反射 / UI 部分靠 CI 编译 + 真机安装验证。

## 结构

```
app/src/main/java/com/lyricpatch/
├── LyricPatchModule.java       入口：hook 装配、生命周期
├── core/                       不依赖业务的基础层
│   ├── Conf.java               配置快照（ContentProvider + 广播刷新 + 崩溃标记）
│   ├── Logs.java               日志级别 / 限流 / 防递归
│   ├── Net.java                HTTP GET（超时、UA、512KB 截断）
│   └── Texts.java              归一化 / 相似度 / 中文判断 / 包名过滤
├── source/                     取词层
│   ├── LyricFetcher.java       源调度 + 缓存 + 翻译兜底 + 逐字补齐
│   ├── Netease.java            网易云 + LRCLIB
│   ├── QQMusic.java / Kugou.java / HttpSource.java
│   ├── TranslationSource.java  翻译对齐
│   └── WordFormats.java / WordTiming.java / Ttml.java   逐字格式与合成
└── hook/                       注入层（反射，逐行对照搬运）
    ├── LyricSourceProxy.java   接管取词
    ├── LyricScroll.java        长句滚动
    └── LyricStyle.java         自绘与配色
```

UI 层（`com.lyricpatch.ui` / `pages` / `lib`）保持 Kotlin + Compose 不变，
重写期间先不动；等引擎稳定后，再按同样原则整理。

## 阶段

- [x] 0. 建 rewrite 分支；CI 在 rewrite 分支只出构建产物、不覆盖发布；加 JVM 单测
- [x] 1. core 层重写（Conf / Logs / Net / Texts）+ 单测，迁移调用点
- [x] 2. source 层重写：取词调度、缓存键、翻译兜底
- [x] 3. 逐字层重写：LRC / yrc / TTML / 增强 LRC / Lyricify 解析与估算 + 单测
- [x] 4. hook 层逐行对照搬运 + 修已知问题（`Util` 已删除，全部走 core）
- [x] 5. UI 层整理（改动：弹窗遮罩改到 Activity 层、废弃图标、重复导入；外观与动画不变）
- [x] 6. 真机验证（用户测试通过）→ 合并 master → 出正式版 5.88

## 已完成（2026-12-13）

- 新增 `core`：`Conf` / `Logs` / `Net` / `Texts`。
- 重写 `Ttml` / `TranslationSource` / `WordTiming` / `WordFormats` / `LyricFetcher` / `HttpSource` / `Netease`(LRCLIB) / `QQMusic` / `Kugou`。
- hook 层与模块入口迁到 `core`，删除旧 `lib/Util.java`（-900 行）。
- 单测：`TextsTest` / `TtmlTest` / `TranslationSourceTest` / `WordTimingTest` / `WordFormatsTest`。
- CI（rewrite 分支）：assembleRelease + testDebugUnitTest 全绿；产物在 Actions artifact。

## 验收

- CI：`assembleRelease` + `testDebugUnitTest` 全绿；
- 真机：状态栏出词、逐字高亮、翻译、长句滚动、崩溃保护、设置页动画都正常；
- 配置键与老版本完全兼容（同一个 `lyricpatch.json` 能直接用）。