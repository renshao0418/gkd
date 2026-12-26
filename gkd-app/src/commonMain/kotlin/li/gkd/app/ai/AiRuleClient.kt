package li.gkd.app.ai

import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.HttpClient
import io.ktor.client.request.preparePost
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.LineEnding
import io.ktor.utils.io.readLine
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import li.gkd.app.network.NetworkClients
import li.gkd.app.subscription.SubscriptionEditResult
import li.gkd.app.subscription.SubscriptionInputParser

private const val STREAM_TIMEOUT_MS = 300_000L
private const val MODELS_TIMEOUT_MS = 20_000L
private const val MAX_SNAPSHOT_CHARS = 12_000
private val json = Json { ignoreUnknownKeys = true }

object AiRuleClient {
    suspend fun generate(
        config: AiRuleConfig,
        input: AiRuleInput,
        onReasoningDelta: (String) -> Unit = {},
    ): AiRuleGeneration =
        generate(NetworkClients.client, config, input, onReasoningDelta)

    internal suspend fun generate(
        client: HttpClient,
        config: AiRuleConfig,
        input: AiRuleInput,
        onReasoningDelta: (String) -> Unit = {},
    ): AiRuleGeneration {
        require(config.isConfigured) { "AI service is not configured" }
        require(input.hasContent) { "Requirement, snapshot or screenshot is required" }
        val messages = buildMessages(input)
        val reasoning = StringBuilder()
        val onReasoning: (String) -> Unit = { delta ->
            if (delta.isNotEmpty()) {
                reasoning.append(delta)
                onReasoningDelta(delta)
            }
        }
        val first = extractRuleText(requestChat(client, config, messages, onReasoning))
        val firstValidation = validate(first, input)
        val firstError =
            (firstValidation as? AiValidationResult.Invalid)?.message
                ?: return AiRuleGeneration(
                    text = first,
                    validation = AiValidationResult.Valid,
                    reasoning = reasoning.toString(),
                )
        val repairMessages =
            messages + listOf(
                ChatMessage("assistant", first),
                ChatMessage(
                    "user",
                    "上面的规则未通过 GKD 本地校验，错误为：$firstError\n" +
                        "请只修正错误并重新输出完整的 JSON5 规则对象，不要输出其他内容",
                ),
            )
        val repairedText =
            extractRuleText(requestChat(client, config, repairMessages, onReasoning))
        return AiRuleGeneration(
            text = repairedText,
            validation = validate(repairedText, input),
            repaired = true,
            reasoning = reasoning.toString(),
        )
    }

    suspend fun fetchModels(config: AiRuleConfig): List<String> {
        require(config.baseUrl.isNotBlank()) { "API base URL is empty" }
        val endpoint =
            config.baseUrl.trim().trimEnd('/').let { root ->
                if (root.endsWith("/models")) root else "$root/models"
            }
        val responseText =
            withTimeout(MODELS_TIMEOUT_MS) {
                NetworkClients.client.get(endpoint) {
                    if (config.apiKey.isNotBlank()) bearerAuth(config.apiKey.trim())
                    header(HttpHeaders.Accept, ContentType.Application.Json.toString())
                }.let { response ->
                    val text = response.bodyAsText()
                    if (!response.status.isSuccess()) {
                        throw AiRuleException(extractApiError(text, response.status.value))
                    }
                    text
                }
            }
        return parseModelsResponse(responseText)
    }

    fun parseModelsResponse(responseText: String): List<String> {
        val root =
            runCatching { json.parseToJsonElement(responseText).jsonObject }
                .getOrElse { throw AiRuleException("Invalid models response") }
        val data = root["data"] as? JsonArray ?: return emptyList()
        return data.mapNotNull { item ->
            (item as? JsonObject)?.get("id")?.jsonPrimitive?.content?.trim()?.takeIf { it.isNotEmpty() }
        }.distinct().sorted()
    }

