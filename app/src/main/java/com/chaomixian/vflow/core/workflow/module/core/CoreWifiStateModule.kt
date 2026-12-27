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
 * 读取WiFi状态模块（Beta）。
 * 使用 vFlow Core 读取当前WiFi开关状态。
 */
class CoreWifiStateModule : BaseModule() {

    override val id = "vflow.core.wifi_state"
    override val metadata = ActionMetadata(
        name = "Get WiFi State",  // Fallback
        nameStringRes = R.string.module_vflow_core_wifi_state_name,
        description = "Use vFlow Core to read current WiFi switch state.",  // Fallback
        descriptionStringRes = R.string.module_vflow_core_wifi_state_desc,
        iconRes = R.drawable.rounded_android_wifi_3_bar_24,
        category = "Core (Beta)",
        categoryId = "core"
    )
    override val aiMetadata = directToolMetadata(
        riskLevel = AiModuleRiskLevel.READ_ONLY,
        directToolDescription = "Read the current Wi-Fi enabled state through vFlow Core.",
        workflowStepDescription = "Read Wi-Fi state through vFlow Core.",
    )

    override fun getRequiredPermissions(step: ActionStep?): List<Permission> {
        return listOf(PermissionManager.CORE)
    }

    override fun getInputs(): List<InputDefinition> = emptyList()

    override fun getOutputs(step: ActionStep?): List<OutputDefinition> = listOf(
        OutputDefinition("enabled", "Get WiFi State", VTypeRegistry.BOOLEAN.id, nameStringRes = R.string.output_vflow_core_wifi_state_enabled_name)
    )

    override fun getSummary(context: Context, step: ActionStep): CharSequence {
        return context.getString(R.string.summary_vflow_core_wifi_state)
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

        onProgress(ProgressUpdate("Reading WiFi state via vFlow Core..."))

        // 2. 执行操作
        val enabled = VFlowCoreBridge.isWifiEnabled()

        onProgress(ProgressUpdate("Wi-Fi state: ${if (enabled) "on" else "off"}"))
        return ExecutionResult.Success(mapOf("enabled" to VBoolean(enabled)))
    }
}
