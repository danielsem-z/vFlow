// 文件: RotateImageModule.kt
// 描述: 旋转图像模块。
package com.chaomixian.vflow.core.workflow.module.file

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.net.Uri
import androidx.core.graphics.drawable.toBitmap
import coil.Coil
import coil.request.ImageRequest
import com.chaomixian.vflow.R
import com.chaomixian.vflow.core.execution.ExecutionContext
import com.chaomixian.vflow.core.module.*
import com.chaomixian.vflow.core.types.VTypeRegistry
import com.chaomixian.vflow.core.types.complex.VImage
import com.chaomixian.vflow.core.workflow.model.ActionStep
import com.chaomixian.vflow.ui.workflow_editor.PillUtil
import java.io.File
import java.io.FileOutputStream
import java.util.*

class RotateImageModule : BaseModule() {

    override val id = "vflow.file.rotate_image"
    override val metadata = ActionMetadata(
        name = "Rotate Image",  // Fallback
        nameStringRes = R.string.module_vflow_file_rotate_image_name,
        description = "Rotate image by specified angle.",  // Fallback
        descriptionStringRes = R.string.module_vflow_file_rotate_image_desc,
        iconRes = R.drawable.rounded_rotate_90_degrees_cw_24,
        category = "文件",
        categoryId = "file"
    )

    override fun getInputs(): List<InputDefinition> = listOf(
        InputDefinition(
            id = "image",
            name = "Source Image",
            staticType = ParameterType.ANY,
            acceptsMagicVariable = true,
            acceptedMagicVariableTypes = setOf(VTypeRegistry.IMAGE.id),
            nameStringRes = R.string.param_vflow_file_rotate_image_image_name
        ),
        InputDefinition(
            id = "degrees",
            name = "Rotation Angle",
            staticType = ParameterType.NUMBER,
            defaultValue = 90.0,
            acceptsMagicVariable = true,
            acceptedMagicVariableTypes = setOf(VTypeRegistry.NUMBER.id),
            nameStringRes = R.string.param_vflow_file_rotate_image_degrees_name
        )
    )

    override fun getOutputs(step: ActionStep?): List<OutputDefinition> = listOf(
        OutputDefinition("image", "Rotated Image", VTypeRegistry.IMAGE.id)
    )

    override fun getSummary(context: Context, step: ActionStep): CharSequence {
        val inputs = getInputs()
        val imagePill = PillUtil.createPillFromParam(
            step.parameters["image"],
            inputs.find { it.id == "image" }
        )
        val degreesPill = PillUtil.createPillFromParam(
            step.parameters["degrees"],
            inputs.find { it.id == "degrees" }
        )

        return PillUtil.buildSpannable(
            context,
            context.getString(R.string.summary_vflow_file_rotate_image_prefix),
            imagePill,
            context.getString(R.string.summary_vflow_file_rotate_image_rotate),
            degreesPill,
            context.getString(R.string.summary_vflow_file_rotate_image_degrees)
        )
    }

    override suspend fun execute(
        context: ExecutionContext,
        onProgress: suspend (ProgressUpdate) -> Unit
    ): ExecutionResult {
        val imageVar = context.getVariableAsImage("image")
            ?: return ExecutionResult.Failure("Parameter error", "Need an image variable as input.")

        val degrees = context.getVariableAsNumber("degrees")?.toFloat() ?: 90.0f

        val appContext = context.applicationContext
        onProgress(ProgressUpdate("Loading image..."))

        return try {
            val request = ImageRequest.Builder(appContext)
                .data(Uri.parse(imageVar.uriString))
                .allowHardware(false) // 禁止硬件位图
                .build()
            val result = Coil.imageLoader(appContext).execute(request)
            val originalBitmap = result.drawable?.toBitmap()
                ?: return ExecutionResult.Failure("Image Load Failed", "Could not load bitmap from URI: ${imageVar.uriString}")

            onProgress(ProgressUpdate("Rotating image..."))

            val matrix = Matrix().apply { postRotate(degrees) }
            val rotatedBitmap = Bitmap.createBitmap(originalBitmap, 0, 0, originalBitmap.width, originalBitmap.height, matrix, true)

            onProgress(ProgressUpdate("Saving processed image..."))
            // 使用 workDir
            val outputFile = File(context.workDir, "rotated_${UUID.randomUUID()}.png")
            FileOutputStream(outputFile).use {
                rotatedBitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
            }

            // 不回收 originalBitmap
            rotatedBitmap.recycle()

            val outputUri = Uri.fromFile(outputFile).toString()
            ExecutionResult.Success(mapOf("image" to VImage(outputUri)))

        } catch (e: Exception) {
            ExecutionResult.Failure("Image Processing Error", e.localizedMessage ?: "Unknown error occurred")
        }
    }
}
