package li.gkd.app.ai

import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class AiRuleStreamTest {
    @Test
    fun generateStreamsReasoningDeltasAndAccumulatesContent() = runBlocking {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val requestedBody = StringBuilder()
        val ruleJson =
            """{"name":"点击跳过","key":0,"rules":[{"name":"点击跳过","matches":["[text='跳过']"],"action":"click"}]}"""
        val part1 = ruleJson.take(24)
        val part2 = ruleJson.drop(24)
        fun chunk(delta: Pair<String, String>): String =
            buildJsonObject {
                    put(
                        "choices",
                        kotlinx.serialization.json.JsonArray(
                            listOf(
                                buildJsonObject {
                                    put(
                                        "delta",
                                        buildJsonObject { put(delta.first, delta.second) },
                                    )
                                },
                            ),
                        ),
                    )
                }
                .toString()
        server.createContext("/v1/chat/completions") { exchange ->
            requestedBody.append(exchange.requestBody.readBytes().decodeToString())
            exchange.responseHeaders.add("Content-Type", "text/event-stream")
            exchange.sendResponseHeaders(200, 0)
            exchange.responseBody.use { out ->
                listOf(
                        chunk("reasoning_content" to "先找"),
                        chunk("reasoning_content" to "跳过按钮"),
                        chunk("content" to part1),
                        chunk("content" to part2),
                        "[DONE]",
                    )
                    .forEach { payload ->
                        val line = if (payload == "[DONE]") "data: [DONE]" else "data: $payload"
                        out.write((line + "\n\n").toByteArray())
                        out.flush()
                    }
            }
        }
        server.start()
        // 独立客户端，避免与其他测试共享（部分测试会关闭共享客户端）
        val client = HttpClient(OkHttp) { engine { clientCacheSize = 0 } }
        try {
            val deltas = StringBuilder()
            val generation =
                AiRuleClient.generate(
                    client = client,
                    config =
                        AiRuleConfig(
                            baseUrl = "http://127.0.0.1:${server.address.port}/v1",
                            apiKey = "test-key",
                            model = "test-model",
                        ),
                    input =
                        AiRuleInput(
                            requirement = "点击跳过",
                            scope = AiRuleScope.App,
                            appId = "com.example.app",
                        ),
                    onReasoningDelta = { delta -> deltas.append(delta) },
                )
            assertEquals("先找跳过按钮", deltas.toString())
            assertEquals("先找跳过按钮", generation.reasoning)
            assertEquals(ruleJson, generation.text)
            assertTrue(generation.validation is AiValidationResult.Valid)
            assertTrue(requestedBody.contains("\"stream\":true"))
        } finally {
            client.close()
            server.stop(0)
        }
    }
}
