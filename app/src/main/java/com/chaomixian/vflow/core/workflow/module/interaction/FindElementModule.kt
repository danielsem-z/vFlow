// 文件: main/java/com/chaomixian/vflow/core/workflow/module/interaction/FindElementModule.kt
package com.chaomixian.vflow.core.workflow.module.interaction

import android.content.Context
import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import com.chaomixian.vflow.R
import com.chaomixian.vflow.core.execution.ExecutionContext
import com.chaomixian.vflow.core.module.*
import com.chaomixian.vflow.core.types.VTypeRegistry
import com.chaomixian.vflow.core.types.basic.VBoolean
import com.chaomixian.vflow.core.types.basic.VNull
import com.chaomixian.vflow.core.types.basic.VNumber
import com.chaomixian.vflow.core.types.basic.VString
import com.chaomixian.vflow.core.types.complex.VCoordinateRegion
import com.chaomixian.vflow.core.types.complex.VScreenElement
import com.chaomixian.vflow.core.workflow.model.ActionStep
import com.chaomixian.vflow.permissions.PermissionManager
import com.chaomixian.vflow.services.AccessibilityService as VFlowAccessibilityService
import com.chaomixian.vflow.ui.workflow_editor.PillUtil
import java.util.regex.Pattern

/**
 * 查找屏幕控件模块
 * 支持通过多种属性组合查找控件
 */
class FindElementModule : BaseModule() {

    override val id = "vflow.interaction.find_element"
    override val metadata = ActionMetadata(
        name = "Find Element",  // Fallback
        nameStringRes = R.string.module_vflow_interaction_find_element_name,
        description = "Find screen elements by text, ID, region and other properties, supports multi-property combination filtering",  // Fallback
        descriptionStringRes = R.string.module_vflow_interaction_find_element_desc,
        iconRes = R.drawable.rounded_search_24,
        category = "界面交互",
        categoryId = "interaction"
    )
    override val aiMetadata = directToolMetadata(
        riskLevel = AiModuleRiskLevel.READ_ONLY,
        directToolDescription = "Find accessibility UI elements by text, view id, class, region, or state filters. Use this both to locate a specific control and to inspect the current screen via `all_elements` before interacting. Prefer this over OCR when the target is part of the accessibility tree.",
        workflowStepDescription = "Find accessibility UI elements by text, id, class, or region filters.",
        inputHints = mapOf(
            "text" to "Visible UI text to match. Leave blank when the text is unknown and you want a broader screen scan.",
            "view_id" to "Android accessibility view id such as com.android.settings:id/title when known.",
            "class_name" to "Android widget class such as android.widget.Button when needed.",
            "search_region" to "Optional coordinate region to limit the search area. When text/id/class are unknown, combine a region or boolean filters with `all_elements` to inspect the screen first.",
            "result_selection" to "How to choose one element when multiple matches are found. Read `all_elements` when you need the whole control snapshot instead of just one match.",
        ),
    )
    override val requiredPermissions = listOf(PermissionManager.ACCESSIBILITY)

    companion object {
        const val MATCH_CONTAINS = "contains"
        const val MATCH_EXACT = "exact"
        const val MATCH_STARTS_WITH = "starts_with"
        const val MATCH_REGEX = "regex"
        const val RESULT_FIRST = "first"
        const val RESULT_LAST = "last"
        const val RESULT_CENTER = "closest_center"
        const val RESULT_TOP = "closest_top"

        val matchModeOptions = listOf(MATCH_CONTAINS, MATCH_EXACT, MATCH_STARTS_WITH, MATCH_REGEX)
        val resultSelectionOptions = listOf(RESULT_FIRST, RESULT_LAST, RESULT_CENTER, RESULT_TOP)
    }

