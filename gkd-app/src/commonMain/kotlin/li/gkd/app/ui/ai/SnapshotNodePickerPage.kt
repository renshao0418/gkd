package li.gkd.app.ui.ai

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import li.gkd.app.app.ActivityNames.getShowActivityId
import li.gkd.app.model.NodeInfo
import li.gkd.app.resources.*
import li.gkd.app.snapshot.SnapshotNodeTree
import li.gkd.app.state.Loadable
import li.gkd.app.ui.MainViewModel
import li.gkd.app.ui.component.GkAppNameText
import li.gkd.app.ui.component.GkIconButton
import li.gkd.app.ui.component.GkIcons
import li.gkd.app.ui.image.appImageLoader
import li.gkd.app.ui.navigation.AiRuleAssistantRoute
import li.gkd.app.ui.navigation.ImagePreviewItem
import li.gkd.app.ui.navigation.ImagePreviewRoute
import li.gkd.app.ui.navigation.SnapshotNodePickerRoute
import li.gkd.app.ui.page.GkImagePreviewContent
import li.gkd.app.ui.platform.GkBackHandler
import li.gkd.app.ui.platform.GkSystemBars
import li.gkd.app.ui.platform.LocalUiHost
import li.gkd.app.ui.snapshot.GkSnapshotNodeOutline
import li.gkd.app.ui.snapshot.GkSnapshotNodeTreeSheet
import li.gkd.app.ui.snapshot.SnapshotNodeLocateRequest
import li.gkd.app.util.ToastUtils
import org.jetbrains.compose.resources.stringResource

/**
 * Lets the user tap a view on a snapshot screenshot (or a row in the node tree), mark any
 * number of views and hand them to the AI rule assistant.
 */
@Composable
fun SnapshotNodePickerPage(route: SnapshotNodePickerRoute) {
    val host = LocalUiHost.current
    val mainVm = MainViewModel.requireCurrent()
    val imageLoader = appImageLoader()
    val vm = viewModel { SnapshotNodePickerViewModel(route) }
    val state by vm.state.collectAsStateWithLifecycle()
    val selectedId by vm.selectedId.collectAsStateWithLifecycle()
    val pickedIds by vm.pickedIds.collectAsStateWithLifecycle()
    var treeVisible by remember { mutableStateOf(true) }
    var locateRequest by remember { mutableStateOf<SnapshotNodeLocateRequest?>(null) }
    val tree = state.tree
    val emptyHint = stringResource(Res.string.ai_pick_view_empty)
    val pickedNodes =
        remember(pickedIds, tree) { tree?.nodes?.filterKeys { it in pickedIds }.orEmpty() }

    fun goBack(): Unit {
        mainVm.navigator.pop()
    }

    fun finish(): Unit {
        if (pickedIds.isEmpty()) {
            ToastUtils.show(emptyHint)
            return
        }
        val snapshotId = state.snapshot?.id ?: route.snapshotId
        SnapshotNodePicking.publish(
            SnapshotNodePickResult(
                snapshotId = snapshotId,
                snapshotIds = (route.existingSnapshotIds + snapshotId).distinct(),
                pickedNodeIds = pickedIds.toList(),
            ),
        )
        mainVm.navigator.pop()
    }

    GkBackHandler(enabled = true) { goBack() }

    Box(Modifier.fillMaxSize()) {
        val snapshot = state.snapshot
        if (tree == null || snapshot == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                if (state.loading) {
                    CircularProgressIndicator()
                } else {
                    Text(
                        text =
                            state.error ?: stringResource(Res.string.snapshot_node_load_failed),
                        color = Color.White,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            return@Box
        }
        val snapshotUri = snapshotImageUri(snapshot.id)

        LaunchedEffect(tree) {
            // 打开时让首个已选节点在图片上高亮并定位
            locateRequest = pickedIds.firstOrNull()?.let { SnapshotNodeLocateRequest(it) }
        }

        GkImagePreviewContent(
            imageLoader = imageLoader,
            systemBars = { host.GkSystemBars(it, fullscreen = true) },
            route =
                ImagePreviewRoute(
                    title = stringResource(Res.string.ai_pick_view_title),
                    items = listOf(ImagePreviewItem(uri = snapshotUri)),
                ),
            fullscreen = true,
            pagingEnabled = false,
            onBack = ::goBack,
            onImageTap = { _, point ->
                val hit = findHitNode(tree, point)
                if (hit != null) {
                    vm.select(hit)
                    locateRequest = SnapshotNodeLocateRequest(hit)
                }
            },
            imageOverlay = { _, bounds ->
                GkSnapshotNodeOutline(
                    tree = tree,
                    selectedId = selectedId,
                    bounds = bounds,
                    pickedIds = pickedIds,
                )
            },
        )

        // Top: back + snapshot title + picked count
        Row(
            modifier =
                Modifier
                    .align(Alignment.TopStart)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GkIconButton(
                imageVector = GkIcons.ArrowBack,
                contentDescription = stringResource(Res.string.action_back),
                colors = IconButtonDefaults.iconButtonColors(contentColor = Color.White),
                onClick = ::goBack,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(Res.string.ai_pick_view_title),
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = getShowActivityId(snapshot.appId, snapshot.activityId) ?: snapshot.appId,
                    color = Color.White.copy(alpha = .75f),
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.MiddleEllipsis,
                )
            }
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = .45f),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        GkIcons.TouchApp,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text =
                            stringResource(
                                Res.string.ai_pick_view_selected_count,
                                pickedIds.size.toString(),
                            ),
                        color = Color.White,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
            Spacer(Modifier.width(4.dp))
        }

        // Bottom: picked nodes strip + actions + node tree sheet
        Column(
            modifier =
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding(),
        ) {
            if (pickedNodes.isNotEmpty()) {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    pickedNodes.values.forEach { node ->
                        PickedNodeChip(
                            node = node,
                            onRemove = { vm.togglePick(node.id) },
                        )
                    }
                }
            }
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AssistChip(
                    onClick = { treeVisible = !treeVisible },
                    label = {
                        Text(
                            stringResource(
                                if (treeVisible) Res.string.snapshot_node_hide_tree
                                else Res.string.snapshot_node_show_tree,
                            ),
                        )
                    },
                    leadingIcon = {
                        Icon(
                            GkIcons.NetworkNode,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                )
                Spacer(Modifier.weight(1f))
                TextButton(onClick = ::goBack) {
                    Text(stringResource(Res.string.action_cancel), color = Color.White)
                }
                Button(
                    onClick = ::finish,
                    enabled = pickedIds.isNotEmpty(),
                ) {
                    Text(stringResource(Res.string.ai_pick_view_done))
                }
            }
        }

        if (treeVisible) {
            Box(Modifier.fillMaxSize()) {
                GkSnapshotNodeTreeSheet(
                    visible = true,
                    state = Loadable.Ready(tree),
                    selectedId = selectedId,
                    onSelect = { id ->
                        vm.select(id)
                        locateRequest = SnapshotNodeLocateRequest(id)
                    },
                    onShowProperties = { id ->
                        // 在挑选页里长按行 = 选中并加入/移出
                        vm.select(id)
                        vm.togglePick(id)
                    },
                    locateRequest = locateRequest,
                    onHide = { treeVisible = false },
                    onRetry = vm::reload,
                    pickedIds = pickedIds,
                    onTogglePick = vm::togglePick,
                )
            }
        }
    }
}

