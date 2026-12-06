package com.kimera.craft.core.ai

import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class OpenAiCompatTest {
    private lateinit var server: MockWebServer

    @Before fun setUp() { server = MockWebServer().apply { start() } }
    @After fun tearDown() { server.shutdown() }

    private fun base() = server.url("/v1").toString().trimEnd('/')

    @Test fun streamsDeltasAndSendsKeyAndModel() = runBlocking {
        val sse = listOf("Ciao", " mondo", "!").joinToString("") { piece ->
            "data: " + JSONObject().put("choices", org.json.JSONArray().put(JSONObject().put("delta", JSONObject().put("content", piece)))) + "\n\n"
        } + "data: [DONE]\n\n"
        server.enqueue(MockResponse().setHeader("Content-Type", "text/event-stream").setBody(sse))
        val partial = mutableListOf<String>()
        val out = OpenAiCompat.stream(base(), "sk-test", "modello-x", "Test", "sistema", "domanda") { partial += it }
        assertEquals("Ciao mondo!", out)
        assertEquals(listOf("Ciao", "Ciao mondo", "Ciao mondo!"), partial)
        val req = server.takeRequest()
        assertEquals("/v1/chat/completions", req.path)
        assertEquals("Bearer sk-test", req.getHeader("Authorization"))
        val body = JSONObject(req.body.readUtf8())
        assertEquals("modello-x", body.getString("model"))
        assertTrue(body.getBoolean("stream"))
        assertEquals("system", body.getJSONArray("messages").getJSONObject(0).getString("role"))
        assertEquals("domanda", body.getJSONArray("messages").getJSONObject(1).getString("content"))
    }

    @Test fun localServerWithoutKeySendsNoAuthorization() = runBlocking {
        server.enqueue(MockResponse().setBody("data: [DONE]\n\n"))
        OpenAiCompat.stream(base(), null, "llama3.2", "PC", "s", "p") {}
        assertEquals(null, server.takeRequest().getHeader("Authorization"))
    }

    @Test fun wrongKeyGivesReadableError() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(401).setBody("""{"error":{"message":"bad key"}}"""))
        try {
            OpenAiCompat.stream(base(), "sbagliata", "m", "ChatGPT", "s", "p") {}
            fail("doveva fallire")
        } catch (e: AiException) {
            assertTrue(e.message!!.contains("Chiave non valida"))
        }
    }

    @Test fun listsModels() = runBlocking {
        server.enqueue(MockResponse().setBody("""{"data":[{"id":"b-model"},{"id":"a-model"}]}"""))
        assertEquals(listOf("a-model", "b-model"), OpenAiCompat.models(base(), "k"))
    }
}
