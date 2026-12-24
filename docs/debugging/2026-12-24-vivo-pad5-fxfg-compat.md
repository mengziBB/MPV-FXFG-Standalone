# vivo Pad 5 / 天玑 9300+（Android 16）FXFG 黑屏与格式冲突排查

> 对应分支：`fix/imagereader-rgbx-compat-20261224`
> 修复版：`1.0.3-fxfg-fix1`（`versionCode 8`）
> 排查日期：2026-12-24

## 1. 测试环境

| 项目 | 值 |
| --- | --- |
| 设备 | vivo Pad 5（型号 `PA2553`） |
| SoC / GPU | 联发科天玑 9300+（`MT6989T`） / Mali-G720 |
| 系统 | Android 16 |
| 应用包名 | `com.fxfg.mpvplayer` |
| 排查基线 | `1.0.3-fxfg-diag1`（`versionCode 7`，上一轮本地诊断构建，不在本仓库默认分支中） |
| 仓库基线 | `1.0.3-fxfg`（`versionCode 6`，tag `v1.0.3-fxfg`，commit `c2d11d8`） |
| 修复版 | `1.0.3-fxfg-fix1`（`versionCode 8`，本分支构建） |
| FXFG 原生库 | `app/src/main/jniLibs/arm64-v8a/libfxfg-android.so`（与基线完全一致，未改动） |

`versionCode` 从 diag1 的 7 继续递增到 8，因此 fix1 可以覆盖安装到 diag1（使用同一测试签名时无需先卸载）。

## 2. 现象与根因

### 2.1 现象

在 vivo Pad 5 上开启 FXFG 后：

- 音频正常，视频黑屏或定格，插帧统计长期为 `generated=0 posted=0 unique=0`。
- `wide=true` 时看到的画面定格，是输出切换阶段显示端保留旧显示帧所致；问题不在解码线程或音频线程。
- 音频独立走 `audiotrack`，所以不受捕获/输出链路失败影响。
- diag1 的 `[lsfg-cap]` 日志显示：捕获回调每帧抛出 `UnsupportedOperationException`，错误信息指出生产端格式 `0x2` 与 `ImageReader` 期望的 `0x1` 不匹配。
- `unique=0` 说明 native `pushFrame` 从未被调用（进入 `pushFrame` 后 `uniqueCount` 会先自增）；`generated` / `posted` 为 0 是 `ImageReader` 捕获端根本没有帧送入 FXFG 的结果，不是 Vulkan/FXFG 渲染器崩溃。

### 2.2 根因

`MpvController.startLsfg()` 创建抓帧 `ImageReader` 时使用：

- `PixelFormat.RGBA_8888`（`format=1`，`0x1`）
- `maxImages=5`
- `usage=0x303`：`USAGE_GPU_SAMPLED_IMAGE | USAGE_GPU_COLOR_OUTPUT | USAGE_CPU_READ_OFTEN`

而在该机型的 Android 16 / Mali 驱动上，mpv 通过 `vo=gpu` + `gpu-context=android` 输出到该 Surface 的缓冲区默认是 `RGBX_8888`（`0x2`）。`ImageReader` 的消费格式被固定为 `0x1`，与生产端的 `0x2` 冲突，导致 `acquireLatestImage()` / `image.hardwareBuffer` 每帧抛出 `UnsupportedOperationException`。

`1.0.3-fxfg` 基线的捕获回调使用空 `catch (_: Throwable) {}` 静默吞掉了这个异常，于是问题只表现为插帧统计恒为 0、画面定格/黑屏；diag1 补上限频诊断日志后才直接暴露为格式冲突。

## 3. 临时配置绕过

在 `mpv.conf` 中临时加上：

```ini
egl-output-format=rgba8
hwdec=no
```

- `egl-output-format=rgba8` 让 mpv 的 EGL 输出使用 RGBA8，与 `ImageReader` 的 `RGBA_8888 (0x1)` 匹配，直接消除格式冲突。
- `hwdec=no` 关闭 MediaCodec 硬件解码路径，是当次真机实测中与该格式选项一起验证通过的组合的一部分；它不是格式冲突本身的唯一修复项。
- 这是配置层绕过，不是源码层根治；在该组合下，普通电视剧的 3x / 4x 插帧可以正常工作。