    override fun getInputs(): List<InputDefinition> = listOf(
        // === 文本匹配 ===
        InputDefinition("text", "Control Text", ParameterType.STRING, "", acceptsMagicVariable = true, supportsRichText = false, hint = "Element Text", nameStringRes = R.string.param_vflow_interaction_find_element_text_name),
        InputDefinition("text_match_mode", "文本匹配模式", ParameterType.ENUM, MATCH_CONTAINS, options = FindElementModule.matchModeOptions, optionsStringRes = listOf(R.string.option_vflow_interaction_find_element_match_contains, R.string.option_vflow_interaction_find_element_match_exact, R.string.option_vflow_interaction_find_element_match_start, R.string.option_vflow_interaction_find_element_match_regex), legacyValueMap = mapOf("包含" to MATCH_CONTAINS, "Contains" to MATCH_CONTAINS, "完全匹配" to MATCH_EXACT, "Exact Match" to MATCH_EXACT, "开头是" to MATCH_STARTS_WITH, "Starts With" to MATCH_STARTS_WITH, "正则表达式" to MATCH_REGEX, "Regex" to MATCH_REGEX), acceptsMagicVariable = false, isFolded = true, nameStringRes = R.string.param_vflow_interaction_find_element_text_match_mode_name),

        // === ID 匹配 ===
        InputDefinition("view_id", "Control ID", ParameterType.STRING, "", acceptsMagicVariable = true, supportsRichText = false, hint = "Element ID", nameStringRes = R.string.param_vflow_interaction_find_element_view_id_name),
        InputDefinition("id_match_mode", "ID匹配模式", ParameterType.ENUM, MATCH_CONTAINS, options = matchModeOptions, optionsStringRes = listOf(R.string.option_vflow_interaction_find_element_match_contains, R.string.option_vflow_interaction_find_element_match_exact, R.string.option_vflow_interaction_find_element_match_start, R.string.option_vflow_interaction_find_element_match_regex), legacyValueMap = mapOf("包含" to MATCH_CONTAINS, "Contains" to MATCH_CONTAINS, "完全匹配" to MATCH_EXACT, "Exact Match" to MATCH_EXACT, "开头是" to MATCH_STARTS_WITH, "Starts With" to MATCH_STARTS_WITH, "正则表达式" to MATCH_REGEX, "Regex" to MATCH_REGEX), acceptsMagicVariable = false, isFolded = true, nameStringRes = R.string.param_vflow_interaction_find_element_id_match_mode_name),

        // === 类名匹配 ===
        InputDefinition("class_name", "Class Name", ParameterType.STRING, "", acceptsMagicVariable = true, supportsRichText = false, hint = "Class Name", nameStringRes = R.string.param_vflow_interaction_find_element_class_name_name),
        InputDefinition("class_match_mode", "类名匹配模式", ParameterType.ENUM, MATCH_EXACT, options = matchModeOptions, optionsStringRes = listOf(R.string.option_vflow_interaction_find_element_match_contains, R.string.option_vflow_interaction_find_element_match_exact, R.string.option_vflow_interaction_find_element_match_start, R.string.option_vflow_interaction_find_element_match_regex), legacyValueMap = mapOf("包含" to MATCH_CONTAINS, "Contains" to MATCH_CONTAINS, "完全匹配" to MATCH_EXACT, "Exact Match" to MATCH_EXACT, "开头是" to MATCH_STARTS_WITH, "Starts With" to MATCH_STARTS_WITH, "正则表达式" to MATCH_REGEX, "Regex" to MATCH_REGEX), acceptsMagicVariable = false, isFolded = true, nameStringRes = R.string.param_vflow_interaction_find_element_class_match_mode_name),

        // === 区域限制 ===
        InputDefinition("search_region", "Search Region", ParameterType.ANY, "", acceptsMagicVariable = true, acceptedMagicVariableTypes = setOf(VTypeRegistry.COORDINATE_REGION.id), supportsRichText = true, pickerType = PickerType.SCREEN_REGION, hint = "Search Region", nameStringRes = R.string.param_vflow_interaction_find_element_search_region_name),

        // === 输出过滤 ===
        InputDefinition("only_leaf_nodes", "Keep only leaf nodes", ParameterType.BOOLEAN, false, acceptsMagicVariable = false, hint = "Return only widgets with no matching children"),

        // === 交互状态过滤 ===
        InputDefinition("clickable", "Clickable", ParameterType.STRING, "", acceptsMagicVariable = true, hint = "Clickable", isFolded = true, nameStringRes = R.string.param_vflow_interaction_find_element_clickable_name),
        InputDefinition("enabled", "Enabled", ParameterType.STRING, "", acceptsMagicVariable = true, hint = "Clickable", isFolded = true, nameStringRes = R.string.param_vflow_interaction_find_element_enabled_name),
        InputDefinition("checkable", "Checkable", ParameterType.STRING, "", acceptsMagicVariable = true, hint = "Clickable", isFolded = true, nameStringRes = R.string.param_vflow_interaction_find_element_checkable_name),
        InputDefinition("checked", "Checked", ParameterType.STRING, "", acceptsMagicVariable = true, hint = "Clickable", isFolded = true, nameStringRes = R.string.param_vflow_interaction_find_element_checked_name),
        InputDefinition("editable", "Editable", ParameterType.STRING, "", acceptsMagicVariable = true, hint = "Clickable", isFolded = true, nameStringRes = R.string.param_vflow_interaction_find_element_editable_name),
        InputDefinition("focusable", "Focusable", ParameterType.STRING, "", acceptsMagicVariable = true, hint = "Clickable", isFolded = true, nameStringRes = R.string.param_vflow_interaction_find_element_focusable_name),
        InputDefinition("scrollable", "Scrollable", ParameterType.STRING, "", acceptsMagicVariable = true, hint = "Clickable", isFolded = true, nameStringRes = R.string.param_vflow_interaction_find_element_scrollable_name),

        // === 其他选项 ===
        InputDefinition("depth_limit", "Depth Limit", ParameterType.NUMBER, 50, acceptsMagicVariable = true, hint = "Default 50, range 1-200", isFolded = true, nameStringRes = R.string.param_vflow_interaction_find_element_depth_limit_name),
        InputDefinition("result_selection", "结果选择", ParameterType.ENUM, RESULT_FIRST, options = resultSelectionOptions, optionsStringRes = listOf(R.string.option_vflow_interaction_find_element_selection_first, R.string.option_vflow_interaction_find_element_selection_last, R.string.option_vflow_interaction_find_element_selection_center, R.string.option_vflow_interaction_find_element_selection_top), legacyValueMap = mapOf("第一个" to RESULT_FIRST, "First" to RESULT_FIRST, "最后一个" to RESULT_LAST, "Last" to RESULT_LAST, "最接近中心" to RESULT_CENTER, "Closest to Center" to RESULT_CENTER, "最接近顶部" to RESULT_TOP, "Closest to Top" to RESULT_TOP), acceptsMagicVariable = false, isFolded = true, nameStringRes = R.string.param_vflow_interaction_find_element_result_selection_name),
    )

