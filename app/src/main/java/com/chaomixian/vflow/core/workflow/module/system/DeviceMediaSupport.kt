package com.chaomixian.vflow.core.workflow.module.system

import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 拍照/录音模块共享的纯 JVM 逻辑，便于单元测试。
 */
internal object DeviceMediaSupport {

    // CaptureRequest.CONTROL_AF_MODE_* 的数值，抽成常量以便 JVM 单测直接使用。
    const val AF_MODE_OFF = 0
    const val AF_MODE_CONTINUOUS_PICTURE = 4

    data class CameraFacing(val id: String, val lensFacing: Int?)

    sealed class SaveTarget {
        data class FileTarget(val file: File) : SaveTarget()
        data class Invalid(val reason: String) : SaveTarget()
    }

    /**
     * 统一的保存路径策略：
     * - 空路径 -> 默认目录 + 生成文件名
     * - 目录（以 / 结尾或已存在目录）-> 目录内生成文件名
     * - 文件路径 -> 直接使用
     * - 相对路径、content://、非法字符、无法创建的父目录 -> 明确失败
     */
    fun resolveSaveTarget(rawPath: String, defaultDir: File, defaultFileName: String): SaveTarget {
        val raw = rawPath.trim()
        if (raw.isEmpty()) {
            return resolveDirectoryTarget(defaultDir, defaultFileName, "Default save folder")
        }
        if (raw.contains('\u0000')) {
            return SaveTarget.Invalid("Save path contains an illegal character (NUL).")
        }
        if (raw.startsWith("content://", ignoreCase = true)) {
            return SaveTarget.Invalid("Save path must be a local file path, content:// URIs are not supported: $raw")
        }

        val localPath = if (raw.startsWith("file://", ignoreCase = true)) raw.substring(7) else raw
        val path = localPath.trim()
        if (path.isEmpty()) {
            return SaveTarget.Invalid("Save path is empty.")
        }

        val file = File(path)
        if (!file.isAbsolute) {
            return SaveTarget.Invalid("Save path must be absolute: $raw")
        }

        val directoryLike = path.endsWith("/") || path.endsWith(File.separator) || file.isDirectory
        if (directoryLike) {
            return resolveDirectoryTarget(file, defaultFileName, "Save folder")
        }

        val name = file.name
        if (name.isBlank() || name == "." || name == "..") {
            return SaveTarget.Invalid("Save path has no valid file name: $raw")
        }
        val parent = file.parentFile
            ?: return SaveTarget.Invalid("Save path must include a folder: $raw")
        if (!ensureDirectory(parent)) {
            return SaveTarget.Invalid("Could not create the save folder, or the path is not a folder: ${parent.absolutePath}")
        }
        return SaveTarget.FileTarget(file)
    }

    private fun resolveDirectoryTarget(dir: File, fileName: String, label: String): SaveTarget {
        if (!ensureDirectory(dir)) {
            return SaveTarget.Invalid("Could not create the ${label}, or the path is not a folder: ${dir.absolutePath}")
        }
        return SaveTarget.FileTarget(File(dir, fileName))
    }

    private fun ensureDirectory(dir: File): Boolean {
        if (dir.exists()) return dir.isDirectory
        return dir.mkdirs() && dir.isDirectory
    }

    /**
     * 只按镜头朝向匹配，找不到时返回 null，绝不回退到其它镜头。
     */
    fun findCameraIdForFacing(cameras: List<CameraFacing>, desiredLensFacing: Int): String? =
        cameras.firstOrNull { it.lensFacing == desiredLensFacing }?.id

    /**
     * 仅当设备声明支持连续自动对焦时才启用，否则使用 OFF。
     */
    fun selectAutoFocusMode(availableModes: IntArray?): Int =
        if (availableModes != null && AF_MODE_CONTINUOUS_PICTURE in availableModes) {
            AF_MODE_CONTINUOUS_PICTURE
        } else {
            AF_MODE_OFF
        }