    fun buildMessages(input: AiRuleInput): List<ChatMessage> {
        val scopeInstruction =
            if (input.scope == AiRuleScope.App) {
                "生成【应用规则】：只输出一个规则组对象，包含 name、key(0)、rules，不要包含 id 或 groups 外层"
            } else {
                "生成【全局规则】：只输出一个规则组对象，包含 name、key(0)、matchAnyApp、rules；" +
                    "如需限定应用可在组内使用 apps 字段"
            }
        val systemPrompt =
            buildString {
                append("你是 GKD（Android 自动点击）规则编写助手。")
                append("必须只输出一个合法的 JSON5 规则对象，可放在 ```json5 代码块中，不要输出解释文字。\n\n")
                append(scopeInstruction)
                append("\n\n规则结构示例（应用规则）：\n")
                append(
                    """{
  name: "跳过广告",
  key: 0,
  rules: [
    {
      name: "点击跳过按钮",
      matches: ["[text='跳过']"],
      action: "click"
    }
  ]
}""",
                )
                append("\n\n常用规则字段：matches(选择器数组)、excludeMatches、anyMatches、")
                append("action(\"click\"/\"back\"/\"swipe\"，默认 click)、actionCd(毫秒)、")
                append("actionMaximum(次数)、activityIds、excludeActivityIds、preKeys、matchDelay。\n")
                append("只在确有必要时添加限制字段，优先简洁。\n\n")
                append("GKD 选择器语法：\n")
                append("- 属性写法：[vid=\"...\"]、[id=\"...\"]、[text=\"...\"]、[text^=\"...\"]、")
                append("[text*=\"...\"]、[text$=\"...\"]、[desc=\"...\"]、[name=\"...\"]、")
                append("[clickable=true]、[visible=true]；正则用 [text~=\"...\"]\n")
                append("- 关系组合（注意方向与 CSS 相反，最右侧是最终要点击的节点）：")
                append("A > B 表示 A 是 B 的祖先；A < B 表示 A 是 B 的子节点；")
                append("A + B 表示 A 在 B 之前（前一个兄弟）；A - B 表示 A 在 B 之后（后一个兄弟）；")
                append("A >> B 表示 A 是 B 的任意祖先；A << B 表示 A 是 B 的任意后代\n")
                append("- 优先使用快照中真实出现的 vid / text / desc 精确匹配，")
                append("严禁编造快照中不存在的 vid、id 或文本\n")
                append("- 若只有一个目标节点，单个属性选择器通常比长路径更稳定\n")
                append("- 字符串中的反斜杠与引号按 JSON5 正确转义\n")
            }
        val userPrompt =
            buildString {
                if (input.requirement.isNotBlank()) {
                    append("需求：").append(input.requirement.trim()).append('\n')
                } else {
                    append("需求：根据提供的截图或界面快照，自动点击广告的跳过/关闭按钮\n")
                }
                if (input.appId != null) {
                    append("目标应用包名：").append(input.appId)
                    if (!input.appName.isNullOrBlank()) append("（").append(input.appName).append("）")
                    append('\n')
                }
                if (!input.currentRuleText.isNullOrBlank()) {
                    append("\n当前规则（请在此基础上按需求修改）：\n")
                    append(input.currentRuleText.take(MAX_SNAPSHOT_CHARS))
                    append('\n')
                }
                if (input.snapshotText.isNotBlank()) {
                    append("\n界面快照节点信息（#id 为节点编号，parent= 为父节点编号，")
                    append("每行是节点的真实属性，可从中提取 vid/text/desc/id）：\n")
                    append(input.snapshotText.take(MAX_SNAPSHOT_CHARS))
                    append('\n')
                }
                if (input.screenshotDataUrl != null) {
                    append("\n已附上界面截图。请结合截图中的文字、按钮和布局判断要点击的目标；")
                    append("截图只能帮助理解界面，不能凭画面猜测 vid 或资源 id，")
                    append("优先使用截图里可读到的文字（text）或内容描述（desc）编写选择器。\n")
                } else if (input.snapshotText.isBlank()) {
                    append("\n未提供界面快照或截图：请优先根据需求中的原文关键字编写，")
                    append("不要猜测 vid 或控件 ID，并提醒用户用快照核对\n")
                }
            }
        return listOf(
            ChatMessage("system", systemPrompt),
            ChatMessage("user", userPrompt, imageDataUrls = listOfNotNull(input.screenshotDataUrl)),
        )
    }