    override fun getDynamicInputs(step: ActionStep?, allSteps: List<ActionStep>?): List<InputDefinition> {
        return getInputs()
    }

    override fun getOutputs(step: ActionStep?): List<OutputDefinition> = listOf(
        OutputDefinition("success", "Success", VTypeRegistry.BOOLEAN.id),
        OutputDefinition("found", "Found", VTypeRegistry.BOOLEAN.id),
        OutputDefinition("count", "Count", VTypeRegistry.NUMBER.id),
        OutputDefinition("element", "Selected Element", VTypeRegistry.SCREEN_ELEMENT.id),
        OutputDefinition("all_elements", "All Elements", VTypeRegistry.LIST.id, listElementType = VTypeRegistry.SCREEN_ELEMENT.id),
        OutputDefinition("all_text", "All Text", VTypeRegistry.LIST.id, listElementType = VTypeRegistry.STRING.id)
    )

    override fun getSummary(context: Context, step: ActionStep): CharSequence {
        val text = step.parameters["text"]?.toString() ?: ""
        val viewId = step.parameters["view_id"]?.toString() ?: ""
        val className = step.parameters["class_name"]?.toString() ?: ""

        // 构建条件列表，使用 PillUtil.createPillFromParam 创建 pill
        val parts = mutableListOf<Any>()
        parts.add(context.getString(R.string.summary_vflow_interaction_find_element_prefix))

        // 如果有查找条件，添加到摘要中
        val hasCondition = text.isNotEmpty() || viewId.isNotEmpty() || className.isNotEmpty()

        if (hasCondition) {
            parts.add(": ")

            val conditions = mutableListOf<Any>()
            var first = true

            if (text.isNotEmpty()) {
                val textPill = PillUtil.createPillFromParam(
                    step.parameters["text"],
                    getInputs().find { it.id == "text" }
                )
                conditions.add(context.getString(R.string.summary_vflow_interaction_find_element_text_equals))
                conditions.add(textPill)
                first = false
            }

            if (viewId.isNotEmpty()) {
                if (!first) conditions.add(", ")
                val idPill = PillUtil.createPillFromParam(
                    step.parameters["view_id"],
                    getInputs().find { it.id == "view_id" }
                )
                conditions.add(context.getString(R.string.summary_vflow_interaction_find_element_id_equals))
                conditions.add(idPill)
                first = false
            }

            if (className.isNotEmpty()) {
                if (!first) conditions.add(", ")
                val classPill = PillUtil.createPillFromParam(
                    step.parameters["class_name"],
                    getInputs().find { it.id == "class_name" }
                )
                conditions.add(context.getString(R.string.summary_vflow_interaction_find_element_class_equals))
                conditions.add(classPill)
            }

            parts.addAll(conditions)
        }

        return PillUtil.buildSpannable(context, *parts.toTypedArray())
    }

