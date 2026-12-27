// 文件: ShareModule.kt
// 描述: 定义了调用系统分享功能的模块。
package com.chaomixian.vflow.core.workflow.module.system

import android.content.Context
import com.chaomixian.vflow.R
import com.chaomixian.vflow.core.execution.ExecutionContext
import com.chaomixian.vflow.core.module.*
import com.chaomixian.vflow.core.types.VObject
import com.chaomixian.vflow.core.types.VTypeRegistry
import com.chaomixian.vflow.core.types.basic.VBoolean
import com.chaomixian.vflow.core.types.basic.VNull
import com.chaomixian.vflow.core.types.basic.VString
import com.chaomixian.vflow.core.types.complex.VImage
import com.chaomixian.vflow.core.workflow.model.ActionStep
import com.chaomixian.vflow.services.ExecutionUIService
import com.chaomixian.vflow.ui.workflow_editor.PillUtil

/**
 * “分享”模块。
 * 调用安卓系统的分享功能，可以分享文本或图片。
 */
class ShareModule : BaseModule() {

    override val id = "vflow.system.share"
    override val metadata = ActionMetadata(
        nameStringRes = R.string.module_vflow_system_share_name,
        descriptionStringRes = R.string.module_vflow_system_share_desc,
        name = "Share",  // Fallback
        description = "Use system share function to share text or images.",  // Fallback
        iconRes = R.drawable.rounded_ios_share_24, // 使用新图标
        category = "应用与系统",
        categoryId = "device"
    )

    override val aiMetadata = directToolMetadata(
        riskLevel = AiModuleRiskLevel.STANDARD,
        directToolDescription = "Open the Android share sheet for text or image content.",
        workflowStepDescription = "Open the Android share sheet for text or image content.",
        inputHints = mapOf(
            "content" to "Provide shareable text or an image object from a previous step."
        ),
        requiredInputIds = setOf("content")
    )

    // 定义输入参数
    override fun getInputs(): List<InputDefinition> = listOf(
        InputDefinition(
            id = "content",
            nameStringRes = R.string.param_vflow_system_share_content_name,
            name = "Share Content",  // Fallback
            staticType = ParameterType.ANY,
            defaultValue = "",
            acceptsMagicVariable = true,
            acceptedMagicVariableTypes = setOf(VTypeRegistry.STRING.id, VTypeRegistry.IMAGE.id), // 接受文本和图片
            supportsRichText = true  // 支持混合变量
        )
    )

    /**
     * 增加 success 输出以保持统一。
     */
    override fun getOutputs(step: ActionStep?): List<OutputDefinition> = listOf(
        OutputDefinition("success", "Success", VTypeRegistry.BOOLEAN.id, nameStringRes = R.string.output_vflow_system_share_success_name)
    )


    override fun getSummary(context: Context, step: ActionStep): CharSequence {
        val contentPill = PillUtil.createPillFromParam(
            step.parameters["content"],
            getInputs().find { it.id == "content" }
        )
        return PillUtil.buildSpannable(context, context.getString(R.string.summary_vflow_system_share_prefix), contentPill)
    }

    /**
     * 执行分享操作。
     * 现在会输出一个布尔值表示操作是否成功启动。
     */
    override suspend fun execute(
        context: ExecutionContext,
        onProgress: suspend (ProgressUpdate) -> Unit
    ): ExecutionResult {
        // 获取UI服务
        val uiService = context.services.get(ExecutionUIService::class)
            ?: return ExecutionResult.Failure("Service missing", "UI service unavailable for sharing.")

        // 获取内容变量
        val rawContent = context.getVariable("content")

        // 处理不同类型的内容
        val content: Any? = when (rawContent) {
            is VImage -> rawContent  // 图片变量直接使用，不解析
            is VNull -> null  // 空内容
            else -> {
                // 其他类型使用统一的变量访问方法获取字符串
                val strValue = context.getVariableAsString("content")
                if (strValue.isEmpty()) null else strValue
            }
        }

        if (content == null) {
            return ExecutionResult.Failure("Content is empty", "Nothing to share.")
        }

        onProgress(ProgressUpdate("Preparing to share..."))

        // 调用UI服务发起分享请求，并等待其完成
        val success = uiService.requestShare(content)

        if (success == true) {
            onProgress(ProgressUpdate("Share sheet opened"))
        } else {
            onProgress(ProgressUpdate("Sharing did not start or was cancelled"))
        }

        // 无论成功与否，都通过 success 输出返回结果
        return ExecutionResult.Success(mapOf("success" to VBoolean(success ?: false)))
    }
}
