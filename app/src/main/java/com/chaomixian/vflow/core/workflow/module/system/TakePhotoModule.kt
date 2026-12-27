// 文件: main/java/com/chaomixian/vflow/core/workflow/module/system/TakePhotoModule.kt
// 描述: 拍照模块，使用Android Camera2 API通过前置或后置摄像头在后台拍照并保存为图片文件
package com.chaomixian.vflow.core.workflow.module.system

import android.content.Context
import android.graphics.ImageFormat
import android.hardware.camera2.*
import android.media.ImageReader
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Environment
import android.os.Handler
import android.os.HandlerThread
import android.util.Size
import com.chaomixian.vflow.R
import com.chaomixian.vflow.core.execution.ExecutionContext
import com.chaomixian.vflow.core.execution.VariableResolver
import com.chaomixian.vflow.core.module.*
import com.chaomixian.vflow.core.module.InputDefinition.Companion.slider
import com.chaomixian.vflow.core.types.VTypeRegistry
import com.chaomixian.vflow.core.types.basic.VBoolean
import com.chaomixian.vflow.core.types.basic.VString
import com.chaomixian.vflow.core.types.complex.VFile
import com.chaomixian.vflow.core.types.complex.VImage
import com.chaomixian.vflow.core.workflow.model.ActionStep
import com.chaomixian.vflow.permissions.Permission
import com.chaomixian.vflow.permissions.PermissionManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

/**
 * 拍照模块
 * 使用Android Camera2 API通过前置或后置摄像头拍照并保存为图片文件
 */
class TakePhotoModule : BaseModule() {

    override val id = "vflow.device.take_photo"

    override val metadata = ActionMetadata(
        name = "Take Photo",
        nameStringRes = R.string.module_vflow_device_take_photo_name,
        description = "Take a photo using the front or rear camera and save as an image file.",
        descriptionStringRes = R.string.module_vflow_device_take_photo_desc,
        iconRes = R.drawable.rounded_photo_camera_24,
        category = "应用与系统",
        categoryId = "device"
    )

    override val aiMetadata = directToolMetadata(
        riskLevel = AiModuleRiskLevel.STANDARD,
        directToolDescription = "Take a photo using the front or back camera and save it to a file.",
        workflowStepDescription = "Take a photo using the front or back camera.",
        inputHints = mapOf(
            "camera" to "Camera lens facing: 'back' for rear camera or 'front' for front-facing camera.",
            "flash" to "Flash mode: 'off', 'auto', 'on', or 'torch'.",
            "quality" to "JPEG quality between 10 and 100 (default: 95).",
            "save_path" to "Optional output file path. If empty, saves to workflow temporary directory."
        ),
        requiredInputIds = setOf("camera")
    )

    companion object {
        const val CAMERA_BACK = "back"
        const val CAMERA_FRONT = "front"

        const val FLASH_OFF = "off"
        const val FLASH_AUTO = "auto"
        const val FLASH_ON = "on"
        const val FLASH_TORCH = "torch"

        private val CAMERA_OPTIONS = listOf(CAMERA_BACK, CAMERA_FRONT)
        private val FLASH_OPTIONS = listOf(FLASH_OFF, FLASH_AUTO, FLASH_ON, FLASH_TORCH)

        private val CAMERA_OPTION_RES = listOf(
            R.string.option_vflow_device_take_photo_camera_back,
            R.string.option_vflow_device_take_photo_camera_front
        )

        private val FLASH_OPTION_RES = listOf(
            R.string.option_vflow_device_take_photo_flash_off,
            R.string.option_vflow_device_take_photo_flash_auto,
            R.string.option_vflow_device_take_photo_flash_on,
            R.string.option_vflow_device_take_photo_flash_torch
        )

        private val CAMERA_LEGACY_MAP = mapOf(
            "后置" to CAMERA_BACK,
            "后置摄像头" to CAMERA_BACK,
            "前置" to CAMERA_FRONT,
            "前置摄像头" to CAMERA_FRONT
        )

        private val FLASH_LEGACY_MAP = mapOf(
            "关闭" to FLASH_OFF,
            "自动" to FLASH_AUTO,
            "开启" to FLASH_ON,
            "常亮" to FLASH_TORCH
        )
    }