## 4. 源码侧修复方式与 `egl-output-format` 依赖说明

### 4.1 下游消费方式：属于情况 B（HardwareBuffer GPU 零拷贝）

源码证据：

- `app/src/main/java/com/lsfg/mpvplayer/player/MpvController.kt` 的抓帧回调读取的是 `image.hardwareBuffer`，然后调用 `LsfgFramegen.pushFrame(buffer, ts)`；没有读取 `image.planes[0].buffer` 的 CPU 路径。
- `app/src/main/java/com/lsfg/mpvplayer/lsfg/LsfgFramegen.kt`：`pushFrame(buffer: HardwareBuffer, timestampNs: Long)` 调用 `NativeBridge.pushFrame(buffer, timestampNs)`。
- `app/src/main/java/com/lsfg/android/session/NativeBridge.kt`：`external fun pushFrame(hardwareBuffer: HardwareBuffer, timestampNs: Long)`。
- `app/src/main/cpp/fxfg_jni.cpp`：JNI `pushFrame` 通过 `AHardwareBuffer_fromHardwareBuffer()` 取 AHB，`importAhb()` 再将 AHB 以 Vulkan 外部内存方式导入。
- 仓库源码中不存在 `planes[...]` 的 CPU 帧读取路径。

因此本问题按附件中的 **情况 B（直接消费 `HardwareBuffer` 走 GPU 零拷贝）** 处理，而不是情况 A 的 CPU `image.planes[0].buffer` 路径。

### 4.2 未采用的方案及限制原因

| 方案 | 评估 | 结论 |
| --- | --- | --- |
| 情况 A 式：捕获到格式不匹配异常后，用 `PixelFormat.RGBX_8888 (0x2)` 重建 `ImageReader` | 当前不在 CPU 端读帧；且 `libfxfg-android.so` 是预编译库，仓库没有构建它（`app/build.gradle.kts` 未配置 `externalNativeBuild`，`fxfg_jni.cpp` 仅作参考未编入 APK）。改变送入 native 的 AHB 格式会改动与预编译库之间的隐式格式契约，无法在本仓库内验证所有路径。 | 不采用 |
| 改为 `ImageFormat.PRIVATE` + GPU usage flags | `PRIVATE` 要求去掉/调整 CPU usage，且 AHB 实际格式由驱动/生产者决定，会改变 native 侧看到的格式，同样无法用预编译 `libfxfg-android.so` 验证。 | 不采用 |
| 在启动/默认配置逻辑中，仅在用户未显式配置 `egl-output-format` 时注入 `egl-output-format=rgba8` | 从源头让 mpv 输出 `RGBA_8888 (0x1)`，与现有 `ImageReader` 的 `RGBA_8888` 和预编译 native 库完全对齐；不改二进制、不改协议、不改用户 `mpv.conf` 文件。 | **采用** |

### 4.3 实际改动

- `MpvController.ensureInit()` 的 `fallback(...)` 序列中新增：

  ```kotlin
  fallback("egl-output-format", "rgba8")
  ```

  `fallback()` 会先用 `MpvConfManager.mentions(conf, key)` 检查用户 `mpv.conf` 是否已经显式写过 `egl-output-format=...`（`mentions()` 忽略 `#` 注释行，支持 `--` 前缀和等号两侧空格）：
  - 没有配置：在 `mpvCore.init()` 前设置 `egl-output-format=rgba8`；
  - 已经配置：完全尊重用户的值，不再注入；
  - 整个过程中只读取 `mpv.conf`，**不会重写或覆盖用户已有的 `mpv.conf`**。

- `ImageReader` 保持 `PixelFormat.RGBA_8888`（`0x1`）、`maxImages=5`、`usage=0x303` 不变；未改动 `libfxfg-android.so`、`libc++_shared.so`、`libmpv.so` 或 `fxfg_jni.cpp`。

