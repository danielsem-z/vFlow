// 文件: ImportImageModule.kt
// 描述: 定义了从设备存储中导入图片的模块。

package com.chaomixian.vflow.core.workflow.module.file

import android.content.Context
import com.chaomixian.vflow.R
import com.chaomixian.vflow.core.execution.ExecutionContext
import com.chaomixian.vflow.core.module.*
import com.chaomixian.vflow.core.types.VTypeRegistry
import com.chaomixian.vflow.core.types.complex.VImage
import com.chaomixian.vflow.core.workflow.model.ActionStep
import com.chaomixian.vflow.permissions.PermissionManager
import com.chaomixian.vflow.services.ExecutionUIService

/**
 * “导入图片”模块。
 * 唤起系统图片选择器，让用户选择一张图片，并将其作为 ImageVariable 输出。
 */
class ImportImageModule : BaseModule() {

    override val id = "vflow.file.import_image"
    override val metadata = ActionMetadata(
        nameStringRes = R.string.module_vflow_file_import_image_name,
        descriptionStringRes = R.string.module_vflow_file_import_image_desc,
        name = "Import Image",
        description = "Select an image from gallery or files",
        iconRes = R.drawable.rounded_add_photo_alternate_24,
        category = "文件",
        categoryId = "file"
    )

    // 此模块需要存储权限来读取图片
    override val requiredPermissions = listOf(PermissionManager.STORAGE)

    // 此模块没有输入
    override fun getInputs(): List<InputDefinition> = emptyList()

    // 输出一个图像变量
    override fun getOutputs(step: ActionStep?): List<OutputDefinition> = listOf(
        OutputDefinition("image", "Selected image", VTypeRegistry.IMAGE.id)
    )

    override fun getSummary(context: Context, step: ActionStep): CharSequence {
        return "Choose an image"
    }

    /**
     * 执行模块逻辑。
     */
    override suspend fun execute(
        context: ExecutionContext,
        onProgress: suspend (ProgressUpdate) -> Unit
    ): ExecutionResult {
        val uiService = context.services.get(ExecutionUIService::class)
            ?: return ExecutionResult.Failure("Service missing", "UI service unavailable for choosing an image.")

        onProgress(ProgressUpdate("Waiting for the user to choose an image..."))

        // 调用UI服务请求图片，并等待结果
        val imageUri = uiService.requestImage()
            ?: return ExecutionResult.Failure("User cancelled", "User cancelled the image choice.")

        val resultVariable = VImage(imageUri)

        onProgress(ProgressUpdate("Got image"))
        return ExecutionResult.Success(mapOf("image" to resultVariable))
    }
}