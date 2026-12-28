package com.learn2win.ai

import com.sun.net.httpserver.HttpServer
import kotlinx.serialization.json.*
import java.net.InetSocketAddress
import kotlin.test.*

/** Runs the real SDK against a local server that answers like the Messages API. */
class ClaudeModelTest {
    private var status = 200
    private var stops = ArrayDeque<String>()
    private lateinit var body: JsonObject
    private var headers = emptyMap<String, List<String>>()
    private var calls = 0
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        createContext("/") { x ->
            calls++
            body = Json.parseToJsonElement(x.requestBody.readBytes().decodeToString()).jsonObject; headers = x.requestHeaders
            val reply = if (status != 200) """{"type":"error","error":{"type":"x","message":"Your credit balance is too low"}}""" else listOf(
                "message_start" to """{"type":"message_start","message":{"id":"m","type":"message","role":"assistant","model":"claude-opus-5-6","content":[],"stop_reason":null,"stop_sequence":null,"usage":{"input_tokens":1,"output_tokens":1}}}""",
                "content_block_start" to """{"type":"content_block_start","index":0,"content_block":{"type":"text","text":""}}""",
                "content_block_delta" to """{"type":"content_block_delta","index":0,"delta":{"type":"text_delta","text":"{\"a\":"}}""",
                "content_block_delta" to """{"type":"content_block_delta","index":0,"delta":{"type":"text_delta","text":"1}"}}""",
                "content_block_stop" to """{"type":"content_block_stop","index":0}""",
                "message_delta" to """{"type":"message_delta","delta":{"stop_reason":"${stops.removeFirst()}","stop_sequence":null},"usage":{"output_tokens":5}}""",
                "message_stop" to """{"type":"message_stop"}""",
            ).joinToString("") { "event: ${it.first}\ndata: ${it.second}\n\n" }
            x.responseHeaders.add("content-type", if (status == 200) "text/event-stream" else "application/json")
            x.sendResponseHeaders(status, 0); x.responseBody.use { it.write(reply.toByteArray()) }
        }
        start()
    }
    private val model = ClaudeModel("key-1", "http://127.0.0.1:${server.address.port}")
    private val schema = buildJsonObject { put("type", "object"); put("additionalProperties", false) }
    private fun ask() = model.ask("sys", listOf(Material.Pdf("n.pdf", byteArrayOf(1, 2)), Material.Image("a", "image/png", byteArrayOf(3))), "go", schema, Effort.HIGH)
    @AfterTest fun stop() = server.stop(0)

    @Test fun sendsMaterialAndSchema() {
        stops += "end_turn"
        assertEquals("""{"a":1}""", ask())
        assertEquals("Bearer key-1", headers.entries.first { it.key.equals("Authorization", true) }.value.single())
        assertEquals("claude-opus-5-6", body["model"]!!.jsonPrimitive.content)
        assertEquals("default", body["fallbacks"]!!.jsonPrimitive.content)
        val config = body["output_config"]!!.jsonObject
        assertEquals("high", config["effort"]!!.jsonPrimitive.content)
        assertEquals(schema, config["format"]!!.jsonObject["schema"])
        val content = body["messages"]!!.jsonArray[0].jsonObject["content"]!!.jsonArray
        assertEquals(listOf("document", "image", "text"), content.map { it.jsonObject["type"]!!.jsonPrimitive.content })
        assertEquals("AQI=", content[0].jsonObject["source"]!!.jsonObject["data"]!!.jsonPrimitive.content)
    }

    @Test fun retriesASchemaFailureOnce() {
        stops += listOf("schema_enforcement_failed", "end_turn"); ask(); assertEquals(2, calls)
    }

    @Test fun explainsFailures() {
        stops += "refusal"; assertContains(assertFailsWith<AiException> { ask() }.message!!, "declined")
        stops += "max_tokens"; assertContains(assertFailsWith<AiException> { ask() }.message!!, "cut short")
        status = 401; assertContains(assertFailsWith<AiException> { ask() }.message!!, "key wasn't accepted")
        status = 400; assertContains(assertFailsWith<AiException> { ask() }.message!!, "credit balance is too low")
    }
}
