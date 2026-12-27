package com.chaomixian.vflow.core.workflow.module.data

import android.content.Context
import com.chaomixian.vflow.R
import com.chaomixian.vflow.core.execution.ExecutionContext
import com.chaomixian.vflow.core.execution.VariableResolver
import com.chaomixian.vflow.core.module.ExecutionResult
import com.chaomixian.vflow.core.module.OutputDefinition
import com.chaomixian.vflow.core.types.VTypeRegistry
import com.chaomixian.vflow.core.types.basic.VString
import com.chaomixian.vflow.core.workflow.model.ActionStep
import java.nio.charset.Charset
import java.security.MessageDigest
import java.util.Base64

internal object CryptoModuleSupport {
    const val OP_ENCODE = "encode"
    const val OP_DECODE = "decode"
    const val OP_ENCRYPT = "encrypt"
    const val OP_DECRYPT = "decrypt"

    const val MODE_ECB = "ECB"
    const val MODE_CBC = "CBC"

    const val PADDING_PKCS5 = "PKCS5Padding"
    const val PADDING_NO = "NoPadding"

    const val ENCODING_BASE64 = "base64"
    const val ENCODING_HEX = "hex"
    const val ENCODING_UTF8 = "utf8"
    const val ENCODING_LATIN1 = "latin1"

    val operationLegacyMap = mapOf(
        "编码" to OP_ENCODE,
        "解码" to OP_DECODE,
        "加密" to OP_ENCRYPT,
        "解密" to OP_DECRYPT
    )

    val cipherModeLegacyMap = mapOf(
        "ecb" to MODE_ECB,
        "cbc" to MODE_CBC
    )

    val paddingLegacyMap = mapOf(
        "pkcs5" to PADDING_PKCS5,
        "no_padding" to PADDING_NO,
        "nopadding" to PADDING_NO
    )

    val binaryEncodingLegacyMap = mapOf(
        "Base64" to ENCODING_BASE64,
        "HEX" to ENCODING_HEX,
        "Hex" to ENCODING_HEX
    )

    val textEncodingLegacyMap = mapOf(
        "UTF-8" to ENCODING_UTF8,
        "utf-8" to ENCODING_UTF8,
        "Latin1" to ENCODING_LATIN1,
        "latin-1" to ENCODING_LATIN1,
        "ISO-8859-1" to ENCODING_LATIN1,
        "Base64" to ENCODING_BASE64,
        "HEX" to ENCODING_HEX,
        "Hex" to ENCODING_HEX
    )

    private val utf8: Charset = Charsets.UTF_8
    private val latin1: Charset = Charsets.ISO_8859_1
    private val uriUnreserved = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-._~"

    fun resultOutput(name: String = "Result Text", nameStringRes: Int = R.string.output_vflow_data_crypto_result_text_name): List<OutputDefinition> = listOf(
        OutputDefinition(
            id = "result_text",
            name = name,
            typeName = VTypeRegistry.STRING.id,
            nameStringRes = nameStringRes
        )
    )

    fun resolveText(context: ExecutionContext, key: String, defaultValue: String = ""): String {
        return VariableResolver.resolve(context.getVariableAsString(key, defaultValue), context)
    }

    fun digest(
        context: Context,
        algorithm: String,
        sourceBytes: ByteArray,
        outputEncoding: String
    ): ExecutionResult {
        return try {
            val digest = MessageDigest.getInstance(algorithm).digest(sourceBytes)
            ExecutionResult.Success(mapOf("result_text" to VString(encodeBinary(digest, outputEncoding))))
        } catch (e: Exception) {
            ExecutionResult.Failure(
                context.getString(R.string.error_vflow_data_crypto_execution_error),
                e.localizedMessage ?: context.getString(R.string.error_vflow_data_hash_failed)
            )
        }
    }

