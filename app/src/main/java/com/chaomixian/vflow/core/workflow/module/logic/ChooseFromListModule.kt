package com.chaomixian.vflow.core.workflow.module.logic

import android.content.Context
import com.chaomixian.vflow.R
import com.chaomixian.vflow.core.execution.ExecutionContext
import com.chaomixian.vflow.core.module.ActionMetadata
import com.chaomixian.vflow.core.module.BaseModule
import com.chaomixian.vflow.core.module.ExecutionResult
import com.chaomixian.vflow.core.module.InputDefinition
import com.chaomixian.vflow.core.module.OutputDefinition
import com.chaomixian.vflow.core.module.ParameterType
import com.chaomixian.vflow.core.module.ProgressUpdate
import com.chaomixian.vflow.core.types.VTypeRegistry
import com.chaomixian.vflow.core.types.basic.VList
import com.chaomixian.vflow.core.types.basic.VNumber
import com.chaomixian.vflow.core.workflow.model.ActionStep
import com.chaomixian.vflow.services.ExecutionUIService
import com.chaomixian.vflow.ui.workflow_editor.PillUtil

/** A single action that presents a list value and returns the item the user picks. */
class ChooseFromListModule : BaseModule() {
    override val id = "vflow.logic.list.choose"
    override val metadata = ActionMetadata(
        nameStringRes = R.string.module_vflow_logic_list_choose_name,
        descriptionStringRes = R.string.module_vflow_logic_list_choose_desc,
        name = "Choose from List",
        description = "Choose an item from an input list",
        iconRes = R.drawable.rounded_list_alt_check_24,
        category = "逻辑控制",
        categoryId = "logic"
    )

    override fun getInputs(): List<InputDefinition> = listOf(
        InputDefinition(
            id = "prompt",
            nameStringRes = R.string.param_vflow_logic_list_choose_prompt_name,
            name = "Prompt",
            staticType = ParameterType.STRING,
            defaultValue = "Choose an option",
            acceptsMagicVariable = false
        ),
        InputDefinition(
            id = "items",
            nameStringRes = R.string.param_vflow_logic_list_choose_items_name,
            name = "列表",
            staticType = ParameterType.ANY,
            acceptsMagicVariable = true,
            acceptsNamedVariable = true,
            acceptedMagicVariableTypes = setOf(VTypeRegistry.LIST.id)
        )
    )

    override fun getOutputs(step: ActionStep?): List<OutputDefinition> = listOf(
        OutputDefinition("selected_item", "Selected Item", VTypeRegistry.ANY.id, nameStringRes = R.string.output_vflow_logic_list_choose_selected_item_name),
        OutputDefinition("selected_index", "Selected Index", VTypeRegistry.NUMBER.id, nameStringRes = R.string.output_vflow_logic_list_choose_selected_index_name)
    )

    override fun getSummary(context: Context, step: ActionStep): CharSequence {
        val listPill = PillUtil.createPillFromParam(step.parameters["items"], getInputs()[1])
        return PillUtil.buildSpannable(
            context,
            context.getString(R.string.summary_vflow_logic_list_choose_prefix),
            listPill,
            context.getString(R.string.summary_vflow_logic_list_choose_suffix)
        )
    }

    override suspend fun execute(context: ExecutionContext, onProgress: suspend (ProgressUpdate) -> Unit): ExecutionResult {
        val items = (context.getVariable("items") as? VList)?.raw
            ?: return ExecutionResult.Failure("Invalid list", "Choose a list variable as input")
        if (items.isEmpty()) return ExecutionResult.Failure("List is empty", "No items to choose from")
        val uiService = context.services.get(ExecutionUIService::class)
            ?: return ExecutionResult.Failure("Service missing", "Could not show the list")
        val selectedIndex = uiService.requestMenuChoice(
            context.getVariableAsString("prompt", "Choose an option"),
            items.map { it.asString() }
        ) ?: return ExecutionResult.Failure("Deselected", "User cancelled the list")
        val selectedItem = items.getOrNull(selectedIndex)
            ?: return ExecutionResult.Failure("Invalid choice", "Selected item not found")
        onProgress(ProgressUpdate("Selected: ${selectedItem.asString()}"))
        return ExecutionResult.Success(
            mapOf(
                "selected_item" to selectedItem,
                "selected_index" to VNumber(selectedIndex + 1)
            )
        )
    }
}