- 沿用并轻量收敛 diag1 的诊断能力（限频，不逐帧打印）：
  - `[opt] egl-output-format=...`：初始化后记录实际生效值；
  - `[lsfg-cap] ImageReader created ... usage=0x303 format=1 ...`：记录捕获端初始化参数；
  - `[lsfg-cap] err#n stage=...`：异常只记录前 5 次（`acquireLatestImage` / `hardwareBuffer` 访问 / `close`）；
  - `[lsfg-cap] cb=... pushOk=... pushErr=... fmt=...`：回调计数仅在首次及每 60 次回调汇总一次；
  - `[lsfg-jni] pushFrame 失败` / `setOutputSurface 失败`：JNI 异常各记录前 5 次；
  - `[surface] attachMpvTo ...`、`[mpv-geom]`、`[lsfg-stats]`：保留诊断字段（`current-vo`、`vo-configured`、`hwdec`、`hwdec-current`、`egl-output-format`、`estimated-frame-count` 等），统计仍按 5 秒周期输出。

### 4.4 是否仍依赖 `egl-output-format=rgba8`

**仍依赖 `RGBA_8888 (0x1)` 格式匹配，但 fix1 起不再依赖用户手工配置 `egl-output-format=rgba8`。**

- fix1 在 `mpv.conf` 没有显式 `egl-output-format` 时自动注入 `rgba8`，因此用户无需为了本问题手工添加该行；已有配置中包含 `egl-output-format=rgba8` 也完全兼容。
- 如果用户在 `mpv.conf` 中显式写了其他 `egl-output-format` 值（例如 `rgbx8`、`rgb10`），修复版会遵循用户配置，不会强行覆盖；此时若再次出现 `0x2`/`0x1` 冲突，删除该行或改为 `egl-output-format=rgba8` 即可。
- `hwdec=no` 不属于本次自动注入范围：它不影响 `RGBA_8888` 匹配，默认值仍是 `hwdec=mediacodec`，需要按下方实测甜点配置或自己的功耗/性能偏好显式设置。

## 5. 实测甜点配置（普通电视剧）

以下组合在 vivo Pad 5 上实测流畅且无明显果冻/尾影，适用于普通电视剧内容：

| 项目 | 推荐值 | 代码/配置对应 |
| --- | --- | --- |
| 解码 | `hwdec=no` | `mpv.conf`（fix1 不会自动注入，仍由用户设置） |
| EGL 输出格式 | `rgba8` | `mpv.conf` 可写 `egl-output-format=rgba8`；fix1 起未显式配置时自动注入，可省略 |
| 着色器变体 | 标准 | `FrameGenConfig.performanceMode=false` |
| 光流分辨率 | 全分辨率 | `FrameGenConfig.halfFlow=false` |
| 宽域运动 | 关 | `FrameGenConfig.wideMotion=false` |
| GPU 计时 | 关 | `FrameGenConfig.gpuTiming=false` |
| 倍率 | 3x / 4x | 2x–6x 范围中实测 3x / 4x 为甜点 |

说明：`hwdec=no` + `egl-output-format=rgba8` 是临时绕过期的完整组合；升级 fix1 后 `egl-output-format=rgba8` 已自动兜底，只需按需保留 `hwdec=no` 以及界面中的上述着色器/光流/宽域运动/GPU 计时选项即可。

## 6. 排错避坑结论

1. **`panscan=1.0` 会放大位移与压缩块**：画面被放大裁切后，光流需要追踪的位移变大，压缩块边缘被放大，容易产生更明显的光流撕裂/果冻。除非确有裁切需求，建议保持 `panscan=0`。
2. **`dither-depth=no` + `deband=no` 会制造被光流追踪的量化色块**：在渐变/暗场中会出现色带，光流会把色块边缘当成强运动边缘，进而产生块状撕裂。不要同时关闭两者。
3. **极端测试片不代表普通片源**：包含极端快闪灯光、并伴随 H.264 参考帧/时间戳异常的测试片（例如 `01.mp4`）会显著放大伪影和撕裂；这类片源上的表现不能直接用于否定普通电视剧/电影场景下的参数效果。
4. **`wide=true` 的定格不是独立的 wide motion 缺陷**：在格式冲突存在时，切到 wide 只会让切换阶段保留的旧显示帧问题更显眼；格式问题修复后再测 wide motion 才有意义。
5. **不要用 `generated/posted/unique` 全 0 直接推断 Vulkan 渲染器崩了**：先看 `[lsfg-cap]` 是否出现 `cb=` / `err#` / `pushOk`；若 `cb=0` 或 `err#` 为 `UnsupportedOperationException`，根因在 `ImageReader` 捕获格式匹配而不是 native 计算。

