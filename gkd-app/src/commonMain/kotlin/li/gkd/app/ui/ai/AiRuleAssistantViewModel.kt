package li.gkd.app.ui.ai

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import li.gkd.app.ai.AiRuleClient
import li.gkd.app.ai.AiRuleConfig
import li.gkd.app.ai.AiRuleGeneration
import li.gkd.app.ai.AiRuleHistoryFiles
import li.gkd.app.ai.AiRuleHistoryItem
import li.gkd.app.ai.mergeAiRuleHistory
import li.gkd.app.ai.AiRuleInput
import li.gkd.app.ai.AiRuleScope
import li.gkd.app.ai.AiScreenshot
import li.gkd.app.ai.AiSnapshotText
import li.gkd.app.ai.AiValidationResult
import li.gkd.app.ai.loadAiScreenshotFile
import li.gkd.app.ai.pickAiScreenshot
import li.gkd.app.app.AppInfoRepository
import li.gkd.app.model.ComplexSnapshot
import li.gkd.app.model.NodeInfo
import li.gkd.app.resources.*
import li.gkd.app.settings.SettingsRepository
import li.gkd.app.snapshot.SnapshotNodeTree
import li.gkd.app.snapshot.SnapshotStore
import li.gkd.app.ui.navigation.SnapshotNodePickerRoute
import li.gkd.app.ui.navigation.SnapshotPreviewRoute
import li.gkd.app.subscription.RawSubscription
import li.gkd.app.subscription.SubscriptionRepository
import li.gkd.app.time.format
import li.gkd.app.ui.MainViewModel
import li.gkd.app.ui.navigation.AiRuleAssistantRoute
import li.gkd.app.ui.navigation.UpsertRuleGroupRoute
import li.gkd.app.ui.state.BaseViewModel
import li.gkd.app.util.JsonUtils
import li.gkd.app.util.ToastUtils
import li.gkd.db.Snapshot
import org.jetbrains.compose.resources.getString

