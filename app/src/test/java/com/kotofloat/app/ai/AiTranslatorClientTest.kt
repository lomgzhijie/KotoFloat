package com.kotofloat.app.ai

import com.kotofloat.app.data.AppSettings
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class AiTranslatorClientTest {
    private val settings = AppSettings(apiKey = "Bearer dummy")
    private val reply = """{"choices":[{"message":{"content":"OK"}}]}"""
    private val requests = mutableListOf<Request>()

    private fun client(body: String, status: Int = 200) = AiTranslatorClient(
        OkHttpClient.Builder().addInterceptor { chain ->
            requests.add(chain.request())
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                .code(status).message("test").body(body.toResponseBody()).build()
        }.build()
    )

    private fun payload(): JSONObject {
        val buffer = Buffer()
        requests.single().body!!.writeTo(buffer)
        return JSONObject(buffer.readUtf8())
    }

    @Test fun freeFlashUsesDirectAnswerAndOneBearerPrefix() = runBlocking {
        assertTrue(client(reply).testConnection(settings).isSuccess)
        assertEquals("Bearer dummy", requests.single().header("Authorization"))
        assertEquals("/api/paas/v4/chat/completions", requests.single().url.encodedPath)
        val json = payload()
        assertEquals("glm-4.7-flash", json.getString("model"))
        assertEquals("disabled", json.getJSONObject("thinking").getString("type"))
        assertFalse(json.has("temperature"))
        assertTrue(json.getInt("max_tokens") > 16)
    }

    @Test fun customGatewayDoesNotReceiveZhipuParameters() = runBlocking {
        val config = settings.copy(baseUrl = "https://example.test/v1/models/")
        assertTrue(client(reply).testConnection(config).isSuccess)
        assertEquals("/v1/chat/completions", requests.single().url.encodedPath)
        assertFalse(payload().has("thinking"))
    }

    @Test fun missingKeyOrInvalidAddressDoesNotSendRequest() = runBlocking {
        val api = client(reply)
        assertTrue(api.testConnection(AppSettings()).exceptionOrNull()!!.message!!.contains("API Key"))
        assertTrue(api.testConnection(settings.copy(baseUrl = "bad")).isFailure)
        assertTrue(api.fetchAvailableModels("bad", "dummy").isFailure)
        assertTrue(requests.isEmpty())
    }

    @Test fun noFalseSuccessForReasoningOnlyOrNull() = runBlocking {
        val body = """{"choices":[{"finish_reason":"length","message":{"reasoning_content":"OK","content":null}}]}"""
        assertTrue(client(body).testConnection(settings).exceptionOrNull()!!.message!!.contains("上限"))
        assertTrue(client("""{"choices":[]}""").testConnection(settings).isFailure)
        assertTrue(client("not json").testConnection(settings).isFailure)
    }

    @Test fun errorKeepsStatusAndDoesNotEchoSecrets() = runBlocking {
        val error = """{"error":{"code":"1002","message":"invalid key dummy"}}"""
        val message = client(error, 401).testConnection(settings).exceptionOrNull()!!.message!!
        assertTrue(message.contains("401") && message.contains("1002"))
        assertFalse(message.contains("dummy"))
        assertTrue(client(error).testConnection(settings).isFailure)
    }

    @Test fun chatUrlCanFetchListAndSelectModel() = runBlocking {
        val models = client("""{"data":[{"id":"demo"},{"id":"demo"}]}""")
            .fetchAvailableModels("https://example.test/v1/chat/completions/", "dummy")
        assertEquals(listOf("demo"), models.getOrThrow())
        assertEquals("/v1/models", requests.single().url.encodedPath)
    }
}