    override fun getRequiredPermissions(step: ActionStep?): List<Permission> {
        return listOf(PermissionManager.CAMERA)
    }

    override fun getInputs(): List<InputDefinition> = listOf(
        InputDefinition(
            id = "camera",
            name = "Camera",
            staticType = ParameterType.ENUM,
            defaultValue = CAMERA_BACK,
            options = CAMERA_OPTIONS,
            optionsStringRes = CAMERA_OPTION_RES,
            legacyValueMap = CAMERA_LEGACY_MAP,
            inputStyle = InputStyle.CHIP_GROUP,
            acceptsMagicVariable = true,
            acceptedMagicVariableTypes = setOf(VTypeRegistry.STRING.id),
            nameStringRes = R.string.param_vflow_device_take_photo_camera_name
        ),
        InputDefinition(
            id = "flash",
            name = "Flash",
            staticType = ParameterType.ENUM,
            defaultValue = FLASH_OFF,
            options = FLASH_OPTIONS,
            optionsStringRes = FLASH_OPTION_RES,
            legacyValueMap = FLASH_LEGACY_MAP,
            inputStyle = InputStyle.CHIP_GROUP,
            acceptsMagicVariable = true,
            acceptedMagicVariableTypes = setOf(VTypeRegistry.STRING.id),
            nameStringRes = R.string.param_vflow_device_take_photo_flash_name
        ),
        InputDefinition(
            id = "quality",
            name = "Image Quality (10-100)",
            staticType = ParameterType.NUMBER,
            defaultValue = 95,
            sliderConfig = slider(10f, 100f, 1f),
            inputStyle = InputStyle.SLIDER,
            isFolded = true,
            acceptsMagicVariable = true,
            acceptedMagicVariableTypes = setOf(VTypeRegistry.NUMBER.id, VTypeRegistry.STRING.id),
            nameStringRes = R.string.param_vflow_device_take_photo_quality_name
        ),
        InputDefinition(
            id = "save_path",
            name = "Save Path (empty for auto-generate)",
            staticType = ParameterType.STRING,
            defaultValue = "",
            acceptsMagicVariable = true,
            acceptsNamedVariable = true,
            acceptedMagicVariableTypes = setOf(VTypeRegistry.STRING.id, VTypeRegistry.FILE.id),
            isFolded = true,
            nameStringRes = R.string.param_vflow_device_take_photo_save_path_name
        )
    )

    override fun getOutputs(step: ActionStep?): List<OutputDefinition> = listOf(
        OutputDefinition(
            id = "success",
            name = "Success",
            typeName = VTypeRegistry.BOOLEAN.id,
            nameStringRes = R.string.output_vflow_device_take_photo_success_name
        ),
        OutputDefinition(
            id = "image",
            name = "Image Object",
            typeName = VTypeRegistry.IMAGE.id,
            nameStringRes = R.string.output_vflow_device_take_photo_image_name
        ),
        OutputDefinition(
            id = "file",
            name = "File Object",
            typeName = VTypeRegistry.FILE.id,
            nameStringRes = R.string.output_vflow_device_take_photo_file_name
        ),
        OutputDefinition(
            id = "path",
            name = "File Path",
            typeName = VTypeRegistry.STRING.id,
            nameStringRes = R.string.output_vflow_device_take_photo_path_name
        )
    )

    override fun getSummary(context: Context, step: ActionStep): CharSequence {
        val camera = getInputs().normalizeEnumValue("camera", step.parameters["camera"] as? String) ?: CAMERA_BACK
        val cameraLabel = if (camera == CAMERA_FRONT) {
            context.getString(R.string.option_vflow_device_take_photo_camera_front)
        } else {
            context.getString(R.string.option_vflow_device_take_photo_camera_back)
        }
        return context.getString(R.string.summary_vflow_device_take_photo, cameraLabel)
    }

