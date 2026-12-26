package li.gkd.app.ui.ai

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import li.gkd.app.app.ActivityNames.getShowActivityId
import li.gkd.app.resources.*
import li.gkd.app.snapshot.SnapshotDisplayMode
import li.gkd.app.snapshot.SnapshotStore
import li.gkd.app.time.format
import li.gkd.app.ui.component.GkAppNameText
import li.gkd.app.ui.component.GkFixedTimeText
import li.gkd.app.ui.component.GkIconButton
import li.gkd.app.ui.component.GkIcons
import li.gkd.app.ui.component.GkModalBottomSheet
import li.gkd.app.ui.component.GkPageBottomSpace
import li.gkd.app.ui.image.appImageLoader
import li.gkd.app.ui.snapshot.buildSnapshotGroups
import li.gkd.db.Snapshot
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun AiSnapshotPickerSheet(
    snapshots: List<Snapshot>,
    appNames: Map<String, String>,
    loading: Boolean,
    error: String?,
    onRefresh: () -> Unit,
    onSelect: (Snapshot) -> Unit,
    onDismiss: () -> Unit,
    onPickView: (Snapshot) -> Unit = {},
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val groups =
        remember(snapshots, appNames) {
            buildSnapshotGroups(snapshots, appNames, SnapshotDisplayMode.ByTime)
        }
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
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = stringResource(Res.string.ai_snapshot_sheet_title),
                style = MaterialTheme.typography.titleLarge,
            )
            Spacer(modifier = Modifier.weight(1f))
            if (!loading && error == null && snapshots.isNotEmpty()) {
                Text(
                    text = snapshots.size.toString(),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                GkIconButton(
                    GkIcons.Autorenew,
                    contentDescription = stringResource(Res.string.ai_refresh_snapshots),
                    onClick = onRefresh,
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        when {
            loading && snapshots.isEmpty() -> {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(stringResource(Res.string.ai_snapshots_loading))
                }
            }
            error != null -> {
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                    TextButton(onClick = onRefresh) {
                        Text(stringResource(Res.string.ai_refresh_snapshots))
                    }
                }
            }
            groups.isEmpty() -> {
                Text(
                    text = stringResource(Res.string.ai_snapshots_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                )
            }
            else -> {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 150.dp),
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = 560.dp)
                            .padding(horizontal = 12.dp),
                    contentPadding = PaddingValues(bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    groups.forEach { group ->
                        item(key = group.key, span = { GridItemSpan(maxLineSpan) }) {
                            Text(
                                text = group.title,
                                modifier = Modifier.padding(top = 4.dp, start = 4.dp),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        items(group.snapshots, key = { it.id }) { snapshot ->
                            AiSnapshotPickerCard(
                                snapshot = snapshot,
                                appName = appNames[snapshot.appId] ?: snapshot.appId,
                                onClick = { onSelect(snapshot) },
                                onPickView = { onPickView(snapshot) },
                            )
                        }
                    }
                }
            }
        }
        GkPageBottomSpace()
    }
}

@Composable
private fun AiSnapshotPickerCard(
    snapshot: Snapshot,
    appName: String,
    onClick: () -> Unit,
    onPickView: () -> Unit,
) {
    val context = LocalPlatformContext.current
    val imageLoader = appImageLoader()
    val colorScheme = MaterialTheme.colorScheme
    val cardShape = RoundedCornerShape(12.dp)
    val screenshotFile = remember(snapshot.id) { SnapshotStore.screenshotFile(snapshot.id) }
    val modifiedAt = remember(screenshotFile) { screenshotFile.lastModified() }
    val cacheKey = remember(snapshot.id, modifiedAt) { "ai-snapshot-${snapshot.id}-$modifiedAt" }
    val request =
        remember(context, screenshotFile, cacheKey) {
            ImageRequest.Builder(context)
                .data(screenshotFile.path)
                .memoryCacheKey(cacheKey)
                .diskCachePolicy(CachePolicy.DISABLED)
                .build()
        }
    var imageFailed by remember(cacheKey) { mutableStateOf(!screenshotFile.exists()) }
    val activityLabel =
        remember(snapshot.appId, snapshot.activityId) {
            getShowActivityId(snapshot.appId, snapshot.activityId)?.takeIf(String::isNotBlank)
        }
    Box(modifier = Modifier.fillMaxWidth()) {
        Card(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clip(cardShape)
                    .clickable(
                        onClickLabel = stringResource(Res.string.ai_snapshot_sheet_title),
                        onClick = onClick,
                    ),
            shape = cardShape,
            colors = CardDefaults.cardColors(containerColor = colorScheme.surfaceContainer),
            border = BorderStroke(1.dp, colorScheme.outlineVariant),
        ) {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(4f / 3f)
                        .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                        .background(colorScheme.surfaceVariant),
            ) {
                AsyncImage(
                    imageLoader = imageLoader,
                    model = request,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                    onSuccess = { imageFailed = false },
                    onError = { imageFailed = true },
                )
                if (imageFailed) {
                    Text(
                        text = stringResource(Res.string.snapshot_screenshot_unavailable),
                        modifier = Modifier.align(Alignment.Center),
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GkAppNameText(
                    appId = snapshot.appId,
                    fallbackName = appName,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                )
                GkFixedTimeText(
                    text = snapshot.id.format("HH:mm:ss"),
                    style = MaterialTheme.typography.labelSmall,
                    color = colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = activityLabel ?: stringResource(Res.string.value_null),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 28.dp)
                        .padding(start = 10.dp, end = 10.dp, top = 2.dp, bottom = 8.dp),
                maxLines = 1,
                overflow = TextOverflow.MiddleEllipsis,
                style = MaterialTheme.typography.labelSmall,
                color =
                    if (activityLabel == null) colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                    else colorScheme.onSurface,
            )
        }
        // 快捷入口：直接从快照进入节点挑选页；叠在卡片之上以免遮挡整卡点击
        Surface(
            modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp),
            shape = RoundedCornerShape(8.dp),
            color = colorScheme.surface.copy(alpha = .82f),
        ) {
            Row(
                modifier =
                    Modifier
                        .clickable(onClick = onPickView)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    GkIcons.FrameInspect,
                    contentDescription = null,
                    tint = colorScheme.primary,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = stringResource(Res.string.ai_snapshot_pick_view),
                    style = MaterialTheme.typography.labelSmall,
                    color = colorScheme.onSurface,
                    maxLines = 1,
                )
            }
        }
    }
}