@Composable
private fun PickedNodeChip(
    node: NodeInfo,
    onRemove: () -> Unit,
) {
    val label =
        remember(node) {
            buildString {
                append('#').append(node.id)
                node.attr.vid?.takeIf { it.isNotBlank() }?.let { append(' ').append(it) }
                node.attr.text?.takeIf { it.isNotBlank() }?.let { append(' ').append(it) }
                if (node.attr.text.isNullOrBlank()) {
                    node.attr.desc?.takeIf { it.isNotBlank() }?.let { append(' ').append(it) }
                }
            }
        }
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = Color.Black.copy(alpha = .55f),
        contentColor = Color.White,
    ) {
        Row(
            modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 200.dp),
            )
            Spacer(Modifier.width(2.dp))
            GkIconButton(
                imageVector = GkIcons.Close,
                contentDescription = stringResource(Res.string.ai_pick_view_remove),
                colors = IconButtonDefaults.iconButtonColors(contentColor = Color.White),
                modifier = Modifier.size(28.dp),
                onClick = onRemove,
            )
        }
    }
}

private fun snapshotImageUri(id: Long): String =
    li.gkd.app.snapshot.SnapshotStore.screenshotFile(id).absolutePath

/**
 * Maps a normalized tap point on the screenshot to the smallest view covering it.
 */
private fun findHitNode(tree: SnapshotNodeTree, point: Offset): Int? {
    val snapshot = tree.snapshot
    if (snapshot.screenWidth <= 0 || snapshot.screenHeight <= 0) return null
    // hit 已按面积从小到大排序，取第一个即命中的最小节点
    return tree.hit(point.x * snapshot.screenWidth, point.y * snapshot.screenHeight).firstOrNull()
}
