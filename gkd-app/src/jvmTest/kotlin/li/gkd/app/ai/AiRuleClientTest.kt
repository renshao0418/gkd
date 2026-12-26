package li.gkd.app.ai

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class AiRuleClientTest {
    @Test
    fun extractRuleTextPrefersFencedJson5Block() {
        val answer =
            buildString {
                append("思路：匹配跳过按钮\n\n")
                append("```json5\n")
                append("{\n  name: '跳过广告',\n  key: 0,\n  rules: []\n}\n")
                append("```\n")
                append("请核对快照")
            }
        assertEquals(
            "{\n  name: '跳过广告',\n  key: 0,\n  rules: []\n}",
            AiRuleClient.extractRuleText(answer),
        )
    }

    @Test
    fun extractRuleTextFallsBackToOuterBraces() {
        val raw = "Here is the rule: {name: 'a', key: 0, rules: []} thanks"
        assertEquals("{name: 'a', key: 0, rules: []}", AiRuleClient.extractRuleText(raw))
    }

    @Test
    fun buildMessagesCarriesSnapshotAndGkdRelationSemantics() {
        val messages =
            AiRuleClient.buildMessages(
                AiRuleInput(
                    requirement = "点击跳过",
                    scope = AiRuleScope.App,
                    appId = "com.example.app",
                    appName = "Example",
                    snapshotText = "#12  parent=1  vid=skip_btn  text=跳过",
                ),
            )
        assertEquals(2, messages.size)
        assertEquals("system", messages[0].role)
        assertTrue(messages[0].content.contains("A > B 表示 A 是 B 的祖先"))
        assertTrue(messages[1].content.contains("com.example.app"))
        assertTrue(messages[1].content.contains("vid=skip_btn"))
    }

    @Test
    fun validateAcceptsGeneratedAppRuleAndRejectsInvalidSelector() = runBlocking {
        val input =
            AiRuleInput(
                requirement = "点击跳过",
                scope = AiRuleScope.App,
                appId = "com.example.app",
            )
        val valid =
            """{
              name: '跳过广告',
              key: 0,
              rules: [
                { name: '点击跳过', matches: ["[text='跳过']"], action: 'click' }
              ]
            }"""
        assertEquals(AiValidationResult.Valid, AiRuleClient.validate(valid, input))
        val invalid =
            """{
              name: '跳过广告',
              key: 0,
              rules: [
                { name: '错误选择器', matches: ["[text='跳过"], action: 'click' }
              ]
            }"""
        assertTrue(AiRuleClient.validate(invalid, input) is AiValidationResult.Invalid)
    }

    @Test
    fun parseChatContentSupportsStringAndArrayContent() {
        val stringResponse =
            """{"choices":[{"message":{"role":"assistant","content":"{\"name\":\"a\"}"}}]}"""
        assertEquals("{\"name\":\"a\"}", AiRuleClient.parseChatContent(stringResponse))
        val arrayResponse =
            """{"choices":[{"message":{"content":[{"type":"text","text":"part1"},{"type":"text","text":"part2"}]}}]}"""
        assertEquals("part1part2", AiRuleClient.parseChatContent(arrayResponse))
        assertFailsWith<AiRuleException> {
            AiRuleClient.parseChatContent("""{"choices":[]}""")
        }
    }

    @Test
    fun parseModelsResponseSortsAndDeduplicatesIds() {
        val response =
            """{"object":"list","data":[{"id":"gpt-4o-mini"},{"id":"deepseek-chat"},{"id":"gpt-4o-mini"}]}"""
        assertEquals(
            listOf("deepseek-chat", "gpt-4o-mini"),
            AiRuleClient.parseModelsResponse(response),
        )
        assertEquals(emptyList<String>(), AiRuleClient.parseModelsResponse("""{"data":[]}"""))
        assertFailsWith<AiRuleException> {
            AiRuleClient.parseModelsResponse("not json")
        }
    }

    @Test
    fun toWireMessagesUsesMultimodalContentWhenScreenshotPresent() {
        val dataUrl = "data:image/jpeg;base64,/9j/4AAQ"
        val messages =
            AiRuleClient.buildMessages(
                AiRuleInput(
                    requirement = "",
                    scope = AiRuleScope.App,
                    appId = "com.example.app",
                    screenshotDataUrl = dataUrl,
                ),
            )
        assertTrue(messages[1].content.contains("根据提供的截图或界面快照"))
        assertTrue(messages[1].imageDataUrls.contains(dataUrl))
        val wire = AiRuleClient.toWireMessages(messages)
        assertEquals(2, wire.size)
        assertTrue(wire[0]["content"] is JsonPrimitive)
        val parts = wire[1]["content"] as JsonArray
        assertEquals(2, parts.size)
        assertEquals("text", parts[0].jsonObject["type"]?.jsonPrimitive?.content)
        assertEquals("image_url", parts[1].jsonObject["type"]?.jsonPrimitive?.content)
        assertEquals(
            dataUrl,
            parts[1].jsonObject["image_url"]?.jsonObject?.get("url")?.jsonPrimitive?.content,
        )
    }
}
