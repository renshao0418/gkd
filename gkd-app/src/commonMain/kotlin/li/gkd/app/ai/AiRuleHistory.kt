package li.gkd.app.ai

import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import li.gkd.app.storage.appStorage

/** How many recent generations the assistant keeps; older records are dropped. */
const val AI_RULE_HISTORY_LIMIT = 50

/**
 * One successful AI rule generation. Stores both the inputs (so the configuration can be
 * restored) and the result (rule text, validation, thinking process).
 */
@Serializable
data class AiRuleHistoryItem(
    val id: Long,
    val requirement: String = "",
    val scope: String = AiRuleScope.App.name,
    val appId: String = "",
    val currentRuleText: String? = null,
    val snapshotText: String = "",
    val snapshotId: Long? = null,
    /** File name inside the AI assistant storage directory. */
    val screenshotFile: String? = null,
    val screenshotName: String? = null,
    val ruleText: String = "",
    val valid: Boolean = true,
    val validationMessage: String? = null,
    val repaired: Boolean = false,
    val reasoning: String = "",
    /** Identity of the existing rule group being edited, when the generation modified one. */
    val existingRuleSubsId: Long? = null,
    val existingRuleGroupKey: Int? = null,
    val existingRuleAppId: String? = null,
)

/**
 * Inserts [item] at the head of [current] and keeps at most [limit] records. Returns the kept
 * list together with the records dropped by the limit (so their files can be cleaned up).
 */
fun mergeAiRuleHistory(
    current: List<AiRuleHistoryItem>,
    item: AiRuleHistoryItem,
    limit: Int = AI_RULE_HISTORY_LIMIT,
): Pair<List<AiRuleHistoryItem>, List<AiRuleHistoryItem>> {
    val merged = (listOf(item) + current).distinctBy { it.id }
    return merged.take(limit) to merged.drop(limit)
}

/** Screenshot files belonging to history records, kept beside the persisted history list. */
object AiRuleHistoryFiles {
    private fun directory(): File = appStorage().aiAssistant

    fun file(name: String): File = directory().resolve(name)

    suspend fun saveScreenshot(id: Long, screenshot: AiScreenshot?): Pair<String?, String?> =
        withContext(Dispatchers.IO) {
            if (screenshot == null || screenshot.bytes.isEmpty()) {
                return@withContext null to null
            }
            val name = "screenshot-$id.img"
            runCatching {
                file(name).writeBytes(screenshot.bytes)
                name to screenshot.fileName
            }.getOrElse { null to null }
        }

    suspend fun loadScreenshot(item: AiRuleHistoryItem): AiScreenshot? {
        val name = item.screenshotFile ?: return null
        val path = file(name).absolutePath
        if (!File(path).isFile) return null
        return runCatching {
            loadAiScreenshotFile(path, item.screenshotName?.takeIf { it.isNotBlank() } ?: "screenshot.jpg")
        }.getOrNull()
    }

    suspend fun deleteScreenshot(name: String?) {
        if (name.isNullOrBlank()) return
        withContext(Dispatchers.IO) {
            runCatching { file(name).delete() }
        }
    }
}
