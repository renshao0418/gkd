package li.gkd.app.ui.ai

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import li.gkd.app.ai.AiRuleHistoryItem
import li.gkd.app.ai.AiRuleScope
import li.gkd.app.resources.*
import li.gkd.app.time.format
import li.gkd.app.ui.component.GkIconButton
import li.gkd.app.ui.component.GkIcons
import li.gkd.app.ui.component.GkModalBottomSheet
import li.gkd.app.ui.component.GkPageBottomSpace
import li.gkd.app.ui.style.itemPadding
import org.jetbrains.compose.resources.stringResource

/**
 * Shows the last [li.gkd.app.ai.AI_RULE_HISTORY_LIMIT] successful generations. Tapping a record
 * restores its inputs and result into the assistant form.
 */
@Composable
internal fun AiRuleHistorySheet(
    items: List<AiRuleHistoryItem>,
    onSelect: (AiRuleHistoryItem) -> Unit,
    onDelete: (AiRuleHistoryItem) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    GkModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                GkIcons.History,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = stringResource(Res.string.ai_history_title),
                style = MaterialTheme.typography.titleLarge,
            )
            Spacer(Modifier.weight(1f))
            if (items.isNotEmpty()) {
                Text(
                    text = items.size.toString(),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(Res.string.ai_history_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp),
        )
        Spacer(Modifier.height(8.dp))
        if (items.isEmpty()) {
            Text(
                text = stringResource(Res.string.ai_history_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            )
        } else {
            LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 480.dp)) {
                items(items, key = { it.id }) { item ->
                    AiRuleHistoryCard(
                        item = item,
                        onClick = { onSelect(item) },
                        onDelete = { onDelete(item) },
                    )
                }
            }
        }
        GkPageBottomSpace()
    }
}

@Composable
private fun AiRuleHistoryCard(
    item: AiRuleHistoryItem,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    val scopeLabel =
        stringResource(
            if (item.scope == AiRuleScope.Global.name) Res.string.ai_scope_global
            else Res.string.ai_scope_app,
        )
    val statusLabel =
        stringResource(
            if (item.valid) Res.string.ai_result_valid else Res.string.ai_result_invalid,
        )
    val timeText = remember(item.id) { item.id.format("yyyy-MM-dd HH:mm:ss") }
    val extraLabels =
        buildList {
            if (item.snapshotText.isNotBlank()) {
                add(stringResource(Res.string.ai_history_with_snapshot))
            }
            if (item.screenshotFile != null) {
                add(stringResource(Res.string.ai_history_with_screenshot))
            }
            if (item.reasoning.isNotBlank()) {
                add(stringResource(Res.string.ai_history_with_thinking))
            }
        }
    Card(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .clickable(onClick = onClick),
    ) {
        Column(modifier = Modifier.itemPadding()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = timeText,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = scopeLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color =
                        if (item.valid) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.error,
                )
                Spacer(Modifier.weight(1f))
                GkIconButton(
                    imageVector = GkIcons.Delete,
                    contentDescription = stringResource(Res.string.ai_history_delete),
                    onClick = onDelete,
                )
            }
            Text(
                text =
                    item.requirement.ifBlank {
                        stringResource(Res.string.ai_history_no_requirement)
                    },
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val metaParts =
                buildList {
                    if (item.appId.isNotBlank()) add(item.appId)
                    addAll(extraLabels)
                }
            if (metaParts.isNotEmpty()) {
                Text(
                    text = metaParts.joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(6.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                Text(
                    text = item.ruleText,
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 5,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(8.dp),
                )
            }
        }
    }
}