    override suspend fun execute(
        context: ExecutionContext,
        onProgress: suspend (ProgressUpdate) -> Unit
    ): ExecutionResult {
        // 获取服务
        val service = context.services.get(VFlowAccessibilityService::class)
            ?: return failure("Service Unavailable", "Accessibility service not started")

        // === 解析参数 ===
        val inputsById = getInputs().associateBy { it.id }
        val text = context.getVariableAsString("text", "")
        val rawTextMatchMode = context.getVariableAsString("text_match_mode", MATCH_CONTAINS)
        val textMatchMode = inputsById["text_match_mode"]?.normalizeEnumValue(rawTextMatchMode) ?: rawTextMatchMode

        val viewId = context.getVariableAsString("view_id", "")
        val rawIdMatchMode = context.getVariableAsString("id_match_mode", MATCH_CONTAINS)
        val idMatchMode = inputsById["id_match_mode"]?.normalizeEnumValue(rawIdMatchMode) ?: rawIdMatchMode

        val className = context.getVariableAsString("class_name", "")
        val rawClassMatchMode = context.getVariableAsString("class_match_mode", MATCH_EXACT)
        val classMatchMode = inputsById["class_match_mode"]?.normalizeEnumValue(rawClassMatchMode) ?: rawClassMatchMode

        // 现在 variables 是 Map<String, VObject>，使用 getVariable 获取并检查类型
        val searchRegion = parseSearchRegion(context.getVariable("search_region"))

        val clickable = parseBooleanFilter(context.getVariableAsString("clickable", ""))
        val enabled = parseBooleanFilter(context.getVariableAsString("enabled", ""))
        val checkable = parseBooleanFilter(context.getVariableAsString("checkable", ""))
        val checked = parseBooleanFilter(context.getVariableAsString("checked", ""))
        val editable = parseBooleanFilter(context.getVariableAsString("editable", ""))
        val focusable = parseBooleanFilter(context.getVariableAsString("focusable", ""))
        val scrollable = parseBooleanFilter(context.getVariableAsString("scrollable", ""))

        // 使用 getVariableAsInt 获取数字类型
        val depthLimit = context.getVariableAsInt("depth_limit") ?: 50
        val rawResultSelection = context.getVariableAsString("result_selection", RESULT_FIRST)
        val resultSelection = inputsById["result_selection"]?.normalizeEnumValue(rawResultSelection) ?: rawResultSelection
        val onlyLeafNodes = context.getVariableAsBoolean("only_leaf_nodes") ?: false

        // === 检查是否至少有一个查找条件 ===
        // 注意：search_region 的默认值是空字符串，不是 null，所以需要特别处理
        val hasTextCondition = !text.isNullOrEmpty()
        val hasIdCondition = !viewId.isNullOrEmpty()
        val hasClassCondition = !className.isNullOrEmpty()
        val hasRegionCondition = searchRegion != null
        val hasBooleanCondition = clickable != null || enabled != null ||
                checkable != null || checked != null || editable != null ||
                focusable != null || scrollable != null

        // 检查是否有任何非空、非默认值的参数
        // 排除有默认值的参数（depth_limit, only_leaf_nodes, text_match_mode, id_match_mode, class_match_mode, result_selection）
        val hasValidParameter = context.variables.entries.any { (key, value) ->
            value !is com.chaomixian.vflow.core.types.basic.VNull &&
            key !in setOf("depth_limit", "only_leaf_nodes", "text_match_mode", "id_match_mode", "class_match_mode", "result_selection")
        }

        if (!hasTextCondition && !hasIdCondition && !hasClassCondition &&
            !hasRegionCondition && !hasBooleanCondition && !hasValidParameter) {
            return failure("Parameter error", "Please set at least one search condition")
        }

        // === 验证正则表达式 ===
        if (textMatchMode == MATCH_REGEX && !text.isNullOrEmpty()) {
            try {
                Pattern.compile(text, Pattern.CASE_INSENSITIVE)
            } catch (e: Exception) {
                return failure(
                    "Regex Error",
                    "Invalid text regular expression: ${e.localizedMessage}",
                )
            }
        }

        if (idMatchMode == MATCH_REGEX && !viewId.isNullOrEmpty()) {
            try {
                Pattern.compile(viewId, Pattern.CASE_INSENSITIVE)
            } catch (e: Exception) {
                return failure(
                    "Regex Error",
                    "Invalid ID regular expression: ${e.localizedMessage}",
                )
            }
        }

        if (classMatchMode == MATCH_REGEX && !className.isNullOrEmpty()) {
            try {
                Pattern.compile(className, Pattern.CASE_INSENSITIVE)
            } catch (e: Exception) {
                return failure(
                    "Regex Error",
                    "Invalid class name regular expression: ${e.localizedMessage}",
                )
            }
        }

        onProgress(ProgressUpdate("Searching for elements..."))

        // === 查找控件 ===
        val rootNode = service.rootInActiveWindow
            ?: return failure("Could not access the screen", "Could not get the current screen")

        try {
            val allElements = mutableListOf<VScreenElement>()

            // 遍历无障碍树
            fun traverseNode(node: AccessibilityNodeInfo, depth: Int) {
                if (depth > depthLimit) return

                // 检查当前节点是否匹配所有条件
                if (matchesAllConditions(
                        node,
                        text, textMatchMode,
                        viewId, idMatchMode,
                        className, classMatchMode,
                        searchRegion,
                        clickable, enabled, checkable, checked,
                        editable, focusable, scrollable
                    )) {
                    allElements.add(VScreenElement.fromAccessibilityNode(node, depth))
                }

                // 递归遍历子节点
                for (i in 0 until node.childCount) {
                    val child = node.getChild(i) ?: continue
                    traverseNode(child, depth + 1)
                    child.recycle()
                }
            }

            traverseNode(rootNode, 0)

            // === 过滤叶子节点 ===
            val finalElements = if (onlyLeafNodes) {
                // 过滤掉有任何子节点也在匹配列表中的节点
                allElements.filterNot { parent ->
                    allElements.any { child ->
                        // 判断 child 是否是 parent 的子孙节点
                        child.depth > parent.depth &&
                        parent.bounds.contains(child.bounds)
                    }
                }
            } else {
                allElements
            }

            // === 检查结果 ===
            if (finalElements.isEmpty()) {
                return failure(
                    "Element Not Found",
                    "No matching elements",
                )
            }

            // === 选择结果 ===
            val selectedElement = when (resultSelection) {
                RESULT_LAST -> finalElements.last()
                RESULT_CENTER -> {
                    val screenBounds = Rect()
                    rootNode.getBoundsInScreen(screenBounds)
                    val centerX = searchRegion?.centerX ?: screenBounds.centerX()
                    val centerY = searchRegion?.centerY ?: screenBounds.centerY()

                    finalElements.minByOrNull { element ->
                        val dx = element.centerX - centerX
                        val dy = element.centerY - centerY
                        dx * dx + dy * dy
                    } ?: finalElements.first()
                }
                RESULT_TOP -> finalElements.minByOrNull { it.bounds.top } ?: finalElements.first()
                else -> finalElements.first()
            }

            onProgress(ProgressUpdate("Found ${finalElements.size} widgets"))

            // 提取所有文本作为列表
            val allText = finalElements.mapNotNull { element ->
                element.text ?: element.contentDescription
            }

            return ExecutionResult.Success(mapOf(
                "success" to VBoolean(true),
                "found" to VBoolean(true),
                "count" to VNumber(finalElements.size.toDouble()),
                "element" to selectedElement,
                "all_elements" to finalElements,
                "all_text" to allText.map { VString(it) }
            ))

        } catch (e: Exception) {
            return failure("Search Failed", e.localizedMessage ?: "Unknown error occurred")
        } finally {
            rootNode.recycle()
        }
    }

