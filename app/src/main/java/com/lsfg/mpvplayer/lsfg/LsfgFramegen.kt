package com.lsfg.mpvplayer.lsfg

import android.content.Context
import android.hardware.HardwareBuffer
import android.view.Surface
import com.lsfg.android.session.NativeBridge
import com.lsfg.mpvplayer.data.FrameGenConfig
import com.lsfg.mpvplayer.util.DiagLog
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

/**
 * Kotlin facade for the Frayxel (FXFG) Vulkan/AHB framegen library.
 *
 * The real frame generation runs in libfxfg-android.so with embedded SPIR-V
 * shaders.
 */
object LsfgFramegen {
    const val OK = 0
    const val FRAMEGEN_DISABLED = 1
    const val SESSION_FAILED = -41

    private val loadResult: Result<Unit> = runCatching {
        NativeBridge.nativeVersion()
        Unit
    }

    val isAvailable: Boolean get() = loadResult.isSuccess

    fun version(): String =
        if (isAvailable) runCatching { NativeBridge.nativeVersion() }.getOrDefault("unknown")
        else "unavailable"

    fun swapchainDiag(): String =
        if (isAvailable) runCatching { NativeBridge.getSwapchainDiag() }.getOrDefault("")
        else ""

    fun cacheDir(context: Context): File = File(context.filesDir, "fxfg_spv")

    fun init(
        context: Context,
        width: Int,
        height: Int,
        multiplier: Int,
        config: FrameGenConfig,
        vsyncPeriodNs: Long,
    ): Int {
        if (!isAvailable) return SESSION_FAILED
        return runCatching {
            NativeBridge.initContext(
                cacheDir(context).absolutePath,
                width,
                height,
                multiplier.coerceIn(2, 6),
                config.halfFlow,
                config.performanceMode,
                config.wideMotion,
                config.gpuTiming,
            ).also {
                if (it == OK || it == FRAMEGEN_DISABLED) {
                    NativeBridge.setVsyncPeriodNs(vsyncPeriodNs)
                    NativeBridge.setBypass(config.bypass)
                }
            }
        }.getOrElse { SESSION_FAILED }
    }

    fun setBypass(bypass: Boolean) {
        if (!isAvailable) return
        runCatching { NativeBridge.setBypass(bypass) }
    }

    private val pushErrLogCount = AtomicInteger()
    private val outputErrLogCount = AtomicInteger()

    fun setOutputSurface(surface: Surface?, width: Int, height: Int) {
        if (!isAvailable) return
        runCatching { NativeBridge.setOutputSurface(surface, width, height) }
            .onFailure { t ->
                if (outputErrLogCount.getAndIncrement() < 5) {
                    DiagLog.log("lsfg-jni", "setOutputSurface 失败: $t")
                }
            }
    }

    /**
     * Queues a captured [HardwareBuffer] for the native FXFG loop.
     * Returns true only when the JNI call returned normally (the prebuilt
     * library may still drop the frame later; [stats] is authoritative).
     */
    fun pushFrame(buffer: HardwareBuffer, timestampNs: Long): Boolean {
        if (!isAvailable) return false
        return runCatching { NativeBridge.pushFrame(buffer, timestampNs) }
            .fold(
                onSuccess = { true },
                onFailure = { t ->
                    if (pushErrLogCount.getAndIncrement() < 5) {
                        DiagLog.log("lsfg-jni", "pushFrame 失败: $t")
                    }
                    false
                },
            )
    }

    fun setVsyncPeriodNs(periodNs: Long) {
        if (!isAvailable) return
        runCatching { NativeBridge.setVsyncPeriodNs(periodNs) }
    }

    fun destroy() {
        if (!isAvailable) return
        runCatching { NativeBridge.destroyContext() }
    }

    data class Stats(
        val generated: Long,
        val posted: Long,
        val unique: Long,
        val latencyMs: Double,
        val queueMs: Double,
        val flowMs: Double,
        val fusionMs: Double,
    )

    fun stats(): Stats? {
        if (!isAvailable) return null
        return runCatching {
            Stats(
                generated = NativeBridge.getGeneratedFrameCount(),
                posted = NativeBridge.getPostedFrameCount(),
                unique = NativeBridge.getUniqueCaptureCount(),
                latencyMs = NativeBridge.getAverageLatencyMs(),
                queueMs = NativeBridge.getAverageQueueMs(),
                flowMs = NativeBridge.getGpuFlowMs(),
                fusionMs = NativeBridge.getGpuFusionMs(),
            )
        }.getOrNull()
    }
}
