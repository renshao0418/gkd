package li.gkd.app.ui.ai

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.LocalPlatformContext
import coil3.compose.rememberAsyncImagePainter
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.flow.StateFlow
import li.gkd.app.ai.AiRuleScope
import li.gkd.app.ai.AiValidationResult
import li.gkd.app.app.AppInfoRepository
import li.gkd.app.resources.*
import li.gkd.app.time.format
import li.gkd.app.ui.MainViewModel
import li.gkd.app.ui.component.GkIconButton
import li.gkd.app.ui.component.GkIcons
import li.gkd.app.ui.component.GkModalBottomSheet
import li.gkd.app.ui.component.GkOutlinedTextField
import li.gkd.app.ui.component.GkPageBottomSpace
import li.gkd.app.ui.component.GkScaffold
import li.gkd.app.ui.component.GkTopAppBar
import li.gkd.app.ui.navigation.AiRuleAssistantRoute
import li.gkd.app.ui.style.itemPadding
import li.gkd.app.ui.style.titleItemPadding
import org.jetbrains.compose.resources.stringResource

@Composable
fun AiRuleAssistantPage(route: AiRuleAssistantRoute) {
    val mainVm = MainViewModel.requireCurrent()
    val context = LocalPlatformContext.current
    val vm = viewModel { AiRuleAssistantViewModel(route) }
    val config by vm.configForm.collectAsStateWithLifecycle()
    val ruleScope by vm.ruleScope.collectAsStateWithLifecycle()
    val requirement by vm.requirement.collectAsStateWithLifecycle()
    val appId by vm.appId.collectAsStateWithLifecycle()
    val snapshotText by vm.snapshotText.collectAsStateWithLifecycle()
    val screenshot by vm.screenshot.collectAsStateWithLifecycle()
    val loading by vm.loading.collectAsStateWithLifecycle()
    val generation by vm.generation.collectAsStateWithLifecycle()
    val errorMessage by vm.errorMessage.collectAsStateWithLifecycle()
    val modelSheetVisible by vm.modelSheetVisible.collectAsStateWithLifecycle()
    val models by vm.models.collectAsStateWithLifecycle()
    val modelLoading by vm.modelLoading.collectAsStateWithLifecycle()
    val modelError by vm.modelError.collectAsStateWithLifecycle()
    val modelsLoaded by vm.modelsLoaded.collectAsStateWithLifecycle()
    val snapshotSheetVisible by vm.snapshotSheetVisible.collectAsStateWithLifecycle()
    val snapshots by vm.snapshots.collectAsStateWithLifecycle()
    val snapshotsLoading by vm.snapshotsLoading.collectAsStateWithLifecycle()
    val snapshotsError by vm.snapshotsError.collectAsStateWithLifecycle()
    val snapshotLoading by vm.snapshotLoading.collectAsStateWithLifecycle()
    val selectedSnapshot by vm.selectedSnapshot.collectAsStateWithLifecycle()
    val pickedNodes by vm.pickedNodes.collectAsStateWithLifecycle()
    val currentRuleText by vm.currentRuleText.collectAsStateWithLifecycle()
    val existingRuleSheetVisible by vm.existingRuleSheetVisible.collectAsStateWithLifecycle()
    val existingRules by vm.existingRules.collectAsStateWithLifecycle()
    val existingRulesLoading by vm.existingRulesLoading.collectAsStateWithLifecycle()
    val existingRulesError by vm.existingRulesError.collectAsStateWithLifecycle()
    val selectedExistingRule by vm.selectedExistingRule.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    val historySheetVisible by vm.historySheetVisible.collectAsStateWithLifecycle()
    val catalog by AppInfoRepository.state.collectAsStateWithLifecycle()
    val appNames =
        remember(catalog.snapshot) { catalog.snapshot?.apps.orEmpty().mapValues { it.value.name } }

    var configExpanded by remember { mutableStateOf(!config.isConfigured) }

    GkScaffold(
        topBar = {
            GkTopAppBar(
                title = { Text(stringResource(Res.string.ai_title)) },
                navigationIcon = {
                    GkIconButton(
                        GkIcons.ArrowBack,
                        contentDescription = stringResource(Res.string.action_back),
                        onClick = mainVm.navigator::pop,
                    )
                },
                actions = {
                    GkIconButton(
                        imageVector = GkIcons.History,
                        contentDescription = stringResource(Res.string.ai_history_title),
                        onClick = vm::openHistorySheet,
                    )
                },
            )
        },
    ) { padding ->
        Column(
            modifier =
                Modifier
                    .padding(padding)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
        ) {
            Text(
                text = stringResource(Res.string.ai_config_title),
                modifier = Modifier.titleItemPadding(),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            TextButton(
                onClick = { configExpanded = !configExpanded },
                modifier = Modifier.padding(horizontal = 16.dp),
            ) {
                Text(
                    stringResource(
                        if (configExpanded) Res.string.ai_config_collapse
                        else Res.string.ai_config_expand,
                    ),
                )
            }
            if (configExpanded) {
                Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                    Text(
                        text = stringResource(Res.string.ai_config_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    GkOutlinedTextField(
                        value = config.baseUrl,
                        onValueChange = vm::setBaseUrl,
                        label = { Text(stringResource(Res.string.ai_base_url)) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    GkOutlinedTextField(
                        value = config.apiKey,
                        onValueChange = vm::setApiKey,
                        label = { Text(stringResource(Res.string.ai_api_key)) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    GkOutlinedTextField(
                        value = config.model,
                        onValueChange = {},
                        label = { Text(stringResource(Res.string.ai_model)) },
                        placeholder = { Text(stringResource(Res.string.ai_select_model)) },
                        modifier = Modifier.fillMaxWidth().clickable { vm.openModelSheet() },
                        readOnly = true,
                        singleLine = true,
                        trailingIcon = {
                            GkIconButton(
                                GkIcons.KeyboardArrowRight,
                                contentDescription = stringResource(Res.string.ai_select_model),
                                onClick = { vm.openModelSheet() },
                            )
                        },
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    TextButton(onClick = { vm.openModelSheet(refresh = true) }) {
                        Text(stringResource(Res.string.ai_refresh_models))
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Row {
                        Button(onClick = vm::saveConfig) {
                            Text(stringResource(Res.string.ai_save_config))
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(Res.string.ai_privacy_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Text(
                text = stringResource(Res.string.ai_existing_rule_title),
                modifier = Modifier.titleItemPadding(),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                Text(
                    text = stringResource(Res.string.ai_existing_rule_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(
                        onClick = vm::openExistingRuleSheet,
                        enabled = !loading,
                    ) {
                        Icon(
                            GkIcons.Edit,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(Res.string.ai_pick_existing_rule))
                    }
                    val picked = selectedExistingRule
                    val pickedLabel =
                        when {
                            picked != null -> picked.displayName
                            route.fromEditor && !currentRuleText.isNullOrBlank() ->
                                stringResource(Res.string.ai_existing_rule_current)
                            else -> null
                        }
                    if (pickedLabel != null) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text =
                                stringResource(
                                    Res.string.ai_existing_rule_selected,
                                    pickedLabel,
                                ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                GkOutlinedTextField(
                    value = currentRuleText.orEmpty(),
                    onValueChange = vm::setCurrentRuleText,
                    label = { Text(stringResource(Res.string.ai_current_rule_label)) },
                    placeholder = {
                        Text(stringResource(Res.string.ai_current_rule_placeholder))
                    },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 4,
                    maxLines = 10,
                )
            }

            Text(
                text = stringResource(Res.string.ai_rule_request),
                modifier = Modifier.titleItemPadding(),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = ruleScope == AiRuleScope.App,
                        onClick = { vm.setScope(AiRuleScope.App) },
                        label = { Text(stringResource(Res.string.ai_scope_app)) },
                    )
                    FilterChip(
                        selected = ruleScope == AiRuleScope.Global,
                        onClick = { vm.setScope(AiRuleScope.Global) },
                        label = { Text(stringResource(Res.string.ai_scope_global)) },
                    )
                }
                if (ruleScope == AiRuleScope.App) {
                    Spacer(modifier = Modifier.height(8.dp))
                    GkOutlinedTextField(
                        value = appId,
                        onValueChange = vm::setAppId,
                        label = { Text(stringResource(Res.string.ai_app_id)) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                GkOutlinedTextField(
                    value = requirement,
                    onValueChange = vm::setRequirement,
                    label = { Text(stringResource(Res.string.ai_requirement)) },
                    placeholder = { Text(stringResource(Res.string.ai_requirement_placeholder)) },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(Res.string.ai_input_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(
                        onClick = vm::pickScreenshot,
                        enabled = !loading,
                    ) {
                        Icon(
                            GkIcons.AddPhotoAlternate,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(Res.string.ai_pick_screenshot))
                    }
                    val shot = screenshot
                    if (shot != null) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "${shot.fileName} (${shot.sizeBytes / 1024} KB)",
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        GkIconButton(
                            GkIcons.Close,
                            contentDescription = stringResource(Res.string.ai_remove_screenshot),
                            onClick = vm::clearScreenshot,
                        )
                    }
                }
                val shot = screenshot
                if (shot != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Image(
                        painter =
                            rememberAsyncImagePainter(
                                model =
                                    ImageRequest
                                        .Builder(context)
                                        .data(shot.dataUrl)
                                        .memoryCachePolicy(CachePolicy.DISABLED)
                                        .diskCachePolicy(CachePolicy.DISABLED)
                                        .build(),
                            ),
                        contentDescription = shot.fileName,
                        contentScale = ContentScale.Fit,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .height(160.dp)
                                .background(MaterialTheme.colorScheme.surfaceContainer),
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(Res.string.ai_snapshot_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(
                        onClick = vm::openSnapshotSheet,
                        enabled = !loading && !snapshotLoading,
                    ) {
                        if (snapshotLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Icon(
                                GkIcons.History,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            if (snapshotLoading) {
                                stringResource(Res.string.ai_snapshot_loading)
                            } else {
                                stringResource(Res.string.ai_pick_snapshot)
                            },
                        )
                    }
                    val picked = selectedSnapshot
                    if (picked != null) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text =
                                stringResource(
                                    Res.string.ai_snapshot_loaded,
                                    (appNames[picked.appId] ?: picked.appId) +
                                        " · " +
                                        picked.id.format("HH:mm:ss"),
                                ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                if (selectedSnapshot != null) {
                    Spacer(modifier = Modifier.height(4.dp))
                    OutlinedButton(
                        onClick = {
                            selectedSnapshot?.let(vm::openNodePicker)
                        },
                        enabled = !loading && !snapshotLoading,
                    ) {
                        Icon(
                            GkIcons.FrameInspect,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(Res.string.ai_snapshot_pick_view))
                    }
                    val pickedList = pickedNodes.values.toList()
                    if (pickedList.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text =
                                stringResource(
                                    Res.string.ai_snapshot_picked_views,
                                    pickedList.size.toString(),
                                    pickedList.joinToString("  ") { node ->
                                        buildString {
                                            append('#').append(node.id)
                                            node.attr.vid?.takeIf { it.isNotBlank() }?.let {
                                                append(' ').append(it)
                                            }
                                            node.attr.text?.takeIf { it.isNotBlank() }?.let {
                                                append(' ').append(it)
                                            }
                                            if (
                                                node.attr.text.isNullOrBlank() &&
                                                    !node.attr.desc.isNullOrBlank()
                                            ) {
                                                append(' ').append(node.attr.desc)
                                            }
                                        }
                                    },
                                ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                GkOutlinedTextField(
                    value = snapshotText,
                    onValueChange = vm::setSnapshotText,
                    label = { Text(stringResource(Res.string.ai_snapshot)) },
                    placeholder = { Text(stringResource(Res.string.ai_snapshot_placeholder)) },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 4,
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Button(
                        onClick = vm::generate,
                        enabled =
                            !loading &&
                                !snapshotLoading &&
                                config.isConfigured &&
                                (requirement.isNotBlank() || snapshotText.isNotBlank() || screenshot != null) &&
                                (ruleScope != AiRuleScope.App || appId.isNotBlank()),
                    ) {
                        Text(stringResource(Res.string.ai_generate))
                    }
                    if (loading) {
                        Spacer(modifier = Modifier.width(12.dp))
                        CircularProgressIndicator(modifier = Modifier.height(24.dp).width(24.dp))
                    }
                }
                ThinkingProcessSection(thinkingFlow = vm.thinking, loading = loading)
            }

            if (errorMessage != null) {
                Spacer(modifier = Modifier.height(12.dp))
                Card(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                ) {
                    Column(modifier = Modifier.itemPadding()) {
                        Text(
                            text = stringResource(Res.string.ai_error_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                        Text(
                            text = errorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        TextButton(onClick = vm::dismissError) {
                            Text(stringResource(Res.string.dialog_close))
                        }
                    }
                }
            }

            if (generation != null) {
                val result = generation ?: return@Column
                Spacer(modifier = Modifier.height(12.dp))
                Card(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                ) {
                    Column(modifier = Modifier.itemPadding()) {
                        val valid = result.validation is AiValidationResult.Valid
                        Text(
                            text =
                                stringResource(
                                    if (valid) Res.string.ai_result_valid
                                    else Res.string.ai_result_invalid,
                                ) +
                                    if (result.repaired) " · ${stringResource(Res.string.ai_result_repaired)}"
                                    else "",
                            style = MaterialTheme.typography.titleSmall,
                            color =
                                if (valid) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.error,
                        )
                        if (result.validation is AiValidationResult.Invalid) {
                            Text(
                                text = result.validation.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        SelectionContainer {
                            Text(
                                text = result.text,
                                fontFamily = FontFamily.Monospace,
                                style = MaterialTheme.typography.bodySmall,
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .background(MaterialTheme.colorScheme.surfaceContainer)
                                        .padding(8.dp),
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(Res.string.ai_apply_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(onClick = vm::applyRule) {
                            Text(stringResource(Res.string.ai_apply))
                        }
                    }
                }
            }
            GkPageBottomSpace()
        }
    }

    if (modelSheetVisible) {
        AiModelSheet(
            models = models,
            selected = config.model,
            loading = modelLoading,
            error = modelError,
            loaded = modelsLoaded,
            onSelect = vm::selectModel,
            onRefresh = { vm.openModelSheet(refresh = true) },
            onDismiss = vm::closeModelSheet,
        )
    }

    if (snapshotSheetVisible) {
        AiSnapshotPickerSheet(
            snapshots = snapshots,
            appNames = appNames,
            loading = snapshotsLoading,
            error = snapshotsError,
            onRefresh = vm::refreshSnapshots,
            onSelect = vm::selectSnapshot,
            onPickView = vm::openNodePicker,
            onDismiss = vm::closeSnapshotSheet,
        )
    }

    if (existingRuleSheetVisible) {
        AiExistingRulePickerSheet(
            rules = existingRules,
            loading = existingRulesLoading,
            error = existingRulesError,
            onRefresh = vm::refreshExistingRules,
            onSelect = vm::selectExistingRule,
            onDismiss = vm::closeExistingRuleSheet,
        )
    }

    if (historySheetVisible) {
        AiRuleHistorySheet(
            items = history,
            onSelect = vm::restoreHistoryItem,
            onDelete = vm::deleteHistoryItem,
            onDismiss = vm::closeHistorySheet,
        )
    }
}

@Composable
private fun ThinkingProcessSection(
    thinkingFlow: StateFlow<String>,
    loading: Boolean,
) {
    // 单独订阅思考状态，流式刷新时只重组这一块
    val thinking by thinkingFlow.collectAsStateWithLifecycle()
    if (thinking.isBlank() && !loading) return
    Spacer(modifier = Modifier.height(12.dp))
    ThinkingProcessCard(thinking = thinking, loading = loading)
}

@Composable
private fun ThinkingProcessCard(
    thinking: String,
    loading: Boolean,
) {
    // 流式输出时展开，生成结束后自动折叠
    var expanded by remember { mutableStateOf(loading) }
    LaunchedEffect(loading) { expanded = loading }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.itemPadding()) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    GkIcons.Memory,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(Res.string.ai_thinking_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                if (loading) {
                    Spacer(modifier = Modifier.width(8.dp))
                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(Res.string.ai_thinking_streaming),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                Icon(
                    imageVector = if (expanded) GkIcons.ExpandLess else GkIcons.ExpandMore,
                    contentDescription =
                        stringResource(
                            if (expanded) Res.string.ai_thinking_collapse
                            else Res.string.ai_thinking_expand,
                        ),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp),
                )
            }
            if (expanded) {
                Spacer(modifier = Modifier.height(8.dp))
                val scrollState = rememberScrollState()
                LaunchedEffect(thinking) { scrollState.scrollTo(scrollState.maxValue) }
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = 240.dp)
                            .background(
                                MaterialTheme.colorScheme.surfaceContainer,
                                MaterialTheme.shapes.small,
                            )
                            .verticalScroll(scrollState)
                            .padding(8.dp),
                ) {
                    Text(
                        text =
                            thinking.ifBlank {
                                stringResource(Res.string.ai_thinking_waiting)
                            },
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun AiModelSheet(
    models: List<String>,
    selected: String,
    loading: Boolean,
    error: String?,
    loaded: Boolean,
    onSelect: (String) -> Unit,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val filtered =
        remember(models, query) {
            val q = query.trim()
            if (q.isEmpty()) models else models.filter { it.contains(q, ignoreCase = true) }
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
                GkIcons.NetworkNode,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = stringResource(Res.string.ai_select_model),
                style = MaterialTheme.typography.titleLarge,
            )
            Spacer(modifier = Modifier.weight(1f))
            if (loaded) {
                Text(
                    text = models.size.toString(),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        GkOutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text(stringResource(Res.string.ai_search_model)) },
            leadingIcon = {
                Icon(Icons.Default.Search, contentDescription = null)
            },
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
            singleLine = true,
        )
        Spacer(modifier = Modifier.height(8.dp))
        when {
            loading -> {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(stringResource(Res.string.ai_models_loading))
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
                        Text(stringResource(Res.string.ai_refresh_models))
                    }
                }
            }
            filtered.isEmpty() -> {
                Text(
                    text = stringResource(Res.string.ai_no_models),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                )
            }
            else -> {
                LazyColumn(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = 460.dp),
                ) {
                    items(filtered, key = { it }) { model ->
                        val isSelected = model == selected
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelect(model) }
                                    .background(
                                        if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                        else Color.Transparent,
                                    )
                                    .padding(horizontal = 20.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                GkIcons.NetworkNode,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                                tint =
                                    if (isSelected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = model,
                                style = MaterialTheme.typography.bodyLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (isSelected) {
                                Icon(
                                    GkIcons.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
        GkPageBottomSpace()
    }
}