    private fun failure(title: String, message: String): ExecutionResult.Failure {
        return ExecutionResult.Failure(
            title,
            message,
            partialOutputs = emptyFailureOutputs()
        )
    }

    private fun emptyFailureOutputs(): Map<String, Any?> {
        return mapOf(
            "success" to VBoolean(false),
            "found" to VBoolean(false),
            "count" to VNumber(0.0),
            "element" to VNull,
            "all_elements" to emptyList<VScreenElement>(),
            "all_text" to emptyList<VString>(),
        )
    }

    /**
     * 检查节点是否匹配所有条件
     */
    private fun matchesAllConditions(
        node: AccessibilityNodeInfo,
        text: String?, textMatchMode: String,
        viewId: String?, idMatchMode: String,
        className: String?, classMatchMode: String,
        searchRegion: com.chaomixian.vflow.core.types.complex.VCoordinateRegion?,
        clickable: Boolean?, enabled: Boolean?,
        checkable: Boolean?, checked: Boolean?,
        editable: Boolean?, focusable: Boolean?,
        scrollable: Boolean?
    ): Boolean {
        // === 文本匹配 ===
        if (!text.isNullOrEmpty()) {
            val nodeText = node.text?.toString() ?: node.contentDescription?.toString()
            if (nodeText == null || !matchesString(nodeText, text, textMatchMode)) {
                return false
            }
        }

        // === ID 匹配 ===
        if (!viewId.isNullOrEmpty()) {
            val nodeId = node.viewIdResourceName
            if (nodeId == null || !matchesString(nodeId, viewId, idMatchMode)) {
                return false
            }
        }

        // === 类名匹配 ===
        if (!className.isNullOrEmpty()) {
            val nodeClassName = node.className?.toString()
            if (nodeClassName == null || !matchesString(nodeClassName, className, classMatchMode)) {
                return false
            }
        }

        // === 区域匹配 ===
        if (searchRegion != null) {
            val bounds = Rect()
            node.getBoundsInScreen(bounds)

            // 检查控件是否完全在搜索区域内
            if (bounds.left < searchRegion.left || bounds.right > searchRegion.right ||
                bounds.top < searchRegion.top || bounds.bottom > searchRegion.bottom) {
                return false
            }
        }

        // === 交互状态匹配 ===
        if (clickable != null && node.isClickable != clickable) return false
        if (enabled != null && node.isEnabled != enabled) return false
        if (checkable != null && node.isCheckable != checkable) return false
        // 只有当控件可勾选时，才检查其checked状态
        if (checked != null && node.isCheckable && node.isChecked != checked) return false
        if (editable != null && node.isEditable != editable) return false
        if (focusable != null && node.isFocusable != focusable) return false
        if (scrollable != null && node.isScrollable != scrollable) return false

        return true
    }