    override suspend fun execute(
        context: ExecutionContext,
        onProgress: suspend (ProgressUpdate) -> Unit
    ): ExecutionResult = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val inputs = getInputs()
        val cameraFacing = inputs.normalizeEnumValueOrNull("camera", context.getVariableAsString("camera", CAMERA_BACK))
            ?: return@withContext ExecutionResult.Failure(
                "Invalid camera parameter",
                "Unsupported camera \"${context.getVariableAsString("camera", "")}\", options: ${CAMERA_OPTIONS.joinToString()}。"
            )
        val flashMode = inputs.normalizeEnumValueOrNull("flash", context.getVariableAsString("flash", FLASH_OFF))
            ?: return@withContext ExecutionResult.Failure(
                "Invalid flash parameter",
                "Unsupported flash \"${context.getVariableAsString("flash", "")}\", options: ${FLASH_OPTIONS.joinToString()}。"
            )
        val qualityRaw = context.getVariableAsNumber("quality") ?: 95.0
        val quality = qualityRaw.toInt().coerceIn(10, 100)
        val customSavePathRaw = VariableResolver.resolve(context.getVariableAsString("save_path", ""), context).trim()

        val generatedName = "photo_${System.currentTimeMillis()}.jpg"
        val targetFile = when (val target = DeviceMediaSupport.resolveSaveTarget(
            rawPath = customSavePathRaw,
            defaultDir = context.workDir,
            defaultFileName = generatedName
        )) {
            is DeviceMediaSupport.SaveTarget.FileTarget -> target.file
            is DeviceMediaSupport.SaveTarget.Invalid -> return@withContext ExecutionResult.Failure(
                "Invalid save path",
                target.reason
            )
        }

        val cameraManager = appContext.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
            ?: return@withContext ExecutionResult.Failure("Failed to get the camera service", "CameraManager service unavailable.")

        onProgress(ProgressUpdate(appContext.getString(R.string.msg_vflow_device_take_photo_opening)))

        val lensLabel = if (cameraFacing == CAMERA_FRONT) "front" else "rear"
        val targetLensFacing = if (cameraFacing == CAMERA_FRONT) {
            CameraCharacteristics.LENS_FACING_FRONT
        } else {
            CameraCharacteristics.LENS_FACING_BACK
        }

        val cameraId = try {
            findCameraId(cameraManager, targetLensFacing)
        } catch (e: SecurityException) {
            return@withContext ExecutionResult.Failure(
                "Could not access the camera",
                DeviceCaptureMessages.cameraFailure(classifyDeviceAccessError(e), lensLabel, e.message)
            )
        } catch (e: CameraAccessException) {
            return@withContext ExecutionResult.Failure(
                "Could not access the camera",
                DeviceCaptureMessages.cameraFailure(classifyDeviceAccessError(e), lensLabel, e.message)
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return@withContext ExecutionResult.Failure(
                "Could not access the camera",
                DeviceCaptureMessages.cameraFailure(classifyDeviceAccessError(e), lensLabel, e.message)
            )
        }
        val resolvedCameraId = cameraId ?: return@withContext ExecutionResult.Failure(
            "Requested camera not found",
            "Not found on this device: ${lensLabel} camera; no other camera will be used instead."
        )

        val captureResult = withTimeoutOrNull(15000L) {
            performHeadlessCapture(
                cameraManager = cameraManager,
                cameraId = resolvedCameraId,
                flashMode = flashMode,
                quality = quality,
                targetFile = targetFile,
                onProgress = onProgress,
                context = appContext
            )
        }

        if (captureResult == null) {
            return@withContext ExecutionResult.Failure(
                "Photo timed out",
                "The photo did not finish within 15 seconds and the camera was released. Check whether the camera is in use or the app is in the background."
            )
        }

        if (captureResult.isFailure) {
            val error = captureResult.exceptionOrNull()
            val throwable = error ?: Exception("Unknown camera error")
            return@withContext ExecutionResult.Failure(
                "Photo failed",
                DeviceCaptureMessages.cameraFailure(
                    classifyDeviceAccessError(throwable),
                    lensLabel,
                    throwable.message
                )
            )
        }

        if (!targetFile.exists() || targetFile.length() == 0L) {
            return@withContext ExecutionResult.Failure("Photo failed", "The generated image is empty or missing.")
        }

        if (DeviceMediaSupport.shouldRequestMediaScan(targetFile, mediaScanExcludedRoots(appContext))) {
            try {
                MediaScannerConnection.scanFile(appContext, arrayOf(targetFile.absolutePath), arrayOf("image/jpeg"), null)
            } catch (_: Exception) {}
        }

        val fileUri = Uri.fromFile(targetFile)
        val imageObj = VImage(fileUri.toString())
        val fileObj = VFile(fileUri.toString(), "image/jpeg")

        ExecutionResult.Success(
            mapOf(
                "success" to VBoolean(true),
                "image" to imageObj,
                "file" to fileObj,
                "path" to VString(targetFile.absolutePath)
            )
        )
    }

