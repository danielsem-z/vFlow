package com.chaomixian.vflow.core.workflow.module.triggers

import android.content.Context
import com.chaomixian.vflow.R
import com.chaomixian.vflow.core.execution.ExecutionContext
import com.chaomixian.vflow.core.module.*
import com.chaomixian.vflow.core.types.VTypeRegistry
import com.chaomixian.vflow.core.types.basic.VDictionary
import com.chaomixian.vflow.core.types.basic.VString
import com.chaomixian.vflow.core.workflow.model.ActionStep
import com.chaomixian.vflow.permissions.PermissionManager
import com.chaomixian.vflow.ui.workflow_editor.PillUtil

class BleNearbyTriggerModule : BaseModule() {
    companion object {
        const val EVENT_FOUND = "found"
        const val EVENT_LOST = "lost"
        const val EVENT_BOTH = "both"
        const val DEFAULT_AWAY_MINUTES = 5

        fun awayMinutes(value: Any?): Double =
            value?.toString()?.toDoubleOrNull()?.takeIf { it > 0 } ?: DEFAULT_AWAY_MINUTES.toDouble()
    }

    override val id = "vflow.trigger.ble_nearby"
    override val metadata = ActionMetadata(
        nameStringRes = R.string.module_vflow_trigger_ble_nearby_name,
        descriptionStringRes = R.string.module_vflow_trigger_ble_nearby_desc,
        name = "BLE Nearby Trigger",
        description = "Trigger when a Bluetooth LE device comes into or goes out of range",
        iconRes = R.drawable.rounded_bluetooth_24,
        category = "触发器",
        categoryId = "trigger"
    )
    override val requiredPermissions = listOf(PermissionManager.BLUETOOTH)
    override val uiProvider: ModuleUIProvider? = null

    override fun getInputs(): List<InputDefinition> = listOf(
        InputDefinition(
            id = "name_prefix",
            name = "Name Starts With",
            nameStringRes = R.string.param_vflow_trigger_ble_nearby_prefix_name,
            staticType = ParameterType.STRING,
            defaultValue = "",
            acceptsMagicVariable = false
        ),
        InputDefinition(
            id = "event",
            name = "Event",
            nameStringRes = R.string.param_vflow_trigger_ble_nearby_event_name,
            staticType = ParameterType.ENUM,
            defaultValue = EVENT_FOUND,
            options = listOf(EVENT_FOUND, EVENT_LOST, EVENT_BOTH),
            optionsStringRes = listOf(
                R.string.option_vflow_trigger_ble_nearby_found,
                R.string.option_vflow_trigger_ble_nearby_lost,
                R.string.option_vflow_trigger_ble_nearby_both
            ),
            acceptsMagicVariable = false,
            inputStyle = InputStyle.CHIP_GROUP
        ),
        InputDefinition(
            id = "away_minutes",
            name = "Minutes Unseen Before Out of Range",
            nameStringRes = R.string.param_vflow_trigger_ble_nearby_away_name,
            staticType = ParameterType.NUMBER,
            defaultValue = DEFAULT_AWAY_MINUTES,
            acceptsMagicVariable = false
        )
    )

    override fun getOutputs(step: ActionStep?): List<OutputDefinition> = listOf(
        OutputDefinition("event", "Event", VTypeRegistry.STRING.id, nameStringRes = R.string.param_vflow_trigger_ble_nearby_event_name),
        OutputDefinition("prefix", "Matched Prefix", VTypeRegistry.STRING.id, nameStringRes = R.string.output_vflow_trigger_ble_nearby_prefix_name),
        OutputDefinition("device_name", "Device Name", VTypeRegistry.STRING.id, nameStringRes = R.string.output_vflow_trigger_bluetooth_device_name_name),
        OutputDefinition("device_address", "Device Address", VTypeRegistry.STRING.id, nameStringRes = R.string.output_vflow_trigger_bluetooth_device_address_name)
    )

    override fun getSummary(context: Context, step: ActionStep): CharSequence {
        val eventInput = getInputs().first { it.id == "event" }
        val event = step.parameters["event"] as? String ?: EVENT_FOUND
        val prefix = step.parameters["name_prefix"] as? String ?: ""
        return PillUtil.buildSpannable(
            context,
            "${context.getString(R.string.summary_vflow_trigger_ble_nearby_prefix)} ",
            PillUtil.Pill(prefix, "name_prefix"),
            " ",
            PillUtil.createPillFromParam(event, eventInput, isModuleOption = true)
        )
    }

    override suspend fun execute(
        context: ExecutionContext,
        onProgress: suspend (ProgressUpdate) -> Unit
    ): ExecutionResult {
        onProgress(ProgressUpdate(appContext.getString(R.string.msg_vflow_trigger_ble_nearby_triggered)))
        val data = context.triggerData as? VDictionary
        return ExecutionResult.Success(
            getOutputs(null).associate { it.id to (data?.raw?.get(it.id) as? VString ?: VString("")) }
        )
    }
}
