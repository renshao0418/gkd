package li.gkd.app.ui.ai

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import li.gkd.app.subscription.RawSubscriptionParser
import li.gkd.app.subscription.SubscriptionSnapshot

class AiExistingRuleTest {
    @Test
    fun listsGlobalGroupsThenAppsWithResolvedAppNames() {
        val local =
            RawSubscriptionParser.parse(
                """
                {
                  id: -2,
                  name: '本地订阅',
                  version: 0,
                  globalGroups: [{ key: 0, name: '全局跳过', rules: [] }],
                  apps: [
                    {
                      id: 'com.example.b',
                      name: 'B App',
                      groups: [{ key: 1, name: 'B 规则', rules: [] }],
                    },
                    {
                      id: 'com.example.a',
                      name: 'A App',
                      groups: [{ key: 2, name: 'A 规则', rules: [] }],
                    },
                    { id: 'com.example.empty', name: 'Empty', groups: [] },
                  ],
                }
                """.trimIndent(),
            )
        val remote =
            RawSubscriptionParser.parse(
                """
                {
                  id: 100,
                  name: '远程订阅',
                  version: 1,
                  globalGroups: [{ key: 1, name: '远程全局', rules: [] }],
                  apps: [],
                }
                """.trimIndent(),
            )
        val snapshot =
            SubscriptionSnapshot(
                subscriptions = mapOf(-2L to local, 100L to remote),
            )
        val rules =
            buildAiExistingRules(
                snapshot,
                appNames = mapOf("com.example.a" to "A 改名"),
            )
        assertEquals(
            listOf("全局跳过", "A 规则", "B 规则"),
            rules.map { it.displayName },
        )
        assertTrue(rules.none { it.subsId == 100L })
        val appRule = rules.first { it.subsId == -2L && it.groupKey == 2 }
        assertEquals("A 改名", appRule.appName)
        assertEquals("com.example.a", appRule.appId)
        assertEquals("本地订阅", appRule.subscriptionName)
        assertTrue(!appRule.isGlobal)
        val globalRule = rules.first { it.subsId == -2L && it.groupKey == 0 }
        assertTrue(globalRule.isGlobal)
        assertEquals(null, globalRule.appName)
    }

    @Test
    fun countsRulesAndFallsBackForBlankNamesAndMissingSnapshot() {
        val local =
            RawSubscriptionParser.parse(
                """
                {
                  id: -2,
                  name: 'Local',
                  version: 0,
                  apps: [
                    {
                      id: 'com.example',
                      groups: [
                        {
                          key: 9,
                          name: '',
                          rules: [{ matches: '[text="skip"]' }],
                        },
                      ],
                    },
                  ],
                }
                """.trimIndent(),
            )
        val rules =
            buildAiExistingRules(
                SubscriptionSnapshot(subscriptions = mapOf(-2L to local)),
            )
        assertEquals(1, rules.size)
        assertEquals("#9", rules.single().displayName)
        assertEquals(1, rules.single().ruleCount)
        assertTrue(buildAiExistingRules(null).isEmpty())
    }
}
