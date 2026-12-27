package com.chaomixian.vflow.core.workflow.module.core

import android.content.Context
import com.chaomixian.vflow.R
import com.chaomixian.vflow.core.execution.ExecutionContext
import com.chaomixian.vflow.core.module.*
import com.chaomixian.vflow.core.types.VTypeRegistry
import com.chaomixian.vflow.core.types.basic.VBoolean
import com.chaomixian.vflow.core.types.basic.VNumber
import com.chaomixian.vflow.core.workflow.model.ActionStep
import com.chaomixian.vflow.permissions.Permission
import com.chaomixian.vflow.permissions.PermissionManager
import com.chaomixian.vflow.services.VFlowCoreBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 音量状态读取模块（Beta）。
 * 使用 vFlow Core 读取不同音频流的当前音量。
 */
class CoreVolumeStateModule : BaseModule() {

    override val id = "vflow.core.volume_state"
    override val metadata = ActionMetadata(
        name = "Read Volume",
        nameStringRes = R.string.module_vflow_core_volume_state_name,
        description = "Read current volume levels for different audio streams using vFlow Core.",
        descriptionStringRes = R.string.module_vflow_core_volume_state_desc,
        iconRes = R.drawable.rounded_volume_up_24,
        category = "Core (Beta)",
        categoryId = "core"
    )
    override val aiMetadata = directToolMetadata(
        riskLevel = AiModuleRiskLevel.READ_ONLY,
        directToolDescription = "Read current audio stream volume percentages through vFlow Core.",
        workflowStepDescription = "Read current audio stream volumes through vFlow Core.",
    )

    override fun getRequiredPermissions(step: ActionStep?): List<Permission> {
        return listOf(PermissionManager.CORE)
    }

    // 音频流的最大音量（实际值）
    private val streamMaxVolumes = mapOf(
        "music" to 160,
        "notification" to 16,
        "ring" to 16,
        "system" to 16,
        "alarm" to 16,
        "call" to 5
    )

    /**
     * 将实际音量值转换为百分比（0-100）
     */
    private fun actualVolumeToPercent(stream: String, actualVolume: Int): Int {
        val maxVolume = streamMaxVolumes[stream] ?: 100
        return if (maxVolume > 0) (actualVolume * 100 / maxVolume) else 0
    }

    override fun getInputs(): List<InputDefinition> = listOf()

    override fun getOutputs(step: ActionStep?): List<OutputDefinition> = listOf(
        OutputDefinition("musicLevel", "Music Volume", VTypeRegistry.NUMBER.id, nameStringRes = R.string.output_vflow_core_volume_music_level_name),
        OutputDefinition("notificationLevel", "Notification Volume", VTypeRegistry.NUMBER.id, nameStringRes = R.string.output_vflow_core_volume_notification_level_name),
        OutputDefinition("ringLevel", "Ring Volume", VTypeRegistry.NUMBER.id, nameStringRes = R.string.output_vflow_core_volume_ring_level_name),
        OutputDefinition("systemLevel", "System Volume", VTypeRegistry.NUMBER.id, nameStringRes = R.string.output_vflow_core_volume_system_level_name),
        OutputDefinition("alarmLevel", "Alarm Volume", VTypeRegistry.NUMBER.id, nameStringRes = R.string.output_vflow_core_volume_alarm_level_name),
        OutputDefinition("callLevel", "Call Volume", VTypeRegistry.NUMBER.id, nameStringRes = R.string.output_vflow_core_volume_call_level_name),
        OutputDefinition("musicMax", "Music Max Volume", VTypeRegistry.NUMBER.id, nameStringRes = R.string.output_vflow_core_volume_music_max_name),
        OutputDefinition("notificationMax", "Notification Max Volume", VTypeRegistry.NUMBER.id, nameStringRes = R.string.output_vflow_core_volume_notification_max_name),
        OutputDefinition("ringMax", "Ring Max Volume", VTypeRegistry.NUMBER.id, nameStringRes = R.string.output_vflow_core_volume_ring_max_name),
        OutputDefinition("systemMax", "System Max Volume", VTypeRegistry.NUMBER.id, nameStringRes = R.string.output_vflow_core_volume_system_max_name),
        OutputDefinition("alarmMax", "Alarm Max Volume", VTypeRegistry.NUMBER.id, nameStringRes = R.string.output_vflow_core_volume_alarm_max_name),
        OutputDefinition("callMax", "Call Max Volume", VTypeRegistry.NUMBER.id, nameStringRes = R.string.output_vflow_core_volume_call_max_name)
    )

    override fun getSummary(context: Context, step: ActionStep): CharSequence {
        return context.getString(R.string.summary_vflow_core_volume_state)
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
                appContext.getString(R.string.error_vflow_core_not_connected),
                appContext.getString(R.string.error_vflow_core_service_not_running)
            )
        }

        // 2. 读取所有音量
        onProgress(ProgressUpdate(appContext.getString(R.string.msg_vflow_core_volume_state_reading)))
        val volumes = VFlowCoreBridge.getAllVolumes()

        return if (volumes != null) {
            onProgress(ProgressUpdate(appContext.getString(R.string.msg_vflow_core_volume_state_success)))
            ExecutionResult.Success(mapOf(
                "success" to VBoolean(true),
                "musicLevel" to VNumber(actualVolumeToPercent("music", volumes.musicCurrent).toLong()),
                "musicMax" to VNumber(100),
                "notificationLevel" to VNumber(actualVolumeToPercent("notification", volumes.notificationCurrent).toLong()),
                "notificationMax" to VNumber(100),
                "ringLevel" to VNumber(actualVolumeToPercent("ring", volumes.ringCurrent).toLong()),
                "ringMax" to VNumber(100),
                "systemLevel" to VNumber(actualVolumeToPercent("system", volumes.systemCurrent).toLong()),
                "systemMax" to VNumber(100),
                "alarmLevel" to VNumber(actualVolumeToPercent("alarm", volumes.alarmCurrent).toLong()),
                "alarmMax" to VNumber(100),
                "callLevel" to VNumber(actualVolumeToPercent("call", volumes.callCurrent).toLong()),
                "callMax" to VNumber(100)
            ))
        } else {
            ExecutionResult.Failure(appContext.getString(R.string.error_vflow_shizuku_shell_command_failed), appContext.getString(R.string.error_vflow_core_volume_state_failed))
        }
    }
}
