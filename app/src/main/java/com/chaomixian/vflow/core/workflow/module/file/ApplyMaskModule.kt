// 文件: ApplyMaskModule.kt
package com.chaomixian.vflow.core.workflow.module.file

import android.content.Context
import android.graphics.*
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
import com.google.android.material.shape.CornerFamily
import com.google.android.material.shape.MaterialShapeDrawable
import com.google.android.material.shape.ShapeAppearanceModel
import java.io.File
import java.io.FileOutputStream
import java.util.*
import kotlin.math.min

class ApplyMaskModule : BaseModule() {
    companion object {
        private const val MASK_SHAPE_ROUNDED_RECT = "rounded_rect"
    }

    override val id = "vflow.file.apply_mask"
    override val metadata = ActionMetadata(
        nameStringRes = R.string.module_vflow_file_apply_mask_name,
        descriptionStringRes = R.string.module_vflow_file_apply_mask_desc,
        name = "Apply Mask",
        description = "Apply Material You style rounded rectangle mask to image",
        iconRes = R.drawable.rounded_image_inset_24,
        category = "文件",
        categoryId = "file"
    )

    private val maskOptions = listOf(MASK_SHAPE_ROUNDED_RECT)

    override fun getInputs(): List<InputDefinition> = listOf(
        InputDefinition(
            id = "image",
            name = "Source Image",
            staticType = ParameterType.ANY,
            acceptsMagicVariable = true,
            acceptedMagicVariableTypes = setOf(VTypeRegistry.IMAGE.id),
            nameStringRes = R.string.param_vflow_file_source_image
        ),
        InputDefinition(
            id = "mask_shape",
            name = "Mask shape",
            staticType = ParameterType.ENUM,
            defaultValue = MASK_SHAPE_ROUNDED_RECT,
            options = maskOptions,
            acceptsMagicVariable = false,
            optionsStringRes = listOf(R.string.option_vflow_file_apply_mask_shape_rounded_rect),
            legacyValueMap = mapOf(
                "圆角矩形" to MASK_SHAPE_ROUNDED_RECT
            )
        )
    )

    override fun getOutputs(step: ActionStep?): List<OutputDefinition> = listOf(
        OutputDefinition("image", "Processed Image", VTypeRegistry.IMAGE.id)
    )

    override fun getSummary(context: Context, step: ActionStep): CharSequence {
        val inputs = getInputs()
        val imagePill = PillUtil.createPillFromParam(
            step.parameters["image"],
            inputs.find { it.id == "image" }
        )
        val maskShapePill = PillUtil.createPillFromParam(
            step.parameters["mask_shape"],
            inputs.find { it.id == "mask_shape" },
            isModuleOption = true
        )

        return PillUtil.buildSpannable(
            context,
            context.getString(R.string.summary_vflow_file_apply_mask_prefix),
            imagePill,
            context.getString(R.string.summary_vflow_file_apply_mask_middle),
            maskShapePill,
            context.getString(R.string.summary_vflow_file_apply_mask_suffix)
        )
    }

    override suspend fun execute(
        context: ExecutionContext,
        onProgress: suspend (ProgressUpdate) -> Unit
    ): ExecutionResult {
        val imageVar = context.getVariableAsImage("image")
            ?: return ExecutionResult.Failure("Parameter error", "Need an image variable as input.")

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

            val softwareBitmap = toSoftwareBitmap(originalBitmap)

            onProgress(ProgressUpdate("Applying rounded mask..."))

            val maskedBitmap = createRoundedBitmap(softwareBitmap)

            onProgress(ProgressUpdate("Saving processed image..."))
            // 使用 workDir
            val outputFile = File(context.workDir, "masked_${UUID.randomUUID()}.png")
            FileOutputStream(outputFile).use {
                maskedBitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
            }

            // 安全释放（softwareBitmap 如果等于 originalBitmap 则不要回收）
            if (softwareBitmap != originalBitmap) {
                softwareBitmap.recycle()
            }
            maskedBitmap.recycle()

            val outputUri = Uri.fromFile(outputFile).toString()
            ExecutionResult.Success(mapOf("image" to VImage(outputUri)))

        } catch (e: Exception) {
            ExecutionResult.Failure("Image Processing Error", e.localizedMessage ?: "Unknown error occurred")
        }
    }

    private fun toSoftwareBitmap(bitmap: Bitmap): Bitmap {
        return if (bitmap.config == Bitmap.Config.HARDWARE) {
            bitmap.copy(Bitmap.Config.ARGB_8888, true)
        } else bitmap
    }

    private fun createRoundedBitmap(src: Bitmap): Bitmap {
        val width = src.width
        val height = src.height
        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)

        val cornerRadius = min(width, height) * 0.15f

        val shapeModel = ShapeAppearanceModel.builder()
            .setAllCorners(CornerFamily.ROUNDED, cornerRadius)
            .build()
        val drawable = MaterialShapeDrawable(shapeModel)
        drawable.setBounds(0, 0, width, height)
        drawable.setTint(Color.WHITE)
        drawable.draw(canvas)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        canvas.drawBitmap(src, 0f, 0f, paint)

        return output
    }
}
