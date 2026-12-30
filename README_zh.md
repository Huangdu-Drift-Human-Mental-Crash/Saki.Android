# Saki.Android

[English](README.md) | 简体中文

面向 Subsonic / OpenSubsonic 音乐服务器的 Android 客户端，采用 Material 3 Expressive 界面。

> [!NOTE]
> 本项目仍处于活跃开发阶段，开发过程中大量使用了 AI 辅助编写代码，部分场景尚未充分测试，功能与交互仍可能调整。欢迎通过 Issue 反馈问题或提出建议。

![Saki.Android 界面预览](image/README/preview-zh.png)

## 简介

- **多服务器与多端点**：单个服务器配置可同时保存内网和外网地址，支持连接测试与切换。
- **离线下载与流媒体缓存**：支持单曲与歌单持久化离线下载，另提供可调上限的流媒体缓存、专辑/歌单预缓存以及断网时的离线降级浏览。
- **播放与音频控制**：支持 Wi-Fi / 移动网络分级音质与独立下载音质、原文件无法解码时自动回退转码、内置 16/24-bit ALAC 解码器、可配置缓冲策略以及音量均衡。
- **歌词显示**：支持通过 OpenSubsonic 获取同步歌词，并提供实验性的通知栏 / 蓝牙 / 车机歌词（支持调节提前量）。
- **界面与本地化**：适配竖屏与横屏布局，支持动态取色与多套预设主题色、字体缩放，内置英文与简体中文界面。

## 运行要求与下载

- **系统要求**：Android 7.0（API 24）及以上
- **服务端**：任意兼容 Subsonic 协议的服务端（推荐使用支持 OpenSubsonic 的服务端，如 Navidrome，以获得同步歌词和多艺术家元数据支持）

可从 [Releases](../../releases) 或最近的 [GitHub Actions](../../actions) 构建记录中获取 APK。

Debug 与 Release 安装包使用相同的包名但签名不同，在两个版本之间切换前需要先卸载已有版本。

## 使用文档

多端点配置、离线下载与流媒体缓存的区别、解码器与缓冲设置、常见问题排查等详细说明，请前往 **[Wiki](../../wiki)** 查看。

## 自行构建与参与贡献

本地构建需要 JDK 21 与 Android SDK：

```bash
./gradlew assembleDebug
```

- 签名构建、版本规则与 CI 产物说明：[docs/release.md](docs/release.md)
- 翻译贡献与文案规范：[docs/i18n.md](docs/i18n.md)
- 主要技术栈：Kotlin、Jetpack Compose、Media3（ExoPlayer）、Room、Hilt、Retrofit / OkHttp、Coil，具体版本以 [gradle/libs.versions.toml](gradle/libs.versions.toml) 为准。

## 致谢

`decoder-alac-java/` 中的内置 Java ALAC 解码器基于 [Java-Apple-Lossless-decoder](https://github.com/soiaf/Java-Apple-Lossless-decoder)（BSD 许可）修改。
