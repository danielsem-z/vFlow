package com.chaomixian.vflow.core.workflow.module.core

import android.content.Context
import com.chaomixian.vflow.R
import com.chaomixian.vflow.core.execution.ExecutionContext
import com.chaomixian.vflow.core.module.*
import com.chaomixian.vflow.core.types.VTypeRegistry
import com.chaomixian.vflow.core.types.basic.VBoolean
import com.chaomixian.vflow.core.workflow.model.ActionStep
import com.chaomixian.vflow.services.VFlowCoreBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.chaomixian.vflow.permissions.Permission
import com.chaomixian.vflow.permissions.PermissionManager

/**
 * 关闭屏幕模块（Beta）。
 * 使用 vFlow Core 关闭设备屏幕。
 */
class CoreSleepScreenModule : BaseModule() {

    override val id = "vflow.core.sleep_screen"
    override val metadata = ActionMetadata(
        name = "Turn off screen",  // Fallback
        nameStringRes = R.string.module_vflow_core_sleep_screen_name,
        description = "Turn off screen using vFlow Core",  // Fallback
        descriptionStringRes = R.string.module_vflow_core_sleep_screen_desc,
        iconRes = R.drawable.rounded_brightness_5_24,
        category = "Core (Beta)",
        categoryId = "core"
    )
    override val aiMetadata = directToolMetadata(
        riskLevel = AiModuleRiskLevel.STANDARD,
        directToolDescription = "Turn the screen off through vFlow Core.",
        workflowStepDescription = "Turn the screen off through vFlow Core.",
    )

    override fun getRequiredPermissions(step: ActionStep?): List<Permission> {
        return listOf(PermissionManager.CORE)
    }

    override fun getInputs(): List<InputDefinition> = emptyList()

    override fun getOutputs(step: ActionStep?): List<OutputDefinition> = listOf(
        OutputDefinition("success", "Success", VTypeRegistry.BOOLEAN.id, nameStringRes = R.string.output_vflow_core_sleep_screen_success_name)
    )

    override fun getSummary(context: Context, step: ActionStep): CharSequence {
        return context.getString(R.string.summary_vflow_core_sleep_screen)
    }

    override suspend fun execute(
        context: ExecutionContext,
        onProgress: suspend (ProgressUpdate) -> Unit
    ): ExecutionResult {
        // 1. 确保 Core 连接
        val connected = withContext(Dispatchers.IO) {
            VFlowCoreBridge.connect(context.applicationContext)
        }
        if (!connected) {
            return ExecutionResult.Failure(
                "Core Not Connected",
                "vFlow Core service not running. Please ensure Shizuku or Root permission is granted."
            )
        }

        onProgress(ProgressUpdate("Turning off screen via vFlow Core..."))

        // 2. 执行操作
        val success = VFlowCoreBridge.goToSleep()

        return if (success) {
            onProgress(ProgressUpdate("Screen turned off successfully"))
            ExecutionResult.Success(mapOf("success" to VBoolean(true)))
        } else {
            ExecutionResult.Failure("Execution failed", "vFlow Core failed to turn the screen off")
        }
    }
}
