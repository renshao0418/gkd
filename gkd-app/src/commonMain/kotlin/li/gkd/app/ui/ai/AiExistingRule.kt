package li.gkd.app.ui.ai

import li.gkd.app.subscription.RawSubscription
import li.gkd.app.subscription.SubscriptionSnapshot
import li.gkd.db.SubscriptionIds

/** A saved rule group that can be picked as the base for an AI edit. */
data class AiExistingRule(
    val subsId: Long,
    val subscriptionName: String,
    val groupKey: Int,
    /** `null` means this is a global rule group. */
    val appId: String?,
    val groupName: String,
    val appName: String?,
    val ruleCount: Int,
) {
    val isGlobal: Boolean
        get() = appId == null

    val displayName: String
        get() = groupName.ifBlank { "#$groupKey" }
}

fun buildAiExistingRules(
    snapshot: SubscriptionSnapshot?,
    appNames: Map<String, String> = emptyMap(),
): List<AiExistingRule> {
    if (snapshot == null) return emptyList()
    val subscriptions =
        snapshot.subscriptions.values
            .filter { SubscriptionIds.isLocal(it.id) }
            .sortedWith(
                compareBy<RawSubscription>(
                    { it.name },
                    { it.id },
                ),
            )
    return buildList {
        subscriptions.forEach { subscription ->
            subscription.globalGroups.forEach { group ->
                add(
                    AiExistingRule(
                        subsId = subscription.id,
                        subscriptionName = subscription.name,
                        groupKey = group.key,
                        appId = null,
                        groupName = group.name,
                        appName = null,
                        ruleCount = group.rules.size,
                    ),
                )
            }
            subscription.apps
                .filter { it.groups.isNotEmpty() }
                .sortedBy { appNames[it.id] ?: it.name ?: it.id }
                .forEach { app ->
                    val appName = appNames[app.id] ?: app.name ?: app.id
                    app.groups.forEach { group ->
                        add(
                            AiExistingRule(
                                subsId = subscription.id,
                                subscriptionName = subscription.name,
                                groupKey = group.key,
                                appId = app.id,
                                groupName = group.name,
                                appName = appName,
                                ruleCount = group.rules.size,
                            ),
                        )
                    }
                }
        }
    }
}
