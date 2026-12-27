// 文件: main/java/com/chaomixian/vflow/core/workflow/module/network/FeishuMediaUploadModule.kt
package com.chaomixian.vflow.core.workflow.module.network

import android.content.Context
import com.chaomixian.vflow.R
import com.chaomixian.vflow.core.execution.ExecutionContext
import com.chaomixian.vflow.core.execution.VariableResolver
import com.chaomixian.vflow.core.module.*
import com.chaomixian.vflow.core.types.VObject
import com.chaomixian.vflow.core.types.VTypeRegistry
import com.chaomixian.vflow.core.types.basic.VString
import com.chaomixian.vflow.core.types.complex.VImage
import com.chaomixian.vflow.core.workflow.model.ActionStep
import com.chaomixian.vflow.integration.feishu.FeishuEditorActions
import com.chaomixian.vflow.integration.feishu.FeishuModuleConfig
import com.chaomixian.vflow.ui.workflow_editor.PillUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.RequestBody.Companion.toRequestBody
import com.google.gson.JsonParser
import java.io.IOException
import java.util.zip.Adler32

internal data class FeishuMediaUploadResponse(
    val code: Int,
    val msg: String,
    val fileToken: String
)

internal fun parseFeishuMediaUploadResponse(responseBody: String): FeishuMediaUploadResponse? {
    val root = runCatching { JsonParser.parseString(responseBody) }.getOrNull() ?: return null
    if (!root.isJsonObject) return null

    val obj = root.asJsonObject
    val code = obj.get("code")?.takeIf { it.isJsonPrimitive }?.asInt ?: -1
    val msg = obj.get("msg")?.takeIf { it.isJsonPrimitive }?.asString ?: "Unknown error"
    val data = obj.get("data")?.takeIf { it.isJsonObject }?.asJsonObject
    val fileToken = data?.get("file_token")?.takeIf { it.isJsonPrimitive }?.asString ?: ""

    return FeishuMediaUploadResponse(
        code = code,
        msg = msg,
        fileToken = fileToken
    )
}

/**
 * 飞书云文档素材上传模块。
 * 支持将文件、图片等素材上传到飞书指定的云文档中。
 */
class FeishuMediaUploadModule : BaseModule() {
    override val id = "vflow.network.feishu_upload"
    override val metadata = ActionMetadata(
        nameStringRes = R.string.module_vflow_network_feishu_upload_name,
        descriptionStringRes = R.string.module_vflow_network_feishu_upload_desc,
        name = "Feishu Upload Media",
        description = "Upload files to Feishu cloud documents",
        iconRes = R.drawable.rounded_cloud_24,
        category = "飞书",
        categoryId = "feishu"
    )

    private val parentTypeOptions = listOf(
        "doc_image" to "Old document image",
        "docx_image" to "New document image",
        "sheet_image" to "Spreadsheet image",
        "doc_file" to "Old document file",
        "docx_file" to "New document file",
        "sheet_file" to "Spreadsheet file",
        "bitable_image" to "Bitable image",
        "bitable_file" to "Bitable file"
    )

    override fun getEditorActions(step: ActionStep?, allSteps: List<ActionStep>?): List<EditorAction> {
        return listOf(FeishuEditorActions.openModuleConfigAction())
    }

