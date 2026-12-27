// main/java/com/chaomixian/vflow/core/workflow/module/logic/StopAndReturnModule.kt
package com.chaomixian.vflow.core.workflow.module.logic

import android.content.Context
import com.chaomixian.vflow.R
import com.chaomixian.vflow.core.execution.ExecutionContext
import com.chaomixian.vflow.core.module.*
import com.chaomixian.vflow.core.workflow.model.ActionStep
import com.chaomixian.vflow.ui.workflow_editor.PillUtil

/**
 * "停止并返回" 模块。
 * 立即终止当前工作流（或子工作流）的执行，并返回一个值。
 */
class StopAndReturnModule : BaseModule() {
    override val id = "vflow.logic.return"
    override val metadata = ActionMetadata(
        nameStringRes = R.string.module_vflow_logic_return_name,
        descriptionStringRes = R.string.module_vflow_logic_return_desc,
        name = "Stop and Return",
        description = "Stop current workflow execution and return a value",
        iconRes = R.drawable.rounded_output_24,
        category = "逻辑控制",
        categoryId = "logic"
    )

    override fun getInputs(): List<InputDefinition> = listOf(
        InputDefinition(
            id = "value",
            nameStringRes = R.string.param_vflow_logic_return_value_name,
            name = "Return Value",
            staticType = ParameterType.ANY,
            acceptsMagicVariable = true,
            acceptsNamedVariable = true
        )
    )

    override fun getSummary(context: Context, step: ActionStep): CharSequence {
        val valuePill = PillUtil.createPillFromParam(
            step.parameters["value"],
            getInputs().find { it.id == "value" }
        )
        return PillUtil.buildSpannable(context, context.getString(R.string.summary_vflow_logic_stop_and_return_prefix), valuePill)
    }

    override suspend fun execute(
        context: ExecutionContext,
        onProgress: suspend (ProgressUpdate) -> Unit
    ): ExecutionResult {
        onProgress(ProgressUpdate("Preparing return value..."))
        val returnValue = context.getVariable("value")
        return ExecutionResult.Signal(ExecutionSignal.Return(returnValue))
    }
}