## 7. 后续待办

- **抓帧尺寸对齐视频实际分辨率/比例**：当前捕获尺寸按显示区域计算（长边上限 1920 并偶数化），曾出现在播放 `1280x536` 视频时抓 `1920x1348` 的情况，计算量和发热都偏高。后续应按视频实际分辨率/宽高比选择抓帧尺寸，本次为控制改动面暂不重构该逻辑。
- **硬件解码与默认预设测试矩阵**：按需补充 `hwdec=mediacodec` 与 `no`、不同倍率/着色器/光流/wide/timing 组合的测试矩阵，并记录功耗、发热、帧率与伪影表现。
- **更多机型验证**：在更多 MediaTek / Mali 与其他 GPU 设备上收集 `[opt]`、`[lsfg-cap]`、`[mpv-geom]`、`[lsfg-stats]` 日志，确认是否仍有需要特殊兜底的 EGL 输出格式组合。
- **原生化格式兼容**：若后续拿到 `libfxfg-android.so` 的可维护源码与构建链，再评估直接接受 `RGBX_8888 (0x2)` 或 `ImageFormat.PRIVATE` 的零拷贝捕获路径，替代当前的 `egl-output-format=rgba8` 兼容兜底。

## 附录 A：fix1 构建与校验摘要

- APK：`MPV-FXFG_1.0.3-fxfg-fix1_vc8_release-testkey_arm64-v8a.apk`
- 包名：`com.fxfg.mpvplayer`
- `versionCode`：`8`；`versionName`：`1.0.3-fxfg-fix1`
- ABI：仅 `arm64-v8a`
- 大小：`56,903,179` 字节
- SHA-256：`72f5d1730914cd88558ca6cd704b1872782c91399e47aeddcce307a762df0a41`
- 签名：APK Signature Scheme v2（本地测试证书，SHA-256 `d6c60885fd0d73af70faaa0872d43072bbb521c0492b4921a0d2866176c28470`，与 diag1 测试证书一致；仅用于自测安装，不用于商店分发）
- 包内 `lib/arm64-v8a/libfxfg-android.so` SHA-256：`9896ec74afb8e0a11e65dc9cc80df62b3b2e47f7881bf16035adda51c74411ca`（与基线一致）
- 原生命令示例（签名通过 `local.properties` 或环境变量 `FXFG_*` 提供）：

  ```powershell
  pwsh -NoProfile -File scripts\build-apk.ps1 -Task assembleRelease
  ```

### 上机验收日志对照

1. 启动播放并开启 FXFG 后，先看 `[opt]`：应出现 `egl-output-format=rgba8`（除非用户已显式配置其他值）。
2. 看 `[lsfg-cap] ImageReader created ... usage=0x303 format=1 ...`，确认捕获端参数未被改动。
3. 看 `[lsfg-cap] cb=... pushOk=... pushErr=... fmt=1 ...`：正常情况下 `pushOk` 随回调增长、`pushErr=0`，且不再出现 `UnsupportedOperationException` 的 `err#` 行。
4. 看 `[lsfg-stats] ... generated=... posted=... unique=...`：三项应随时间增长（非 0）。
5. 若仍出现 `pushOk=0` 或 `err#n ... UnsupportedOperationException`，优先检查 `mpv.conf` 是否显式写了冲突的 `egl-output-format`，以及 `[opt] egl-output-format=` 的实际生效值；再用 `[mpv-geom]` 的 `current-vo` / `vo-configured` / `hwdec-current` 判断 VO 是否真正完成重建。