class AiRuleAssistantViewModel(
    val route: AiRuleAssistantRoute,
) : BaseViewModel() {
    private val initialConfig = SettingsRepository.aiRuleConfig.value
    private val initialScope =
        if (route.appId == null && (route.fromEditor || route.groupKey != null)) {
            AiRuleScope.Global
        } else {
            AiRuleScope.App
        }

    val configForm: StateFlow<AiRuleConfig>
        field = MutableStateFlow(initialConfig)

    val ruleScope: StateFlow<AiRuleScope>
        field = MutableStateFlow(initialScope)

    val requirement: StateFlow<String>
        field = MutableStateFlow("")

    val appId: StateFlow<String>
        field = MutableStateFlow(route.appId.orEmpty())

    val snapshotText: StateFlow<String>
        field = MutableStateFlow("")

    val screenshot: StateFlow<AiScreenshot?>
        field = MutableStateFlow(null)

    val loading: StateFlow<Boolean>
        field = MutableStateFlow(false)

    val generation: StateFlow<AiRuleGeneration?>
        field = MutableStateFlow(null)

    val errorMessage: StateFlow<String?>
        field = MutableStateFlow(null)

    val models: StateFlow<List<String>>
        field = MutableStateFlow(emptyList())

    val modelsLoaded: StateFlow<Boolean>
        field = MutableStateFlow(false)

    val modelLoading: StateFlow<Boolean>
        field = MutableStateFlow(false)

    val modelError: StateFlow<String?>
        field = MutableStateFlow(null)

    val modelSheetVisible: StateFlow<Boolean>
        field = MutableStateFlow(false)

    val snapshotSheetVisible: StateFlow<Boolean>
        field = MutableStateFlow(false)

    val snapshots: StateFlow<List<Snapshot>>
        field = MutableStateFlow(emptyList())

    val snapshotsLoading: StateFlow<Boolean>
        field = MutableStateFlow(false)

    val snapshotsError: StateFlow<String?>
        field = MutableStateFlow(null)

    val snapshotLoading: StateFlow<Boolean>
        field = MutableStateFlow(false)

    val selectedSnapshot: StateFlow<Snapshot?>
        field = MutableStateFlow(null)

    /** Every snapshot the user picked nodes from; `selectedSnapshot` is the latest one. */
    val pickedSnapshots: StateFlow<List<Snapshot>>
        field = MutableStateFlow(emptyList())

    /** Nodes the user explicitly picked in the snapshot node picker (id -> node). */
    val pickedNodes: StateFlow<Map<Int, NodeInfo>>
        field = MutableStateFlow(emptyMap())

    /** Thinking process streamed by the model for the current/last generation. */
    val thinking: StateFlow<String>
        field = MutableStateFlow("")

    val historySheetVisible: StateFlow<Boolean>
        field = MutableStateFlow(false)

    val history: StateFlow<List<AiRuleHistoryItem>>
        get() = SettingsRepository.aiRuleHistory

    private var snapshotCache: Pair<Long, ComplexSnapshot>? = null
    private var snapshotComplexJob: Job? = null

    private suspend fun loadSnapshotRecord(id: Long): Snapshot? =
        withContext(Dispatchers.IO) {
            SnapshotStore.observeSnapshots().first().find { it.id == id }
        }

    private suspend fun decodeSnapshot(id: Long): ComplexSnapshot? =
        withContext(Dispatchers.IO) {
            val file = SnapshotStore.snapshotFile(id)
            if (!file.isFile) return@withContext null
            runCatching { JsonUtils.keepingNulls.decodeFromString<ComplexSnapshot>(file.readText()) }
                .getOrNull()
        }

    val currentRuleText: StateFlow<String?>
        field = MutableStateFlow(route.currentRuleText)

    val existingRuleSheetVisible: StateFlow<Boolean>
        field = MutableStateFlow(false)

    val existingRules: StateFlow<List<AiExistingRule>>
        field = MutableStateFlow(emptyList())

    val existingRulesLoading: StateFlow<Boolean>
        field = MutableStateFlow(false)

    val existingRulesError: StateFlow<String?>
        field = MutableStateFlow(null)

    val selectedExistingRule: StateFlow<AiExistingRule?>
        field = MutableStateFlow(null)

    init {
        scope.launch {
            SnapshotNodePicking.pendingResult.collect { result ->
                if (result != null) {
                    SnapshotNodePicking.consume()
                    applyPickedNodes(result)
                }
            }
        }
    }

    private var snapshotListJob: Job? = null
    private var snapshotLoadJob: Job? = null
    private var existingRulesJob: Job? = null



    fun setBaseUrl(value: String) {
        configForm.value = configForm.value.copy(baseUrl = value)
    }

    fun setApiKey(value: String) {
        configForm.value = configForm.value.copy(apiKey = value)
    }

    fun setModel(value: String) {
        configForm.value = configForm.value.copy(model = value)
    }

    fun saveConfig() {
        scope.launch {
            persistConfig()
            ToastUtils.show(getString(Res.string.ai_config_saved))
        }
    }

    private suspend fun persistConfig() {
        val config = configForm.value.copy(
            baseUrl = configForm.value.baseUrl.trim().ifBlank { AiRuleConfig.DEFAULT_BASE_URL },
            apiKey = configForm.value.apiKey.trim(),
            model = configForm.value.model.trim().ifBlank { AiRuleConfig.DEFAULT_MODEL },
        )
        configForm.value = config
        SettingsRepository.saveAiRuleConfig(config)
    }

    fun openModelSheet(refresh: Boolean = false) {
        modelSheetVisible.value = true
        if (modelsLoaded.value && !refresh) return
        if (modelLoading.value) return
        scope.launch {
            modelLoading.value = true
            modelError.value = null
            try {
                models.value = AiRuleClient.fetchModels(configForm.value)
                modelsLoaded.value = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                modelError.value = e.message?.take(300) ?: e::class.simpleName.orEmpty()
            } finally {
                modelLoading.value = false
            }
        }
    }

    fun closeModelSheet() {
        modelSheetVisible.value = false
    }

    fun selectModel(value: String) {
        setModel(value)
        closeModelSheet()
        scope.launch {
            persistConfig()
            ToastUtils.show(getString(Res.string.ai_config_saved))
        }
    }

    fun openSnapshotSheet() {
        snapshotSheetVisible.value = true
        loadSnapshots()
    }

    fun closeSnapshotSheet() {
        snapshotSheetVisible.value = false
    }

    fun refreshSnapshots() {
        loadSnapshots()
    }

    private fun loadSnapshots() {
        snapshotListJob?.cancel()
        snapshotListJob = scope.launch {
            snapshotsLoading.value = true
            snapshotsError.value = null
            try {
                snapshots.value = SnapshotStore.observeSnapshots().first()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                snapshotsError.value = e.message?.take(300) ?: e::class.simpleName.orEmpty()
            } finally {
                snapshotsLoading.value = false
            }
        }
    }

    fun selectSnapshot(snapshot: Snapshot) {
        closeSnapshotSheet()
        snapshotLoadJob?.cancel()
        snapshotLoadJob = scope.launch {
            snapshotLoading.value = true
            errorMessage.value = null
            try {
                val snapshotFile = SnapshotStore.snapshotFile(snapshot.id)
                val raw =
                    withContext(Dispatchers.IO) {
                        if (!snapshotFile.isFile) return@withContext null
                        snapshotFile.readText()
                    }
                if (raw == null) {
                    errorMessage.value =
                        getString(Res.string.ai_snapshot_read_failed) +
                            ": " +
                            snapshot.id.format("yyyy-MM-dd HH:mm:ss")
                    return@launch
                }
                val complex =
                    withContext(Dispatchers.Default) {
                        JsonUtils.keepingNulls.decodeFromString<ComplexSnapshot>(raw)
                    }
                val nodeText = withContext(Dispatchers.Default) { AiSnapshotText.build(complex) }
                if (nodeText.isBlank()) {
                    errorMessage.value = getString(Res.string.ai_snapshot_empty)
                    return@launch
                }
                val screenshotFile = SnapshotStore.screenshotFile(snapshot.id)
                val image =
                    loadAiScreenshotFile(
                        path = screenshotFile.absolutePath,
                        fileName = "snapshot-${snapshot.id.format("MMdd-HHmmss")}.webp",
                    )
                snapshotText.value = nodeText
                screenshot.value = image
                selectedSnapshot.value = snapshot
                snapshotCache = snapshot.id to complex
                pickedSnapshots.value =
                    (pickedSnapshots.value.filterNot { it.id == snapshot.id } + snapshot)
                pickedNodes.value = emptyMap()
                if (
                    snapshot.appId.isNotBlank() &&
                        selectedExistingRule.value == null &&
                        route.groupKey == null
                ) {
                    appId.value = snapshot.appId
                }
                generation.value = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errorMessage.value =
                    getString(Res.string.ai_snapshot_read_failed) +
                        ": " +
                        (e.message?.take(300) ?: e::class.simpleName.orEmpty())
            } finally {
                snapshotLoading.value = false
            }
        }
    }

    /**
     * Opens the snapshot node preview so the user can tap a view in the screenshot and pick it
     * for the AI rule request.
     */
    fun openNodePicker(snapshot: Snapshot) {
        val mainVm = MainViewModel.requireCurrent()
        val existingIds = pickedSnapshots.value.map { it.id }
        val existingNodeIds = pickedNodes.value.keys.toList()
        SnapshotNodePicking.clear()
        closeSnapshotSheet()
        mainVm.navigator.navigate(
            SnapshotNodePickerRoute(
                snapshotId = snapshot.id,
                existingSnapshotIds = existingIds,
                // 同一个快照时回显上次已选；不同快照则从头挑选
                initialPickedNodeIds =
                    if (snapshot.id == selectedSnapshot.value?.id) existingNodeIds else emptyList(),
            ),
        )
    }

    /**
     * Returns from the node picker with the nodes the user selected in the preview, and fills
     * the AI form with them.
     */
    fun applyPickedNodes(result: SnapshotNodePickResult) {
        snapshotComplexJob?.cancel()
        snapshotComplexJob = scope.launch {
            snapshotLoading.value = true
            errorMessage.value = null
            try {
                val snapshotId = result.snapshotId
                val snapshot = loadSnapshotRecord(snapshotId)
                val complex = decodeSnapshot(snapshotId)
                if (complex == null || complex.nodes.isEmpty()) {
                    errorMessage.value = getString(Res.string.ai_snapshot_empty)
                    return@launch
                }
                val tree = withContext(Dispatchers.Default) { SnapshotNodeTree(complex) }
                snapshotCache = snapshotId to complex
                val picked = result.pickedNodeIds.filter { it in tree.nodes }.toSet()
                snapshotText.value =
                    withContext(Dispatchers.Default) {
                        AiSnapshotText.build(complex, includeOnlyIds = picked)
                    }
                pickedNodes.value =
                    if (picked.isEmpty()) emptyMap() else tree.nodes.filterKeys { it in picked }
                if (snapshot != null) {
                    selectedSnapshot.value = snapshot
                    pickedSnapshots.value =
                        (pickedSnapshots.value.filterNot { it.id == snapshot.id } + snapshot)
                    val screenshotFile = SnapshotStore.screenshotFile(snapshot.id)
                    screenshot.value =
                        loadAiScreenshotFile(
                            path = screenshotFile.absolutePath,
                            fileName = "snapshot-${snapshot.id.format("MMdd-HHmmss")}.webp",
                        )
                }
                if (
                    snapshot != null &&
                        snapshot.appId.isNotBlank() &&
                        selectedExistingRule.value == null &&
                        route.groupKey == null
                ) {
                    appId.value = snapshot.appId
                }
                generation.value = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errorMessage.value =
                    getString(Res.string.ai_snapshot_read_failed) +
                        ": " +
                        (e.message?.take(300) ?: e::class.simpleName.orEmpty())
            } finally {
                snapshotLoading.value = false
            }
        }
    }

    fun openExistingRuleSheet() {
        existingRuleSheetVisible.value = true
        loadExistingRules()
    }

    fun closeExistingRuleSheet() {
        existingRuleSheetVisible.value = false
    }

    fun refreshExistingRules() {
        loadExistingRules()
    }

    private fun loadExistingRules() {
        existingRulesJob?.cancel()
        existingRulesJob = scope.launch {
            existingRulesLoading.value = true
            existingRulesError.value = null
            try {
                val snapshot = SubscriptionRepository.awaitSnapshot()
                val appNames =
                    AppInfoRepository.snapshot?.apps.orEmpty().mapValues { it.value.name }
                existingRules.value = buildAiExistingRules(snapshot, appNames)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                existingRulesError.value =
                    e.message?.take(300) ?: e::class.simpleName.orEmpty()
            } finally {
                existingRulesLoading.value = false
            }
        }
    }

    fun selectExistingRule(rule: AiExistingRule) {
        closeExistingRuleSheet()
        scope.launch {
            try {
                val snapshot = SubscriptionRepository.awaitSnapshot()
                val subscription = snapshot.subscriptions[rule.subsId]
                val group: RawSubscription.RawGroupProps? =
                    if (subscription == null) {
                        null
                    } else if (rule.appId == null) {
                        subscription.globalGroups.find { it.key == rule.groupKey }
                    } else {
                        subscription.apps
                            .find { it.id == rule.appId }
                            ?.groups
                            ?.find { it.key == rule.groupKey }
                    }
                if (group == null) {
                    errorMessage.value = getString(Res.string.ai_existing_rule_missing)
                    return@launch
                }
                currentRuleText.value = withContext(Dispatchers.Default) { group.cacheStr }
                selectedExistingRule.value = rule
                ruleScope.value = if (rule.isGlobal) AiRuleScope.Global else AiRuleScope.App
                appId.value = rule.appId.orEmpty()
                generation.value = null
                errorMessage.value = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errorMessage.value =
                    getString(Res.string.ai_existing_rule_load_failed) +
                        ": " +
                        (e.message?.take(300) ?: e::class.simpleName.orEmpty())
            }
        }
    }

    fun setCurrentRuleText(value: String) {
        currentRuleText.value = value
        generation.value = null
        errorMessage.value = null
    }

    fun setScope(value: AiRuleScope) {
        ruleScope.value = value
        generation.value = null
        errorMessage.value = null
        val picked = selectedExistingRule.value
        if (picked != null && (value == AiRuleScope.Global) != picked.isGlobal) {
            selectedExistingRule.value = null
        }
    }

    fun setRequirement(value: String) {
        requirement.value = value
    }

    fun setAppId(value: String) {
        appId.value = value
        generation.value = null
        val picked = selectedExistingRule.value
        if (picked != null && picked.appId != null && value.trim() != picked.appId) {
            selectedExistingRule.value = null
        }
    }

    fun setSnapshotText(value: String) {
        snapshotText.value = value
    }

    fun pickScreenshot() {
        if (loading.value) return
        scope.launch {
            try {
                screenshot.value = pickAiScreenshot()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errorMessage.value = e.message?.take(400) ?: e::class.simpleName.orEmpty()
            }
        }
    }

    fun clearScreenshot() {
        screenshot.value = null
    }

    fun dismissError() {
        errorMessage.value = null
    }

    fun generate() {
        if (loading.value) return
        scope.launch {
            loading.value = true
            errorMessage.value = null
            generation.value = null
            thinking.value = ""
            val reasoningBuffer = StringBuilder()
            try {
                val config = configForm.value
                if (!config.isConfigured) {
                    errorMessage.value = getString(Res.string.ai_not_configured)
                    return@launch
                }
                val requirementText = requirement.value.trim()
                val snapshot = snapshotText.value.trim()
                val image = screenshot.value
                if (requirementText.isEmpty() && snapshot.isEmpty() && image == null) {
                    errorMessage.value = getString(Res.string.ai_input_required)
                    return@launch
                }
                val currentScope = ruleScope.value
                val targetAppId = appId.value.trim().takeIf { it.isNotEmpty() }
                if (currentScope == AiRuleScope.App && targetAppId == null) {
                    errorMessage.value = getString(Res.string.ai_app_id_required)
                    return@launch
                }
                val input =
                    AiRuleInput(
                        requirement = requirementText,
                        scope = currentScope,
                        appId = targetAppId,
                        appName = targetAppId?.let { AppInfoRepository.snapshot?.apps?.get(it)?.name },
                        snapshotText = snapshot,
                        screenshotDataUrl = image?.dataUrl,
                        currentRuleText = currentRuleText.value?.takeIf { it.isNotBlank() },
                    )
                val pickedRule = selectedExistingRule.value
                val result =
                    AiRuleClient.generate(
                        config = config,
                        input = input,
                        onReasoningDelta = { delta ->
                            reasoningBuffer.append(delta)
                            thinking.value = reasoningBuffer.toString()
                        },
                    )
                thinking.value = reasoningBuffer.toString()
                generation.value = result
                recordHistory(
                    id = System.currentTimeMillis(),
                    requirement = requirementText,
                    scope = currentScope,
                    appId = targetAppId.orEmpty(),
                    currentRuleText = input.currentRuleText,
                    snapshotText = snapshot,
                    snapshotId = selectedSnapshot.value?.id,
                    screenshot = image,
                    pickedRule = pickedRule,
                    result = result,
                    reasoning = reasoningBuffer.toString(),
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errorMessage.value = e.message?.take(400) ?: e::class.simpleName.orEmpty()
            } finally {
                loading.value = false
            }
        }
    }

    private suspend fun recordHistory(
        id: Long,
        requirement: String,
        scope: AiRuleScope,
        appId: String,
        currentRuleText: String?,
        snapshotText: String,
        snapshotId: Long?,
        screenshot: AiScreenshot?,
        pickedRule: AiExistingRule?,
        result: AiRuleGeneration,
        reasoning: String,
    ) {
        try {
            val (screenshotFile, screenshotName) =
                AiRuleHistoryFiles.saveScreenshot(id, screenshot)
            val item =
                AiRuleHistoryItem(
                    id = id,
                    requirement = requirement,
                    scope = scope.name,
                    appId = appId,
                    currentRuleText = currentRuleText,
                    snapshotText = snapshotText,
                    snapshotId = snapshotId,
                    screenshotFile = screenshotFile,
                    screenshotName = screenshotName,
                    ruleText = result.text,
                    valid = result.validation is AiValidationResult.Valid,
                    validationMessage =
                        (result.validation as? AiValidationResult.Invalid)?.message,
                    repaired = result.repaired,
                    reasoning = reasoning.take(MAX_HISTORY_REASONING_CHARS),
                    existingRuleSubsId = pickedRule?.subsId,
                    existingRuleGroupKey = pickedRule?.groupKey,
                    existingRuleAppId = pickedRule?.appId,
                )
            val (kept, dropped) =
                mergeAiRuleHistory(SettingsRepository.aiRuleHistory.value, item)
            SettingsRepository.saveAiRuleHistory(kept)
            dropped.forEach { old ->
                AiRuleHistoryFiles.deleteScreenshot(old.screenshotFile)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // 历史记录只是辅助功能，写入失败不影响本次生成结果
        }
    }

    fun openHistorySheet() {
        historySheetVisible.value = true
    }

    fun closeHistorySheet() {
        historySheetVisible.value = false
    }

    fun deleteHistoryItem(item: AiRuleHistoryItem) {
        scope.launch {
            runCatching {
                SettingsRepository.saveAiRuleHistory(
                    SettingsRepository.aiRuleHistory.value.filterNot { it.id == item.id },
                )
                AiRuleHistoryFiles.deleteScreenshot(item.screenshotFile)
            }
        }
    }

    /** Restores the inputs and result of one history record into the assistant form. */
    fun restoreHistoryItem(item: AiRuleHistoryItem) {
        closeHistorySheet()
        requirement.value = item.requirement
        ruleScope.value =
            runCatching { AiRuleScope.valueOf(item.scope) }.getOrDefault(AiRuleScope.App)
        appId.value = item.appId
        snapshotText.value = item.snapshotText
        currentRuleText.value = item.currentRuleText
        selectedExistingRule.value = null
        pickedNodes.value = emptyMap()
        thinking.value = item.reasoning
        errorMessage.value = null
        generation.value =
            AiRuleGeneration(
                text = item.ruleText,
                validation =
                    if (item.valid) {
                        AiValidationResult.Valid
                    } else {
                        AiValidationResult.Invalid(item.validationMessage.orEmpty())
                    },
                repaired = item.repaired,
                reasoning = item.reasoning,
            )
        scope.launch {
            screenshot.value = AiRuleHistoryFiles.loadScreenshot(item)
            val snapshot =
                item.snapshotId?.let { snapshotId ->
                    runCatching { loadSnapshotRecord(snapshotId) }.getOrNull()
                }
            selectedSnapshot.value = snapshot
            pickedSnapshots.value = listOfNotNull(snapshot)
            if (item.existingRuleSubsId != null) {
                val restoredRule =
                    runCatching {
                            val subscriptionSnapshot = SubscriptionRepository.awaitSnapshot()
                            val appNames =
                                AppInfoRepository.snapshot?.apps.orEmpty().mapValues {
                                    it.value.name
                                }
                            buildAiExistingRules(subscriptionSnapshot, appNames).firstOrNull {
                                it.subsId == item.existingRuleSubsId &&
                                    it.groupKey == item.existingRuleGroupKey &&
                                    it.appId == item.existingRuleAppId
                            }
                        }
                        .getOrNull()
                if (restoredRule != null) selectedExistingRule.value = restoredRule
            }
            ToastUtils.show(getString(Res.string.ai_history_restored))
        }
    }

    fun applyRule() {
        val result = generation.value ?: return
        val mainVm = MainViewModel.requireCurrent()
        val pickedRule = selectedExistingRule.value
        val editorRoute =
            if (pickedRule != null) {
                UpsertRuleGroupRoute(
                    subsId = pickedRule.subsId,
                    groupKey = pickedRule.groupKey,
                    appId = pickedRule.appId,
                    forward = route.forward,
                    initialDraft = result.text,
                )
            } else {
                val currentScope = ruleScope.value
                val targetAppId =
                    if (currentScope == AiRuleScope.App) appId.value.trim()
                    else if (route.appId == "") "" else null
                UpsertRuleGroupRoute(
                    subsId = route.subsId,
                    groupKey = route.groupKey,
                    appId = targetAppId,
                    forward = route.forward,
                    initialDraft = result.text,
                )
            }
        if (route.fromEditor) {
            mainVm.navigator.popFromFirst { it is AiRuleAssistantRoute }
        }
        mainVm.navigator.navigate(editorRoute, replaced = !route.fromEditor)
    }

    private companion object {
        const val MAX_HISTORY_REASONING_CHARS = 20_000
    }
}
