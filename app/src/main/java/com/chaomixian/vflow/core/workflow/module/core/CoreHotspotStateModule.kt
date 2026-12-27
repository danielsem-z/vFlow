package com.chaomixian.vflow.core.workflow.module.core

import android.content.Context
import com.chaomixian.vflow.R
import com.chaomixian.vflow.core.execution.ExecutionContext
import com.chaomixian.vflow.core.module.ActionMetadata
import com.chaomixian.vflow.core.module.BaseModule
import com.chaomixian.vflow.core.module.ExecutionResult
import com.chaomixian.vflow.core.module.InputDefinition
import com.chaomixian.vflow.core.module.OutputDefinition
import com.chaomixian.vflow.core.module.ProgressUpdate
import com.chaomixian.vflow.core.types.VTypeRegistry
import com.chaomixian.vflow.core.types.basic.VBoolean
import com.chaomixian.vflow.core.workflow.model.ActionStep
import com.chaomixian.vflow.permissions.Permission
import com.chaomixian.vflow.permissions.PermissionManager
import com.chaomixian.vflow.services.VFlowCoreBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class CoreHotspotStateModule : BaseModule() {
    override val id = "vflow.core.hotspot_state"
    override val metadata = ActionMetadata(
        name = "Get Hotspot State",
        nameStringRes = R.string.module_vflow_core_hotspot_state_name,
        description = "Use vFlow Core to read the current Wi-Fi hotspot switch state.",
        descriptionStringRes = R.string.module_vflow_core_hotspot_state_desc,
        iconRes = R.drawable.rounded_wifi_tethering_24,
        category = "Core (Beta)",
        categoryId = "core"
    )

    override fun getRequiredPermissions(step: ActionStep?): List<Permission> {
        return listOf(PermissionManager.CORE_ROOT)
    }

    override fun getInputs(): List<InputDefinition> = emptyList()

    override fun getOutputs(step: ActionStep?): List<OutputDefinition> = listOf(
        OutputDefinition("enabled", "Hotspot State", VTypeRegistry.BOOLEAN.id, nameStringRes = R.string.output_vflow_core_hotspot_state_enabled_name)
    )

    override fun getSummary(context: Context, step: ActionStep): CharSequence {
        return context.getString(R.string.summary_vflow_core_hotspot_state)
    }

    override suspend fun execute(
        context: ExecutionContext,
        onProgress: suspend (ProgressUpdate) -> Unit
    ): ExecutionResult {
        val connected = withContext(Dispatchers.IO) {
            VFlowCoreBridge.connect(context.applicationContext)
        }
        if (!connected) {
            return ExecutionResult.Failure(
                "Core Not Connected",
                "vFlow Core service not running. Please ensure Shizuku or Root permission is granted."
            )
        }

        if (VFlowCoreBridge.privilegeMode != VFlowCoreBridge.PrivilegeMode.ROOT) {
            return ExecutionResult.Failure(
                appContext.getString(R.string.error_vflow_core_hotspot_permission_denied),
                appContext.getString(R.string.error_vflow_core_hotspot_root_required)
            )
        }

        onProgress(ProgressUpdate("Reading hotspot state with vFlow Core..."))
        val enabled = VFlowCoreBridge.isHotspotEnabled()
        onProgress(ProgressUpdate("Hotspot state: ${if (enabled) "on" else "off"}"))
        return ExecutionResult.Success(mapOf("enabled" to VBoolean(enabled)))
    }
}