    /**
     * 是否请求 MediaScanner 收录：排除应用私有目录与 Android/data，避免无效扫描。
     */
    fun shouldRequestMediaScan(file: File, excludedRoots: List<File>): Boolean {
        val target = file.absoluteFile.toPath().normalize().toFile()
        return excludedRoots.none { root ->
            val normalizedRoot = root.absoluteFile.toPath().normalize().toFile()
            target == normalizedRoot ||
                target.path.startsWith(normalizedRoot.path.trimEnd(File.separatorChar) + File.separator)
        }
    }
}

internal enum class DeviceAccessErrorKind {
    SECURITY,
    CAMERA_ACCESS,
    UNKNOWN
}

internal fun classifyDeviceAccessError(error: Throwable): DeviceAccessErrorKind = when {
    error is SecurityException -> DeviceAccessErrorKind.SECURITY
    error.javaClass.name == "android.hardware.camera2.CameraAccessException" -> DeviceAccessErrorKind.CAMERA_ACCESS
    else -> DeviceAccessErrorKind.UNKNOWN
}

internal object DeviceCaptureMessages {
    const val BACKGROUND_HINT =
        "Android 9+ blocks background camera/microphone access; keep vFlow in the foreground or run this workflow from a foreground service."

    fun cameraFailure(
        kind: DeviceAccessErrorKind,
        lensLabel: String,
        detail: String?
    ): String {
        val suffix = detailSuffix(detail)
        return when (kind) {
            DeviceAccessErrorKind.SECURITY ->
                "Camera permission denied or camera access blocked by the system, check the camera permission.$BACKGROUND_HINT$suffix"
            DeviceAccessErrorKind.CAMERA_ACCESS ->
                "Could not open the ${lensLabel} camera; check that the camera permission is granted, no other app is using it, and the app is in the foreground.$BACKGROUND_HINT$suffix"
            DeviceAccessErrorKind.UNKNOWN ->
                "The ${lensLabel} camera failed; check that the camera permission is granted and the app is in the foreground.$BACKGROUND_HINT$suffix"
        }
    }

    fun microphoneFailure(kind: DeviceAccessErrorKind, detail: String?): String {
        val suffix = detailSuffix(detail)
        return when (kind) {
            DeviceAccessErrorKind.SECURITY ->
                "Microphone permission denied or recording blocked by the system, check the recording permission.$BACKGROUND_HINT$suffix"
            DeviceAccessErrorKind.CAMERA_ACCESS ->
                "The system restricted audio capture, check the recording permission.$BACKGROUND_HINT$suffix"
            DeviceAccessErrorKind.UNKNOWN ->
                "Failed to start recording; check that the permission is granted and no other app is using the microphone.$BACKGROUND_HINT$suffix"
        }
    }

    private fun detailSuffix(detail: String?): String {
        val text = detail?.trim().orEmpty()
        return if (text.isEmpty()) "" else "（$text）"
    }
}

/**
 * 保证清理动作只执行一次，且任何一个清理动作抛异常都不影响后续清理。
 */
internal class OneShotCleanup(private val actions: List<() -> Unit>) {
    private val closed = AtomicBoolean(false)

    val isClosed: Boolean
        get() = closed.get()

    fun close() {
        if (!closed.compareAndSet(false, true)) return
        for (action in actions) {
            try {
                action()
            } catch (_: Throwable) {
                // 清理阶段必须吞掉所有异常，避免覆盖原始结果或取消信号。
            }
        }
    }
}

/**
 * MediaRecorder 的 stop/reset/release 只执行一次，取消或异常路径都安全。
 */
internal class OneShotRecorderShutdown(
    stop: () -> Unit,
    reset: () -> Unit,
    release: () -> Unit
) {
    private val cleanup = OneShotCleanup(listOf(stop, reset, release))

    fun shutdown() = cleanup.close()
}
