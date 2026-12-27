package com.chaomixian.vflow.core.workflow.module.system

import android.content.Context
import com.chaomixian.vflow.R
import com.chaomixian.vflow.core.execution.ExecutionContext
import com.chaomixian.vflow.core.execution.VariableResolver
import com.chaomixian.vflow.core.execution.JsExecutor
import com.chaomixian.vflow.core.module.*
import com.chaomixian.vflow.core.types.VObjectFactory
import com.chaomixian.vflow.core.types.basic.VDictionary
import com.chaomixian.vflow.core.types.VTypeRegistry
import com.chaomixian.vflow.core.workflow.model.ActionStep
import com.chaomixian.vflow.ui.workflow_editor.PillUtil

/**
 * "JavaScript 脚本" 模块。
 * 允许用户编写和执行 JavaScript 脚本，可以调用其他模块作为函数，
 * 并处理输入输出，实现复杂的自定义逻辑。
 */
class JsModule : BaseModule() {

    override val id = "vflow.system.js"
    override val metadata = ActionMetadata(
        name = "JavaScript Script",  // Fallback
        nameStringRes = R.string.module_vflow_system_js_name,
        description = "Execute JavaScript script, can call other module functions.",  // Fallback
        descriptionStringRes = R.string.module_vflow_system_js_desc,
        iconRes = R.drawable.rounded_js_24,
        category = "应用与系统",
        categoryId = "device"
    )
    override val aiMetadata = AiModuleMetadata(
        usageScopes = setOf(AiModuleUsageScope.TEMPORARY_WORKFLOW),
        riskLevel = AiModuleRiskLevel.HIGH,
        workflowStepDescription = "Execute a JavaScript snippet with optional inputs and return a dictionary result.",
        inputHints = mapOf(
            "script" to "Full JavaScript source code.",
            "inputs" to "Optional dictionary of script inputs.",
        ),
        requiredInputIds = setOf("script"),
    )

    override val uiProvider: ModuleUIProvider? = JsModuleUIProvider()

    override fun getInputs(): List<InputDefinition> = listOf(
        InputDefinition(
            id = "script",
            name = "JavaScript Script",
            staticType = ParameterType.STRING,
            defaultValue = "vflow.device.toast({ message: 'Hello from JavaScript!' })\n\n// Read values from script inputs.\n// var myVar = inputs.my_variable\n\n// Return a dictionary as outputs.\nvar r = {};\nr.result = 1 + 1;\nr;",
            acceptsMagicVariable = true,
            acceptsInlineScript = false
        ),
        InputDefinition(
            id = "inputs",
            name = "Script Inputs",
            staticType = ParameterType.ANY,
            defaultValue = emptyMap<String, Any>(),
            acceptsMagicVariable = true
        )
    )

    override fun getOutputs(step: ActionStep?): List<OutputDefinition> = listOf(
        OutputDefinition("outputs", "Script Return Value", VTypeRegistry.DICTIONARY.id)
    )

    override fun getSummary(context: Context, step: ActionStep): CharSequence {
        val script = step.parameters["script"] as? String ?: "..."
        val firstLine = script.trim().lines().firstOrNull { it.isNotBlank() && !it.trim().startsWith("//") }
            ?: context.getString(R.string.summary_empty_script)

        val scriptPill = PillUtil.Pill(firstLine, "script")

        return PillUtil.buildSpannable(context,
            context.getString(R.string.summary_vflow_system_js_prefix),
            scriptPill
        )
    }

    override suspend fun execute(
        context: ExecutionContext,
        onProgress: suspend (ProgressUpdate) -> Unit
    ): ExecutionResult {
        val script = context.getVariableAsString("script", "")
        if (script.isNullOrBlank()) {
            return ExecutionResult.Failure("Script Error", "JavaScript script content cannot be empty.")
        }

        val scriptInputs = mutableMapOf<String, Any?>()
        val inputsObj = context.getVariable("inputs")
        val inputMappings = when (inputsObj) {
            is VDictionary -> inputsObj.raw.mapValues { it.value.asString() }
            else -> emptyMap()
        }

        inputMappings.forEach { (varName, variableRef) ->
            if (VariableResolver.hasVariableReference(variableRef)) {
                scriptInputs[varName] = VariableResolver.resolveValue(variableRef, context)
            } else {
                scriptInputs[varName] = variableRef
            }
        }

        onProgress(ProgressUpdate("Preparing JavaScript environment..."))
        val jsExecutor = JsExecutor(context)

        return try {
            onProgress(ProgressUpdate("Executing JavaScript script..."))
            val resultTable = jsExecutor.execute(script, scriptInputs)
            onProgress(ProgressUpdate("Script execution completed"))
            val vMap = resultTable.mapValues { VObjectFactory.from(it.value) }
            ExecutionResult.Success(mapOf("outputs" to VDictionary(vMap)))
        } catch (e: Exception) {
            ExecutionResult.Failure("JavaScript Script Execution Failed", e.localizedMessage ?: "Unknown error")
        }
    }
}
