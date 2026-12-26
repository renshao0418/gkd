package li.gkd.app.ai

import kotlin.test.Test
import kotlin.test.assertEquals

class AiRuleHistoryTest {
    @Test
    fun mergeKeepsNewestAndDropsOldestBeyondLimit() {
        val current = (1..50).map { item(id = it.toLong()) }
        val (kept, dropped) = mergeAiRuleHistory(current, item(id = 100L))
        assertEquals(50, kept.size)
        assertEquals(100L, kept.first().id)
        assertEquals(listOf(50L), dropped.map { it.id })
    }

    @Test
    fun mergeReplacesSameIdAndKeepsOrder() {
        val current = listOf(item(3), item(2), item(1))
        val (kept, dropped) = mergeAiRuleHistory(current, item(2))
        assertEquals(listOf(2L, 3L, 1L), kept.map { it.id })
        assertEquals(emptyList(), dropped)
    }

    private fun item(id: Long) = AiRuleHistoryItem(id = id, ruleText = "rule-$id")
}
