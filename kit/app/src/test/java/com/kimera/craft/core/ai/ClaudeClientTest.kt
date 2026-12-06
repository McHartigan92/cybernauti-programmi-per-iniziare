package com.kimera.craft.core.ai

import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ClaudeClientTest {
    private lateinit var server: MockWebServer

    @Before fun start() { server = MockWebServer().also { it.start() } }
    @After fun stop() = server.shutdown()

    private fun sse(vararg texts: String, stop: String = "end_turn") = buildString {
        fun ev(type: String, json: String) = append("event: $type\ndata: $json\n\n")
        ev("message_start", """{"type":"message_start","message":{"id":"msg_1","type":"message","role":"assistant","model":"claude-opus-5-5","content":[],"stop_reason":null,"stop_sequence":null,"usage":{"input_tokens":10,"output_tokens":1}}}""")
        ev("content_block_start", """{"type":"content_block_start","index":0,"content_block":{"type":"text","text":""}}""")
        texts.forEach { ev("content_block_delta", """{"type":"content_block_delta","index":0,"delta":{"type":"text_delta","text":${JSONObject.quote(it)}}}""") }
        ev("content_block_stop", """{"type":"content_block_stop","index":0}""")
        ev("message_delta", """{"type":"message_delta","delta":{"stop_reason":"$stop","stop_sequence":null},"usage":{"output_tokens":5}}""")
        ev("message_stop", """{"type":"message_stop"}""")
    }

    private fun client() = Claude.client("sk-test", server.url("/").toString().trimEnd('/'))

    @Test fun streamsTextAndSendsPdf() = runBlocking {
        server.enqueue(MockResponse().setHeader("content-type", "text/event-stream").setBody(sse("Ciao ", "dal ", "riassunto.")))
        val partial = mutableListOf<String>()
        val pdf = "%PDF-1.4 finto".toByteArray()
        val result = Claude.stream(client(), ClaudeRequest("Sei un assistente.", "Riassumi", pdf, "doc.pdf")) { partial += it }
        assertEquals("Ciao dal riassunto.", result)
        assertEquals(listOf("Ciao ", "Ciao dal ", "Ciao dal riassunto."), partial)

        val req = server.takeRequest()
        assertEquals("/v1/messages", req.path?.substringBefore('?'))
        assertEquals("sk-test", req.getHeader("x-api-key"))
        assertEquals(null, req.getHeader("Authorization"))
        assertTrue(req.getHeader("anthropic-beta").orEmpty().contains("server-side-fallback-2026-07-01"))
        val body = JSONObject(req.body.readUtf8())
        assertEquals("claude-opus-5-5", body.getString("model"))
        assertEquals("default", body.getString("fallbacks"))
        assertEquals(true, body.getBoolean("stream"))
        assertEquals("medium", body.getJSONObject("output_config").getString("effort"))
        val content = body.getJSONArray("messages").getJSONObject(0).getJSONArray("content")
        assertEquals("document", content.getJSONObject(0).getString("type"))
        assertEquals("application/pdf", content.getJSONObject(0).getJSONObject("source").getString("media_type"))
        assertEquals("Riassumi", content.getJSONObject(1).getString("text"))
    }

    @Test fun refusalBecomesFriendlyError() = runBlocking {
        server.enqueue(MockResponse().setHeader("content-type", "text/event-stream").setBody(sse(stop = "refusal")))
        val e = runCatching { Claude.stream(client(), ClaudeRequest("s", "p")) {} }.exceptionOrNull()
        assertTrue(e.toString(), e is ClaudeException && e.message!!.contains("rifiutato"))
    }

    @Test fun badKeyBecomesFriendlyError() = runBlocking {
        server.enqueue(
            MockResponse().setResponseCode(401).setHeader("content-type", "application/json")
                .setBody("""{"type":"error","error":{"type":"authentication_error","message":"invalid x-api-key"}}"""),
        )
        val e = runCatching { Claude.stream(client(), ClaudeRequest("s", "p")) {} }.exceptionOrNull()
        assertTrue(e.toString(), e is ClaudeException && e.message!!.contains("Chiave API non valida"))
    }

    @Test fun stripsCodeFences() {
        assertEquals("val x = 1", com.kimera.craft.ui.stripFences("```kotlin\nval x = 1\n```"))
        assertEquals("testo semplice", com.kimera.craft.ui.stripFences("  testo semplice \n"))
    }
}
