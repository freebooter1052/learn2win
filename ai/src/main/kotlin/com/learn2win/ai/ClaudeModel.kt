package com.learn2win.ai

import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.core.JsonValue
import com.anthropic.errors.AnthropicException
import com.anthropic.errors.AnthropicIoException
import com.anthropic.errors.AnthropicServiceException
import com.anthropic.errors.ContentTooLargeException
import com.anthropic.errors.OverloadedException
import com.anthropic.errors.PaymentRequiredException
import com.anthropic.errors.PermissionDeniedException
import com.anthropic.errors.RateLimitException
import com.anthropic.errors.UnauthorizedException
import com.anthropic.helpers.BetaMessageAccumulator
import com.anthropic.models.beta.AnthropicBeta
import com.anthropic.models.beta.messages.BetaBase64ImageSource
import com.anthropic.models.beta.messages.BetaBase64PdfSource
import com.anthropic.models.beta.messages.BetaContentBlockParam
import com.anthropic.models.beta.messages.BetaImageBlockParam
import com.anthropic.models.beta.messages.BetaJsonOutputFormat
import com.anthropic.models.beta.messages.BetaMessage
import com.anthropic.models.beta.messages.BetaOutputConfig
import com.anthropic.models.beta.messages.BetaRequestDocumentBlock
import com.anthropic.models.beta.messages.BetaStopReason
import com.anthropic.models.beta.messages.BetaTextBlockParam
import com.anthropic.models.beta.messages.MessageCreateParams
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import java.util.Base64

const val CLAUDE_MODEL = "claude-opus-5-6"

/** Claude, reached with the student's own key. [baseUrl] can point at a server that holds the developer's key instead. */
class ClaudeModel(apiKey: String, baseUrl: String? = null) : Model {
    private val client = AnthropicOkHttpClient.builder().apiKey(apiKey).apply { if (baseUrl != null) baseUrl(baseUrl) }.build()

    override fun ask(system: String, material: List<Material>, prompt: String, schema: JsonObject, effort: Effort): String {
        val content = material.map(::block) + text(prompt)
        val params = MessageCreateParams.builder()
            .model(CLAUDE_MODEL)
            .maxTokens(32_000L)
            .system(system)
            .addUserMessageOfContentBlockParams(content)
            .outputConfig(
                BetaOutputConfig.builder()
                    .effort(when (effort) { Effort.LOW -> BetaOutputConfig.Effort.LOW; Effort.MEDIUM -> BetaOutputConfig.Effort.MEDIUM; Effort.HIGH -> BetaOutputConfig.Effort.HIGH })
                    .format(BetaJsonOutputFormat.builder().schema(
                        BetaJsonOutputFormat.Schema.builder().putAllAdditionalProperties(schema.mapValues { JsonValue.from(plain(it.value)) }).build()
                    ).build())
                    .build()
            )
            // Some courses, such as security, can trip a safety check by mistake. This lets another model answer.
            .addBeta(AnthropicBeta.SERVER_SIDE_FALLBACK_2026_07_01)
            .fallbacksDefault()
            .build()

        // The API can rarely fail to fit the schema, and says that asking again can work.
        repeat(2) {
            val message = send(params)
            when (message.stopReason().orElse(null)) {
                BetaStopReason.END_TURN -> return message.content().mapNotNull { it.text().orElse(null)?.text() }.lastOrNull()
                    ?: throw AiException("The AI sent an empty answer. Try again.")
                BetaStopReason.SCHEMA_ENFORCEMENT_FAILED -> Unit
                BetaStopReason.REFUSAL -> throw AiException("The AI declined this material. Try a different file or topic.")
                BetaStopReason.MODEL_CONTEXT_WINDOW_EXCEEDED -> throw AiException("This file is too long. Try one chapter at a time.")
                else -> throw AiException("The AI's answer was cut short. Try again with a smaller file.")
            }
        }
        throw AiException("The AI's answer couldn't be read. Try again.")
    }

    private fun send(params: MessageCreateParams): BetaMessage = try {
        val accumulator = BetaMessageAccumulator.create()
        client.beta().messages().createStreaming(params).use { response -> response.stream().forEach { accumulator.accumulate(it) } }
        accumulator.message()
    } catch (e: UnauthorizedException) {
        throw AiException("Your API key wasn't accepted. Check it in Settings.", e)
    } catch (e: PaymentRequiredException) {
        throw AiException("Your API account has run out of credit.", e)
    } catch (e: PermissionDeniedException) {
        throw AiException("Your API key isn't allowed to use this model.", e)
    } catch (e: ContentTooLargeException) {
        throw AiException("This file is too large. Try a smaller one.", e)
    } catch (e: RateLimitException) {
        throw AiException("Your API account has reached its limit for now. Try again later.", e)
    } catch (e: OverloadedException) {
        throw AiException("The AI service is busy. Try again in a minute.", e)
    } catch (e: AnthropicServiceException) {
        throw AiException("The AI service returned an error (${e.statusCode()}). ${reason(e)}".trim(), e)
    } catch (e: AnthropicIoException) {
        throw AiException("Couldn't reach the AI service. Check your connection.", e)
    } catch (e: AnthropicException) {
        throw AiException("Something went wrong talking to the AI. Try again.", e)
    }

    /** The API's own explanation, which matters for things like low credit. */
    private fun reason(e: AnthropicServiceException) = Regex("\"message\"\\s*:\\s*\"([^\"]{1,200})\"").find(e.body().toString())?.groupValues?.get(1)
        ?: Regex("message=([^,}]{1,200})").find(e.body().toString())?.groupValues?.get(1).orEmpty()

    private fun text(s: String) = BetaContentBlockParam.ofText(BetaTextBlockParam.builder().text(s).build())

    private fun block(m: Material): BetaContentBlockParam = when (m) {
        is Material.Text -> text("<material>\n${m.text}\n</material>")
        is Material.Pdf -> BetaContentBlockParam.ofDocument(
            BetaRequestDocumentBlock.builder().source(BetaBase64PdfSource.builder().data(encode(m.bytes)).build()).title(m.name).build())
        is Material.Image -> BetaContentBlockParam.ofImage(
            BetaImageBlockParam.builder().source(
                BetaBase64ImageSource.builder().mediaType(BetaBase64ImageSource.MediaType.of(m.mediaType)).data(encode(m.bytes)).build()).build())
    }

    private fun encode(bytes: ByteArray) = Base64.getEncoder().encodeToString(bytes)

    private fun plain(e: JsonElement): Any? = when (e) {
        is JsonNull -> null
        is JsonObject -> e.mapValues { plain(it.value) }
        is JsonArray -> e.map(::plain)
        is JsonPrimitive -> if (e.isString) e.content else e.booleanOrNull ?: e.longOrNull ?: e.doubleOrNull
    }
}
