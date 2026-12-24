# MPV-FXFG Standalone

> 独立归档与可复现构建仓库（非 Fork），锁定 Android MPV + Frayxel（FXFG）Vulkan Compute 实时插帧工程，防止上游仓库后续变动或消失影响构建与溯源。

## 1. 项目定位与来源说明

本仓库是 **独立归档 + 构建备份仓库**，不是 GitHub Fork，完整保留开源溯源信息：

| 组成 | 来源 | 本仓库位置 / 版本 |
| --- | --- | --- |
| 主体播放工程 | [`xlocalmanx/MPV-FXFG`](https://github.com/xlocalmanx/MPV-FXFG)（fork 基准：`mengziBB/MPV-FXFG`） | 根目录源码；commit `5cb82d7d7597a830831fd93a0409ed557074b3f4`，tag `1.0.3` |
| 上游插帧 SDK 快照 | [`shiquc/Frayxel-Frame-Generation`](https://github.com/shiquc/Frayxel-Frame-Generation) | `upstream/Frayxel-Frame-Generation/`；commit `ff148150241988225eae8f19eadaa23ad85fda00`（MIT） |
| Android 适配层 | 上游 `Frayxel-Android` | 未公开，因此**仓库内不包含其源码**；预编译二进制已内置于主体工程 |
| 原工程 README 留档 | `MPV-FXFG/README.md` 原文 | [`docs/UPSTREAM_MPV_FXFG_README.md`](docs/UPSTREAM_MPV_FXFG_README.md) |
| 构建与校验记录 | 本次实际构建产物 | [`docs/build-notes/`](docs/build-notes/) |

**核心差异与事实说明：**

- **SPIR-V 已内嵌在预编译库中**：`app/src/main/jniLibs/arm64-v8a/libfxfg-android.so` 已内嵌 SPIR-V 着色器字节码，仓库内**没有独立 `.spv` 文件**；`app/src/main/cpp/CMakeLists.txt` 虽引用 `../Frayxel-Android`，但 `app/build.gradle.kts` 未配置 `externalNativeBuild`，Gradle 构建不重编该 `.so`，因此无需 `Frayxel-Android` 源码即可产出 APK。
- **上游无 Android 代码**：`upstream/Frayxel-Frame-Generation/` 仅含 Windows/桌面侧 Vulkan 参考实现，不含 Android / `AHardwareBuffer` 适配代码，仅作参考快照留存。
- **内置二进制**：`app/src/main/jniLibs/arm64-v8a/` 包含 `libfxfg-android.so`（3,389,224 B）与 `libc++_shared.so`；`libmpv.so` 等由依赖 `dev.jdtech.mpv:libmpv:1.1.0` 提供。
- **Anime4K 着色器**：`app/src/main/assets/shaders/Anime4K/` 共 39 个 `.glsl`。
- 本仓库不含 `gradlew` / `gradle/wrapper`，构建时直接调用便携或本机 Gradle（见第 3 节）。

```text
MPV-FXFG-Standalone/
├── app/                                  # 主体 Android 工程（含 jniLibs/arm64-v8a/libfxfg-android.so 与 Anime4K 着色器）
├── build.gradle.kts, settings.gradle.kts, gradle.properties, LICENSE
├── docs/
│   ├── UPSTREAM_MPV_FXFG_README.md       # 原 MPV-FXFG README 原文
│   └── build-notes/                      # 脱敏后的 APK 校验与 Gradle 构建日志
│       ├── verify-apk.txt
│       ├── gradle-assembleDebug.log
│       └── gradle-assembleRelease.log
├── upstream/
│   └── Frayxel-Frame-Generation/         # 上游源码快照（MIT，含 LICENSE 与 PROVENANCE.md）
├── scripts/
│   └── build-apk.ps1                     # Windows + pwsh 参数化构建脚本（无任何密钥/个人路径）
├── .gitignore
└── README.md
```

## 2. APK 下载指引

请前往本仓库的 **Releases** 页面下载 tag **`v1.0.3-fxfg`** 下的附件（均为 `arm64-v8a`）：

| 附件 | 用途 | 签名 |
| --- | --- | --- |
| `MPV-FXFG_1.0.3-fxfg_vc6_release-testkey_arm64-v8a.apk` | **推荐装机/性能测试优先使用**（非 debuggable，体积更小） | 本地临时测试密钥（APK Signature Scheme v2） |
| `MPV-FXFG_1.0.3-fxfg_vc6_debug_arm64-v8a.apk` | 调试/排查问题使用 | Android Debug 默认测试证书（v2） |
| `SHA256SUMS.txt` | 上述两个 APK 的 SHA-256 校验值 | — |
| `verify-apk.txt` | 包名、版本、签名、`lib/` 与 `assets/` 组成校验记录 | — |

- 包信息：`applicationId = com.fxfg.mpvplayer`，`versionName = 1.0.3-fxfg`，`versionCode = 6`，`minSdk = 28`（Android 9+），`targetSdk = 35`，`compileSdk = 35`，仅 `arm64-v8a`。
- ⚠️ **Release 包使用本地临时测试密钥签名，仅用于自用/测试安装，不用于正式商店分发。** 正式分发请使用你自己的密钥重新签名或重新构建。
- 校验方法（PowerShell，下载目录内执行）：

```powershell
Get-FileHash .\MPV-FXFG_1.0.3-fxfg_vc6_release-testkey_arm64-v8a.apk -Algorithm SHA256
Get-FileHash .\MPV-FXFG_1.0.3-fxfg_vc6_debug_arm64-v8a.apk -Algorithm SHA256
# 与 SHA256SUMS.txt 中的值逐字比对
Get-Content .\SHA256SUMS.txt
```

## 兼容性与推荐设置（vivo / 天玑设备）

- **适用问题**：vivo Pad 5（`PA2553` / 天玑 9300+ `MT6989T` / Android 16）上开启 FXFG 后黑屏或定格，`[lsfg-stats]` 恒为 `generated=0 posted=0 unique=0`。根因是 `ImageReader` 的 `RGBA_8888 (0x1)` 与 mpv 默认的 `RGBX_8888 (0x2)` 输出冲突，每帧抛出 `UnsupportedOperationException`，并非 native 插帧计算失败。
- **修复版 `1.0.3-fxfg-fix1`（`versionCode 8`）**：应用仅在 `mpv.conf` 未显式配置 `egl-output-format` 时，于启动阶段自动注入 `egl-output-format=rgba8`；不会改写或覆盖已有的 `mpv.conf`，用户显式写入的值仍然优先。旧版或手动配置的临时绕过是 `egl-output-format=rgba8` + `hwdec=no`。
- **普通电视剧实测甜点**：`hwdec=no`（fix1 不自动注入，按需设置）；着色器变体选「标准」（`performanceMode=false`）；光流分辨率选「全分辨率」（`halfFlow=false`）；关闭「宽域运动」（`wideMotion=false`）；关闭「GPU 计时」（`gpuTiming=false`）；倍率 `3x` / `4x` 流畅且无明显果冻尾影。`egl-output-format=rgba8` 在 fix1 上可省略（已自动兜底），显式保留也兼容。
- **避坑**：`panscan=1.0` 会放大位移与压缩块、加剧光流撕裂；同时设置 `dither-depth=no` 与 `deband=no` 会产生被光流追踪的量化色块撕裂；带极端快闪灯光和 H.264 参考帧/时间戳异常的测试片（如 `01.mp4`）会放大伪影，不代表普通片源效果。
- 完整排查过程、源码证据、构建校验与上机验收步骤见 [`docs/debugging/2026-12-24-vivo-pad5-fxfg-compat.md`](docs/debugging/2026-12-24-vivo-pad5-fxfg-compat.md)。

## 3. 本机可复现构建（Windows + `pwsh`）

**已验证通过的环境组合**（PowerShell 7 全程执行，UTF-8 无 BOM）：

- PowerShell 7（`pwsh`，Windows 10/11 x64）
- OpenJDK 17（本次为 Microsoft Build of OpenJDK 17.0.21.1 LTS）
- Gradle 8.14.3（便携版）
- Android SDK：`platforms;android-35`、`build-tools;35.0.0`（另需 `cmdline-tools` 与 `platform-tools`）
- 版本配置：AGP 8.5.2、Kotlin 2.2.10、Compose BOM 2024.09.02、`dev.jdtech.mpv:libmpv:1.1.0`

**关键绕过项（脚本已自动处理前两项）：**

1. **仓库无 `gradlew` / `gradle/wrapper`**：需自行准备便携 Gradle 并直接用 `gradle.bat` 调用（本脚本通过 `-GradleExe` 或默认 `.tools\gradle-8.14.3\bin\gradle.bat` 定位）。
2. **清空 Termux 的 `aapt2` 硬编码路径**：`gradle.properties` 中 `android.aapt2FromMavenOverride=/data/data/com.termux/files/home/.lsfg-build/sdk/build-tools/35.0.0/aapt2` 在 Windows 无效；脚本会追加 `-Pandroid.aapt2FromMavenOverride=` 清空，回退到 SDK `build-tools\35.0.0` 自带 `aapt2.exe`。
3. **`compileSdk` 检查豁免**：`gradle.properties` 已设置 `android.experimental.disableCompileSdkChecks=true`，因为 `libmpv 1.1.0` AAR 元数据声明要求 `compileSdk 37`；实际 Java/Kotlin API 仅使用标准 `Context`/`Surface`/`Bitmap`，故保持 `compileSdk 35` 无需升级整套 AGP/SDK。

**工具目录约定（任选其一）：**

- 方式 A：把便携工具放到仓库根目录 `.tools\`（已被 `.gitignore` 忽略，不会提交）：
  - `.tools\jdk17\`（`bin\java.exe`）
  - `.tools\android-sdk\`（含 `platforms\android-35\`、`build-tools\35.0.0\`）
  - `.tools\gradle-8.14.3\bin\gradle.bat`
- 方式 B：用参数显式指定，或设置当前会话的 `JAVA_HOME` / `ANDROID_HOME`。

**用法：**

```powershell
# Debug（默认任务；自动使用本机 Android debug keystore 签名）
pwsh -NoProfile -File scripts\build-apk.ps1 -Task assembleDebug

# Release（需签名配置，见下）
pwsh -NoProfile -File scripts\build-apk.ps1 -Task assembleRelease

# 自定义工具路径 + 完整堆栈
pwsh -NoProfile -File scripts\build-apk.ps1 -Task assembleRelease `
    -JdkHome 'D:\tools\jdk17' -AndroidSdk 'D:\tools\android-sdk' `
    -GradleExe 'D:\tools\gradle-8.14.3\bin\gradle.bat' -Stacktrace
```

**自行创建测试签名 keystore（本仓库不包含任何签名密钥）：**

```powershell
# 1) 生成 PKCS12 keystore（请替换为你自己的强密码）
& "$env:JAVA_HOME\bin\keytool.exe" -genkeypair -v -keystore 'D:\keys\fxfg-test.jks' `
    -storetype PKCS12 -alias fxfg -keyalg RSA -keysize 2048 -validity 10000 `
    -storepass '<你的密码>' -keypass '<你的密码>' `
    -dname 'CN=FXFG Local Test, OU=LocalBuild, O=Local, C=CN'

# 2) 写入仓库根目录 local.properties（已被 .gitignore 忽略，切勿提交）：
#    fxfg.storeFile=D:/keys/fxfg-test.jks
#    fxfg.storePassword=<你的密码>
#    fxfg.keyAlias=fxfg
#    fxfg.keyPassword=<你的密码>
#    也可改用环境变量 FXFG_STORE_FILE / FXFG_STORE_PASSWORD / FXFG_KEY_ALIAS / FXFG_KEY_PASSWORD

# 3) 构建 Release
pwsh -NoProfile -File scripts\build-apk.ps1 -Task assembleRelease
```

- 脚本会自动创建 `.build-logs\` 并写入 UTF-8（无 BOM）日志，默认不进版本控制。
- 产物位置：`app\build\outputs\apk\debug\app-debug.apk` 与 `app\build\outputs\apk\release\app-release.apk`。
- 首次构建需联网访问 `google()`、`mavenCentral()`、`plugins.gradle.org` 与 `jitpack.io`。
- 本次实测曾出现：`mergeDebugJavaResource` 在 Windows 下偶发 `zip-cache` 文件占用（删除 `app\build\intermediates\incremental\debug-mergeJavaRes\zip-cache` 后重跑即可）；`lintVitalRelease` 打印 Kotlin 元数据版本不兼容告警（`2.2.0 vs 2.0.0`）但不阻断构建。

**归档校验记录**：`docs/build-notes/verify-apk.txt` 为两个 APK 的包信息与 `lib/`、`assets/` 校验摘要；`docs/build-notes/gradle-assembleDebug.log` 与 `gradle-assembleRelease.log` 为实际构建日志。日志中本机路径已脱敏为 `<WORKSPACE>`、`<HOME>`、`<GRADLE_USER_HOME>`、`<USER>` 占位符。

## 4. 许可协议与第三方声明

- 本仓库主体工程遵循 **GNU General Public License v3.0 or later（`GPL-3.0-or-later`）**，完整条款见根目录 [`LICENSE`](LICENSE)。主体源码源自 `MPV-FXFG`，并打包 `dev.jdtech.mpv:libmpv:1.1.0`（GPL-3.0-or-later）；分发 APK 时请遵守 GPLv3 对应源码提供义务。
- `upstream/Frayxel-Frame-Generation/`（含其 `LICENSE` 与 `PROVENANCE.md`）遵循 **MIT** 许可，版权归 `shiquc` 所有。
- `app/src/main/assets/shaders/Anime4K/` 着色器来自 `bloc97/Anime4K`，遵循 **MIT** 许可。
- 完整原始声明与致谢见 [`docs/UPSTREAM_MPV_FXFG_README.md`](docs/UPSTREAM_MPV_FXFG_README.md)。

## 5. 致谢与原 README 入口

- 原工程 README 全文：[`docs/UPSTREAM_MPV_FXFG_README.md`](docs/UPSTREAM_MPV_FXFG_README.md)
- 构建与校验记录：[`docs/build-notes/`](docs/build-notes/)（含 `verify-apk.txt`、两份 Gradle 构建日志）
- 感谢 [`xlocalmanx/MPV-FXFG`](https://github.com/xlocalmanx/MPV-FXFG)、[`shiquc/Frayxel-Frame-Generation`](https://github.com/shiquc/Frayxel-Frame-Generation)、[`bloc97/Anime4K`](https://github.com/bloc97/Anime4K)、[`jarnedemeulemeester/libmpv-android`](https://github.com/jarnedemeulemeester/libmpv-android) 等开源项目。