    fun toWireMessages(messages: List<ChatMessage>): List<JsonObject> =
        messages.map { message ->
            val content: JsonElement =
                if (message.imageDataUrls.isEmpty()) {
                    JsonPrimitive(message.content)
                } else {
                    JsonArray(
                        buildList {
                            add(
                                JsonObject(
                                    mapOf(
                                        "type" to JsonPrimitive("text"),
                                        "text" to JsonPrimitive(message.content),
                                    ),
                                ),
                            )
                            message.imageDataUrls.forEach { url ->
                                add(
                                    JsonObject(
                                        mapOf(
                                            "type" to JsonPrimitive("image_url"),
                                            "image_url" to JsonObject(mapOf("url" to JsonPrimitive(url))),
                                        ),
                                    ),
                                )
                            }
                        },
                    )
                }
            JsonObject(
                mapOf(
                    "role" to JsonPrimitive(message.role),
                    "content" to content,
                ),
            )
        }

    suspend fun validate(
        text: String,
        input: AiRuleInput,
    ): AiValidationResult {
        val parsed =
            when (val result = SubscriptionInputParser.parse(text)) {
                is SubscriptionEditResult.Rejected ->
                    return AiValidationResult.Invalid(result.errorMessage.resolve())
                is SubscriptionEditResult.Success -> result.value
            }
        val checked =
            when (input.scope) {
                AiRuleScope.App -> parsed.parseAppGroups(input.appId.orEmpty())
                AiRuleScope.Global -> parsed.parseGlobalGroup().map { listOf(it) }
            }
        return when (checked) {
            is SubscriptionEditResult.Rejected ->
                AiValidationResult.Invalid(checked.errorMessage.resolve())
            is SubscriptionEditResult.Success -> AiValidationResult.Valid
        }
    }

    fun extractRuleText(content: String): String {
        val blocks = codeBlockRegex.findAll(content).mapNotNull { match ->
            val body = match.groupValues[1].trim()
            body.takeIf { it.contains('{') }
        }.toList()
        if (blocks.isNotEmpty()) return blocks.first()
        val start = content.indexOf('{')
        val end = content.lastIndexOf('}')
        if (start >= 0 && end > start) return content.substring(start, end + 1).trim()
        return content.trim()
    }

    private suspend fun requestChat(
        client: HttpClient,
        config: AiRuleConfig,
        messages: List<ChatMessage>,
        onReasoningDelta: (String) -> Unit = {},
    ): String {
        val endpoint =
            config.baseUrl.trim().trimEnd('/').let { root ->
                if (root.endsWith("/chat/completions")) root else "$root/chat/completions"
            }
        val body =
            json.encodeToString(
                ChatCompletionRequest(
                    model = config.model.trim(),
                    messages = toWireMessages(messages),
                    temperature = 0.2,
                    stream = true,
                ),
            )
        return try {
            withTimeout(STREAM_TIMEOUT_MS) {
                client.preparePost(endpoint) {
                    bearerAuth(config.apiKey.trim())
                    header(HttpHeaders.ContentType, ContentType.Application.Json.toString())
                    header(HttpHeaders.Accept, "text/event-stream")
                    setBody(body)
                }.execute { response ->
                    if (!response.status.isSuccess()) {
                        throw AiRuleException(extractApiError(response.bodyAsText(), response.status.value))
                    }
                    val contentType = response.headers[HttpHeaders.ContentType].orEmpty()
                    if (contentType.contains("event-stream", ignoreCase = true)) {
                        readChatStream(response.bodyAsChannel(), onReasoningDelta)
                    } else {
                        // 部分网关会忽略 stream 参数，直接返回完整 JSON 响应
                        val parsed = parseChatResponse(response.bodyAsText())
                        if (parsed.reasoning.isNotEmpty()) onReasoningDelta(parsed.reasoning)
                        parsed.content
                    }
                }
            }
        } catch (e: TimeoutCancellationException) {
            throw AiRuleException("AI request timed out")
        }
    }

    private suspend fun readChatStream(
        channel: ByteReadChannel,
        onReasoningDelta: (String) -> Unit,
    ): String {
        val content = StringBuilder()
        while (true) {
            val line = channel.readLine(LineEnding.Lenient) ?: break
            val trimmed = line.trim()
            if (!trimmed.startsWith("data:")) continue
            val data = trimmed.removePrefix("data:").trim()
            if (data.isEmpty()) continue
            if (data == "[DONE]") break
            // 忽略少数网关发送的非 JSON 心跳/注释
            if (!data.startsWith("{")) continue
            val chunk = parseStreamChunk(data)
            if (chunk.reasoning.isNotEmpty()) onReasoningDelta(chunk.reasoning)
            if (chunk.content.isNotEmpty()) content.append(chunk.content)
        }
        if (content.isEmpty()) throw AiRuleException("AI response contains no text")
        return content.toString()
    }