    /**
     * 字符串匹配
     */
    private fun matchesString(text: String, pattern: String, mode: String): Boolean {
        return when (mode) {
            MATCH_EXACT -> text == pattern
            MATCH_CONTAINS -> text.contains(pattern, ignoreCase = true)
            MATCH_STARTS_WITH -> text.startsWith(pattern, ignoreCase = true)
            MATCH_REGEX -> {
                try {
                    Pattern.compile(pattern, Pattern.CASE_INSENSITIVE).matcher(text).find()
                } catch (e: Exception) {
                    false
                }
            }
            else -> text.contains(pattern, ignoreCase = true)
        }
    }

    /**
     * 解析布尔过滤器
     * "" -> null (不限制)
     * "true"/"1" -> true
     * "false"/"0" -> false
     */
    private fun parseBooleanFilter(value: String?): Boolean? {
        if (value.isNullOrEmpty()) return null
        return when (value.lowercase()) {
            "true", "1", "是" -> true
            "false", "0", "否" -> false
            else -> null
        }
    }

    /**
     * 解析搜索区域
     * 支持 VCoordinateRegion 对象或 "left,top,right,bottom" 格式的字符串
     */
    private fun parseSearchRegion(value: com.chaomixian.vflow.core.types.VObject): VCoordinateRegion? {
        return when (value) {
            is VCoordinateRegion -> value
            is VString -> {
                // 尝试解析 "left,top,right,bottom" 格式
                val parts = value.raw.split(",")
                if (parts.size == 4) {
                    try {
                        val left = parts[0].trim().toInt()
                        val top = parts[1].trim().toInt()
                        val right = parts[2].trim().toInt()
                        val bottom = parts[3].trim().toInt()
                        VCoordinateRegion(left, top, right, bottom)
                    } catch (e: Exception) {
                        null
                    }
                } else {
                    null
                }
            }
            else -> null
        }
    }
}
