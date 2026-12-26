package li.gkd.app.ai

import kotlinx.serialization.Serializable

@Serializable
data class AiRuleConfig(
    val baseUrl: String = DEFAULT_BASE_URL,
    val apiKey: String = "",
    val model: String = DEFAULT_MODEL,
) {
    val isConfigured: Boolean
        get() = baseUrl.isNotBlank() && apiKey.isNotBlank() && model.isNotBlank()

    companion object {
        const val DEFAULT_BASE_URL = "https://api.openai.com/v1"
        const val DEFAULT_MODEL = "gpt-4o-mini"
    }
}

enum class AiRuleScope {
    App,
    Global,
}

data class AiRuleInput(
    val requirement: String,
    val scope: AiRuleScope,
    val appId: String? = null,
    val appName: String? = null,
    val snapshotText: String = "",
    val currentRuleText: String? = null,
)

sealed interface AiValidationResult {
    data object Valid : AiValidationResult

    data class Invalid(val message: String) : AiValidationResult
}

data class AiRuleGeneration(
    val text: String,
    val validation: AiValidationResult,
    val repaired: Boolean = false,
)