    fun parseChatContent(responseText: String): String = parseChatResponse(responseText).content

    fun parseChatResponse(responseText: String): ChatResponse {
        val root =
            runCatching { json.parseToJsonElement(responseText).jsonObject }
                .getOrElse { throw AiRuleException("Invalid AI response") }
        throwIfApiError(root)
        val choices = root["choices"] as? JsonArray
        val first = choices?.firstOrNull() as? JsonObject
        val message = first?.get("message") as? JsonObject
        val content =
            extractContent(message?.get("content") ?: first?.get("text"))
                ?: throw AiRuleException("AI response contains no text")
        return ChatResponse(
            content = content,
            reasoning = extractReasoning(message) ?: extractReasoning(first) ?: "",
        )
    }

    /**
     * Parses one SSE `data:` payload. Supports OpenAI style delta chunks as well as common
     * reasoning fields (`reasoning_content`, `reasoning`, `thinking`).
     */
    fun parseStreamChunk(data: String): ChatStreamChunk {
        val root =
            runCatching { json.parseToJsonElement(data).jsonObject }
                .getOrElse { throw AiRuleException("Invalid AI response") }
        throwIfApiError(root)
        val choices = root["choices"] as? JsonArray
        val first = choices?.firstOrNull() as? JsonObject
        val delta = (first?.get("delta") as? JsonObject) ?: (first?.get("message") as? JsonObject)
        val content = extractContent(delta?.get("content")) ?: extractContent(first?.get("text")) ?: ""
        val reasoning = extractReasoning(delta) ?: extractReasoning(first) ?: ""
        return ChatStreamChunk(content = content, reasoning = reasoning)
    }

    private fun extractContent(element: JsonElement?): String? =
        when (element) {
            is JsonPrimitive -> element.contentOrNull
            is JsonArray ->
                element.joinToString("") { part ->
                    (part as? JsonObject)?.get("text")?.let { text ->
                        (text as? JsonPrimitive)?.contentOrNull.orEmpty()
                    }.orEmpty()
                }
            else -> null
        }

    private fun extractReasoning(container: JsonObject?): String? {
        if (container == null) return null
        for (key in REASONING_KEYS) {
            val text = extractContent(container[key])
            if (!text.isNullOrEmpty()) return text
        }
        return null
    }

    private fun throwIfApiError(root: JsonObject) {
        val error = root["error"] ?: return
        val message =
            when (error) {
                is JsonObject -> error["message"]?.jsonPrimitive?.contentOrNull
                is JsonPrimitive -> error.contentOrNull
                else -> null
            }
        if (!message.isNullOrBlank()) throw AiRuleException(message.take(300))
    }

    private fun extractApiError(
        text: String,
        status: Int,
    ): String {
        val detail =
            runCatching {
                val error = json.parseToJsonElement(text).jsonObject["error"]
                when (error) {
                    is JsonObject -> error["message"]?.jsonPrimitive?.content
                    is JsonPrimitive -> error.content
                    else -> null
                }
            }.getOrNull()
        return buildString {
            append("HTTP $status")
            if (!detail.isNullOrBlank()) append(": ").append(detail.take(300))
        }
    }

    private val codeBlockRegex = Regex("```[A-Za-z0-9_-]*\\s*([\\s\\S]*?)```")
}

class AiRuleException(message: String) : Exception(message)

data class ChatMessage(
    val role: String,
    val content: String,
    val imageDataUrls: List<String> = emptyList(),
)

data class ChatResponse(
    val content: String,
    val reasoning: String = "",
)

data class ChatStreamChunk(
    val content: String = "",
    val reasoning: String = "",
)

@Serializable
private data class ChatCompletionRequest(
    val model: String,
    val messages: List<JsonObject>,
    val temperature: Double,
    val stream: Boolean = false,
)

private val REASONING_KEYS = listOf("reasoning_content", "reasoning", "thinking")