    fun urlEncode(context: Context, sourceText: String, charsetName: String): ExecutionResult {
        return try {
            val charset = Charset.forName(charsetName)
            val result = encodeUrlComponent(sourceText.toByteArray(charset))
            ExecutionResult.Success(mapOf("result_text" to VString(result)))
        } catch (e: Exception) {
            ExecutionResult.Failure(
                context.getString(R.string.error_vflow_data_crypto_execution_error),
                e.localizedMessage ?: context.getString(R.string.error_vflow_data_url_encode_failed)
            )
        }
    }

    fun urlDecode(context: Context, sourceText: String, charsetName: String): ExecutionResult {
        return try {
            val charset = Charset.forName(charsetName)
            val result = String(decodeUrlComponent(sourceText), charset)
            ExecutionResult.Success(mapOf("result_text" to VString(result)))
        } catch (e: Exception) {
            ExecutionResult.Failure(
                context.getString(R.string.error_vflow_data_crypto_execution_error),
                e.localizedMessage ?: context.getString(R.string.error_vflow_data_url_decode_failed)
            )
        }
    }

    fun encodeBinary(bytes: ByteArray, encoding: String): String {
        return when (encoding.lowercase()) {
            ENCODING_HEX -> bytes.joinToString("") { "%02x".format(it) }
            else -> Base64.getEncoder().encodeToString(bytes)
        }
    }

    fun decodeBinary(text: String, encoding: String): ByteArray {
        return when (encoding.lowercase()) {
            ENCODING_HEX -> decodeHex(text)
            else -> Base64.getDecoder().decode(text)
        }
    }

    fun decodeByEncoding(text: String, encoding: String): ByteArray {
        return when ((textEncodingLegacyMap[encoding] ?: encoding).lowercase()) {
            ENCODING_UTF8 -> text.toByteArray(utf8)
            ENCODING_LATIN1 -> text.toByteArray(latin1)
            ENCODING_HEX -> decodeHex(text)
            ENCODING_BASE64 -> Base64.getDecoder().decode(text)
            else -> text.toByteArray(utf8)
        }
    }

    fun encodeByEncoding(bytes: ByteArray, encoding: String): String {
        return when ((textEncodingLegacyMap[encoding] ?: encoding).lowercase()) {
            ENCODING_UTF8 -> String(bytes, utf8)
            ENCODING_LATIN1 -> String(bytes, latin1)
            ENCODING_HEX -> bytes.joinToString("") { "%02x".format(it) }
            ENCODING_BASE64 -> Base64.getEncoder().encodeToString(bytes)
            else -> String(bytes, utf8)
        }
    }

    fun getOperation(step: ActionStep?, defaultValue: String): String {
        val raw = step?.parameters?.get("operation")?.toString() ?: defaultValue
        return operationLegacyMap[raw] ?: raw
    }

    private fun decodeHex(text: String): ByteArray {
        val normalized = text.trim().removePrefix("0x").replace(" ", "")
        require(normalized.length % 2 == 0) { "HEX text length must be even" }
        return ByteArray(normalized.length / 2) { index ->
            normalized.substring(index * 2, index * 2 + 2).toInt(16).toByte()
        }
    }

    private fun encodeUrlComponent(bytes: ByteArray): String {
        val builder = StringBuilder(bytes.size * 3)
        bytes.forEach { byte ->
            val unsigned = byte.toInt() and 0xff
            val ch = unsigned.toChar()
            if (uriUnreserved.indexOf(ch) >= 0) {
                builder.append(ch)
            } else {
                builder.append('%')
                builder.append("%02X".format(unsigned))
            }
        }
        return builder.toString()
    }

    private fun decodeUrlComponent(text: String): ByteArray {
        val out = ArrayList<Byte>(text.length)
        var index = 0
        while (index < text.length) {
            val ch = text[index]
            if (ch == '%') {
                require(index + 2 < text.length) { "Invalid percent-encoding" }
                val value = text.substring(index + 1, index + 3).toInt(16)
                out += value.toByte()
                index += 3
            } else {
                out += ch.code.toByte()
                index += 1
            }
        }
        return out.toByteArray()
    }
}