    override fun getInputs(): List<InputDefinition> = listOf(
        InputDefinition(
            id = "access_token",
            name = "Access Tokens",
            nameStringRes = R.string.param_vflow_feishu_upload_access_token_name,
            staticType = ParameterType.STRING,
            acceptsMagicVariable = true,
            supportsRichText = true,
            defaultValue = "",
            isFolded = true,
            hint = "Leave empty to use the Feishu access token from settings",
            hintStringRes = R.string.hint_vflow_feishu_upload_access_token
        ),
        InputDefinition(
            id = "file",
            name = "文件",
            nameStringRes = R.string.param_vflow_feishu_upload_file_name,
            staticType = ParameterType.ANY,
            acceptsMagicVariable = true,
            acceptedMagicVariableTypes = setOf(VTypeRegistry.IMAGE.id),
            hint = "Select or reference the image file to upload",
            hintStringRes = R.string.hint_vflow_feishu_upload_file
        ),
        InputDefinition(
            id = "file_name",
            name = "File Name",
            nameStringRes = R.string.param_vflow_feishu_upload_file_name_name,
            staticType = ParameterType.STRING,
            acceptsMagicVariable = true,
            supportsRichText = true,
            defaultValue = "",
            hint = "Leave empty to use the original filename",
            hintStringRes = R.string.hint_vflow_feishu_upload_file_name
        ),
        InputDefinition(
            id = "parent_type",
            name = "Parent Type",
            nameStringRes = R.string.param_vflow_feishu_upload_parent_type_name,
            staticType = ParameterType.ENUM,
            defaultValue = "docx_image",
            options = parentTypeOptions.map { it.first },
            optionsStringRes = listOf(
                R.string.option_vflow_feishu_upload_parent_type_doc_image,
                R.string.option_vflow_feishu_upload_parent_type_docx_image,
                R.string.option_vflow_feishu_upload_parent_type_sheet_image,
                R.string.option_vflow_feishu_upload_parent_type_doc_file,
                R.string.option_vflow_feishu_upload_parent_type_docx_file,
                R.string.option_vflow_feishu_upload_parent_type_sheet_file,
                R.string.option_vflow_feishu_upload_parent_type_bitable_image,
                R.string.option_vflow_feishu_upload_parent_type_bitable_file
            ),
            legacyValueMap = mapOf(
                "旧版文档图片" to "doc_image",
                "新版文档图片" to "docx_image",
                "电子表格图片" to "sheet_image",
                "旧版文档文件" to "doc_file",
                "新版文档文件" to "docx_file",
                "电子表格文件" to "sheet_file",
                "多维表格图片" to "bitable_image",
                "多维表格文件" to "bitable_file"
            )
        ),
        InputDefinition(
            id = "parent_node",
            name = "Document Token",
            nameStringRes = R.string.param_vflow_feishu_upload_parent_node_name,
            staticType = ParameterType.STRING,
            acceptsMagicVariable = true,
            supportsRichText = true,
            hint = "The document token used as upload target",
            hintStringRes = R.string.hint_vflow_feishu_upload_parent_node
        ),
        InputDefinition(
            id = "extra",
            name = "Extra Parameters",
            nameStringRes = R.string.param_vflow_feishu_upload_extra_name,
            staticType = ParameterType.STRING,
            acceptsMagicVariable = true,
            supportsRichText = true,
            defaultValue = "",
            isFolded = true,
            hint = "JSON format, for example {\"drive_route_token\":\"xxx\"}",
            hintStringRes = R.string.hint_vflow_feishu_upload_extra
        ),
    ) + moduleProxyInputDefinitions() + listOf(
        InputDefinition(
            id = "timeout",
            name = "Timeout (sec)",
            nameStringRes = R.string.param_vflow_feishu_upload_timeout_name,
            staticType = ParameterType.NUMBER,
            defaultValue = 30.0,
            acceptsMagicVariable = true,
            acceptedMagicVariableTypes = setOf(VTypeRegistry.NUMBER.id),
            isFolded = true
        )
    )

    override fun getOutputs(step: ActionStep?): List<OutputDefinition> = listOf(
        OutputDefinition(
            id = "file_token",
            name = "File Token",
            typeName = VTypeRegistry.STRING.id,
            nameStringRes = R.string.output_vflow_feishu_upload_file_token_name
        ),
        OutputDefinition(
            id = "code",
            name = "Response Code",
            typeName = VTypeRegistry.NUMBER.id,
            nameStringRes = R.string.output_vflow_feishu_upload_code_name
        ),
        OutputDefinition(
            id = "msg",
            name = "Response Message",
            typeName = VTypeRegistry.STRING.id,
            nameStringRes = R.string.output_vflow_feishu_upload_msg_name
        )
    )

    override fun getSummary(context: Context, step: ActionStep): CharSequence {
        val fileNamePill = PillUtil.createPillFromParam(step.parameters["file_name"], getInputs().find { it.id == "file_name" })
        val parentTypePill = PillUtil.createPillFromParam(step.parameters["parent_type"], getInputs().find { it.id == "parent_type" })

        return PillUtil.buildSpannable(context,"Feishu upload",  parentTypePill, "and named", fileNamePill)
    }