    private fun findCameraId(cameraManager: CameraManager, desiredLensFacing: Int): String? {
        val cameras = cameraManager.cameraIdList.map { id ->
            DeviceMediaSupport.CameraFacing(
                id = id,
                lensFacing = cameraManager.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING)
            )
        }
        return DeviceMediaSupport.findCameraIdForFacing(cameras, desiredLensFacing)
    }

    private fun mediaScanExcludedRoots(context: Context): List<File> = buildList {
        addAll(
            listOfNotNull(
                context.filesDir,
                context.cacheDir,
                context.noBackupFilesDir,
                context.getExternalFilesDir(null),
                context.getExternalCacheDir()
            )
        )
        runCatching {
            add(File(Environment.getExternalStorageDirectory(), "Android/data"))
        }
    }

    private suspend fun performHeadlessCapture(
        cameraManager: CameraManager,
        cameraId: String,
        flashMode: String,
        quality: Int,
        targetFile: File,
        onProgress: suspend (ProgressUpdate) -> Unit,
        context: Context
    ): Result<File> = suspendCancellableCoroutine { continuation ->
        val handlerThread = HandlerThread("CameraBackgroundThread_${System.currentTimeMillis()}").apply { start() }
        val handler = Handler(handlerThread.looper)

        val isResumed = AtomicBoolean(false)
        var cameraDevice: CameraDevice? = null
        var captureSession: CameraCaptureSession? = null
        var imageReader: ImageReader? = null

        // 超时取消与正常完成可能同时触发，保证资源只释放一次。
        val cleanup = OneShotCleanup(
            listOf(
                { captureSession?.close() },
                { cameraDevice?.close() },
                { imageReader?.close() },
                { handlerThread.quitSafely() }
            )
        )

        fun safeResumeWith(result: Result<File>) {
            if (isResumed.compareAndSet(false, true)) {
                cleanup.close()
                continuation.resume(result)
            }
        }

        continuation.invokeOnCancellation {
            cleanup.close()
        }

        try {
            val characteristics = cameraManager.getCameraCharacteristics(cameraId)
            val map = characteristics.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            val jpegSizes: Array<Size> = map?.getOutputSizes(ImageFormat.JPEG) ?: emptyArray()

            val selectedSize = jpegSizes.maxByOrNull { it.width * it.height } ?: Size(1920, 1080)
            val reader = ImageReader.newInstance(selectedSize.width, selectedSize.height, ImageFormat.JPEG, 2)
            imageReader = reader

            reader.setOnImageAvailableListener({ ir ->
                val image = try {
                    ir.acquireLatestImage()
                } catch (e: Exception) {
                    null
                }

                if (image != null) {
                    try {
                        val planes = image.planes
                        val buffer: ByteBuffer = planes[0].buffer
                        val bytes = ByteArray(buffer.remaining())
                        buffer.get(bytes)

                        FileOutputStream(targetFile).use { out ->
                            out.write(bytes)
                            out.flush()
                        }
                        image.close()
                        safeResumeWith(Result.success(targetFile))
                    } catch (e: Exception) {
                        image.close()
                        safeResumeWith(Result.failure(e))
                    }
                }
            }, handler)

            val cameraCallback = object : CameraDevice.StateCallback() {
                override fun onOpened(camera: CameraDevice) {
                    cameraDevice = camera
                    try {
                        val sessionCallback = object : CameraCaptureSession.StateCallback() {
                            override fun onConfigured(session: CameraCaptureSession) {
                                captureSession = session
                                try {
                                    val captureBuilder = camera.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE).apply {
                                        addTarget(reader.surface)
                                        val afModes = characteristics.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES)
                                        set(CaptureRequest.CONTROL_AF_MODE, DeviceMediaSupport.selectAutoFocusMode(afModes))

                                        val hasFlash = characteristics.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                                        if (hasFlash) {
                                            when (flashMode) {
                                                FLASH_ON -> {
                                                    set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON_ALWAYS_FLASH)
                                                }
                                                FLASH_AUTO -> {
                                                    set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON_AUTO_FLASH)
                                                }
                                                FLASH_TORCH -> {
                                                    set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
                                                    set(CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_TORCH)
                                                }
                                                else -> {
                                                    set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
                                                    set(CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_OFF)
                                                }
                                            }
                                        }

                                        val sensorOrientation = characteristics.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 0
                                        val displayManager = context.getSystemService(Context.DISPLAY_SERVICE) as? android.hardware.display.DisplayManager
                                        val display = displayManager?.getDisplay(android.view.Display.DEFAULT_DISPLAY)
                                        val deviceRotation = display?.rotation ?: android.view.Surface.ROTATION_0
                                        val rotationDegrees = when (deviceRotation) {
                                            android.view.Surface.ROTATION_0 -> 0
                                            android.view.Surface.ROTATION_90 -> 90
                                            android.view.Surface.ROTATION_180 -> 180
                                            android.view.Surface.ROTATION_270 -> 270
                                            else -> 0
                                        }
                                        val facing = characteristics.get(CameraCharacteristics.LENS_FACING)
                                        val jpegOrientation = if (facing == CameraCharacteristics.LENS_FACING_FRONT) {
                                            (sensorOrientation + rotationDegrees) % 360
                                        } else {
                                            (sensorOrientation - rotationDegrees + 360) % 360
                                        }
                                        set(CaptureRequest.JPEG_ORIENTATION, jpegOrientation)
                                        set(CaptureRequest.JPEG_QUALITY, quality.toByte())
                                    }

                                    session.capture(captureBuilder.build(), null, handler)
                                } catch (e: Exception) {
                                    safeResumeWith(Result.failure(e))
                                }
                            }

                            override fun onConfigureFailed(session: CameraCaptureSession) {
                                safeResumeWith(Result.failure(Exception("Camera capture session setup failed")))
                            }
                        }

                        @Suppress("DEPRECATION")
                        camera.createCaptureSession(listOf(reader.surface), sessionCallback, handler)
                    } catch (e: Exception) {
                        safeResumeWith(Result.failure(e))
                    }
                }

                override fun onDisconnected(camera: CameraDevice) {
                    camera.close()
                    safeResumeWith(Result.failure(Exception("Camera disconnected")))
                }

                override fun onError(camera: CameraDevice, error: Int) {
                    camera.close()
                    val errorMsg = when (error) {
                        ERROR_CAMERA_IN_USE -> "Camera is in use by another app"
                        ERROR_MAX_CAMERAS_IN_USE -> "Maximum concurrent camera use reached"
                        ERROR_CAMERA_DISABLED ->
                            "The system disabled the camera.${DeviceCaptureMessages.BACKGROUND_HINT}"
                        ERROR_CAMERA_DEVICE -> "Fatal camera device error"
                        ERROR_CAMERA_SERVICE -> "Fatal camera service error"
                        else -> "Camera error code: $error"
                    }
                    safeResumeWith(Result.failure(Exception(errorMsg)))
                }
            }

            @Suppress("MissingPermission")
            cameraManager.openCamera(cameraId, cameraCallback, handler)
        } catch (e: Exception) {
            safeResumeWith(Result.failure(e))
        }
    }
}
