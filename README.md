# MPV-FXFG Standalone

基于 `libmpv` 与 FXFG 的安卓视频插帧播放器（`arm64-v8a`），**支持天玑（Dimensity）处理器，安装即用**。

## 特点

- **天玑设备可用**：已在 vivo Pad 5（天玑 9300+ / MT6989T，Android 16）实机验证通过。
- **开箱防黑屏**：默认自动对齐 `RGBA8` 输出格式，避开部分天玑机型开启插帧后有声黑屏、定格的问题。
- **独立打包**：内置预编译 `libfxfg-android.so`，无需额外环境（Android 9+ / `arm64-v8a`）。

## 下载

前往 **[Releases](https://github.com/mengziBB/MPV-FXFG-Standalone/releases/latest)** 下载最新 APK。

> 安装包使用本地测试签名，仅用于自用与测试（同证书版本可直接覆盖升级），不用于商店分发。

## 开发者文档

- 本机编译指南：[docs/BUILD.md](./docs/BUILD.md)
- 构建与校验记录：[docs/build-notes/](./docs/build-notes/)
- 原工程说明留档：[docs/UPSTREAM_MPV_FXFG_README.md](./docs/UPSTREAM_MPV_FXFG_README.md)

## 来源与许可

本仓库为独立维护工程（非 Fork），基于 [xlocalmanx/MPV-FXFG](https://github.com/xlocalmanx/MPV-FXFG) 并打包 `dev.jdtech.mpv:libmpv`（GPL-3.0-or-later）；上游参考快照来自 [shiquc/Frayxel-Frame-Generation](https://github.com/shiquc/Frayxel-Frame-Generation)（MIT），着色器包含 [bloc97/Anime4K](https://github.com/bloc97/Anime4K)（MIT）。

主体工程遵循 [GPL-3.0](./LICENSE) 协议，分发 APK 请保留开源溯源与对应源码义务。