    override suspend fun execute(context: ExecutionContext, onProgress: suspend (ProgressUpdate) -> Unit): ExecutionResult {
        return withContext(Dispatchers.IO) {
            try {
                val inputsById = getInputs().associateBy { it.id }
                val timeout = context.getVariableAsLong("timeout") ?: 30
                val proxyAddress = resolveModuleProxyAddress(
                    context.getVariableAsString("proxy_mode", ""),
                    context.getVariableAsString("proxy", ""),
                    context
                )
                val rawAccessToken = context.getVariableAsString("access_token", "")
                val accessToken = VariableResolver.resolve(rawAccessToken, context)
                    .trim()
                    .ifEmpty {
                        when (val tokenResolution = FeishuModuleConfig.resolveTenantAccessToken(appContext, timeout)) {
                            is FeishuModuleConfig.TokenResolution.Success -> tokenResolution.token
                            is FeishuModuleConfig.TokenResolution.Failure -> {
                                return@withContext ExecutionResult.Failure(
                                    tokenResolution.title,
                                    tokenResolution.message
                                )
                            }
                        }
                    }

                if (accessToken.isEmpty()) {
                    return@withContext ExecutionResult.Failure(
                        "Parameter error",
                        "Access token cannot be empty; enter it in the step, or set the Feishu App ID and App Secret in Settings -> Module configuration"
                    )
                }

                val fileVar = context.getVariable("file")
                val image = fileVar as? VImage
                if (image == null) {
                    return@withContext ExecutionResult.Failure(
                        "Parameter error",
                        "The file parameter must be an image"
                    )
                }

                val rawFileName = context.getVariableAsString("file_name", "")
                val fileName = if (rawFileName.isEmpty()) {
                    image.uriString.substringAfterLast("/")
                } else {
                    rawFileName
                }

                if (fileName.length > 250) {
                    return@withContext ExecutionResult.Failure(
                        "Parameter error",
                        "File name cannot exceed 250 characters"
                    )
                }

                val rawParentType = context.getVariableAsString("parent_type", "docx_image")
                val parentType = inputsById["parent_type"]?.normalizeEnumValue(rawParentType) ?: rawParentType

                val parentNode = context.getVariableAsString("parent_node", "")
                if (parentNode.isEmpty()) {
                    return@withContext ExecutionResult.Failure(
                        "Parameter error",
                        "Document token cannot be empty"
                    )
                }

                val extra = context.getVariableAsString("extra", "")

                onProgress(ProgressUpdate("Reading file..."))
                val uri = android.net.Uri.parse(image.uriString)
                val resolver = context.applicationContext.contentResolver
                val inputStream = resolver.openInputStream(uri)
                    ?: return@withContext ExecutionResult.Failure("File error", "Unable to open file")

                val fileBytes = inputStream.use { it.readBytes() }
                val fileSize = fileBytes.size

                if (fileSize > 20971520) {
                    return@withContext ExecutionResult.Failure(
                        "File error",
                        "File is larger than 20 MB (current: ${fileSize / 1024 / 1024}MB)"
                    )
                }

                val checksum = Adler32().apply { update(fileBytes) }.value.toString()

                onProgress(ProgressUpdate("Uploading (${fileSize / 1024}KB)..."))

                val multipartBuilder = MultipartBody.Builder().setType(MultipartBody.FORM)

                multipartBuilder.addFormDataPart("file_name", fileName)
                multipartBuilder.addFormDataPart("parent_type", parentType)
                multipartBuilder.addFormDataPart("parent_node", parentNode)
                multipartBuilder.addFormDataPart("size", fileSize.toString())
                multipartBuilder.addFormDataPart("checksum", checksum)

                if (extra.isNotEmpty()) {
                    multipartBuilder.addFormDataPart("extra", extra)
                }

                val mimeType = resolver.getType(uri) ?: "application/octet-stream"

                multipartBuilder.addFormDataPart(
                    "file",
                    fileName,
                    fileBytes.toRequestBody(mimeType.toMediaTypeOrNull())
                )

                val client = applyProxyIfConfigured(
                    OkHttpClient.Builder()
                        .callTimeout(timeout, java.util.concurrent.TimeUnit.SECONDS),
                    appContext,
                    proxyAddress
                ).build()

                val request = Request.Builder()
                    .url("https://open.feishu.cn/open-apis/drive/v1/medias/upload_all")
                    .addHeader("Authorization", "Bearer $accessToken")
                    .post(multipartBuilder.build())
                    .build()

                val response = client.newCall(request).execute()
                val responseBody = response.body?.string() ?: ""

                onProgress(ProgressUpdate("Upload finished, reading the response..."))

                val parsedResponse = parseFeishuMediaUploadResponse(responseBody)
                if (parsedResponse == null) {
                    return@withContext ExecutionResult.Failure(
                        "Response Parse Error",
                        "Could not read the server response: $responseBody"
                    )
                }

                val code = parsedResponse.code
                val msg = parsedResponse.msg

                if (code != 0) {
                    return@withContext ExecutionResult.Failure(
                        "Upload failed",
                        "Error code: $code, message: $msg"
                    )
                }

                val fileToken = parsedResponse.fileToken

                onProgress(ProgressUpdate("Uploaded!"))

                ExecutionResult.Success(mapOf(
                    "file_token" to VString(fileToken),
                    "code" to com.chaomixian.vflow.core.types.basic.VNumber(code.toDouble()),
                    "msg" to VString(msg)
                ))

            } catch (e: IOException) {
                ExecutionResult.Failure(
                    "Network Error",
                    e.message ?: "Network error while uploading"
                )
            } catch (e: Exception) {
                ExecutionResult.Failure(
                    "Execution failed",
                    e.localizedMessage ?: "Unknown error while uploading"
                )
            }
        }
    }
}
