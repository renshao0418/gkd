package li.gkd.app.ui.ai

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import li.gkd.app.ai.AiRuleClient
import li.gkd.app.ai.AiRuleConfig
import li.gkd.app.ai.AiRuleGeneration
import li.gkd.app.ai.AiRuleInput
import li.gkd.app.ai.AiRuleScope
import li.gkd.app.ai.AiScreenshot
import li.gkd.app.ai.AiSnapshotText
import li.gkd.app.ai.loadAiScreenshotFile
import li.gkd.app.ai.pickAiScreenshot
import li.gkd.app.app.AppInfoRepository
import li.gkd.app.model.ComplexSnapshot
import li.gkd.app.resources.*
import li.gkd.app.settings.SettingsRepository
import li.gkd.app.snapshot.SnapshotStore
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
        if (route.fromEditor && route.appId == null) AiRuleScope.Global else AiRuleScope.App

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

    private var snapshotListJob: Job? = null
    private var snapshotLoadJob: Job? = null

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
                if (snapshot.appId.isNotBlank()) appId.value = snapshot.appId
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

    fun setScope(value: AiRuleScope) {
        ruleScope.value = value
        generation.value = null
        errorMessage.value = null
    }

    fun setRequirement(value: String) {
        requirement.value = value
    }

    fun setAppId(value: String) {
        appId.value = value
        generation.value = null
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
                        currentRuleText = route.currentRuleText,
                    )
                generation.value = AiRuleClient.generate(config, input)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errorMessage.value = e.message?.take(400) ?: e::class.simpleName.orEmpty()
            } finally {
                loading.value = false
            }
        }
    }

    fun applyRule() {
        val result = generation.value ?: return
        val mainVm = MainViewModel.requireCurrent()
        val currentScope = ruleScope.value
        val targetAppId =
            if (currentScope == AiRuleScope.App) appId.value.trim()
            else if (route.appId == "") "" else null
        val editorRoute =
            UpsertRuleGroupRoute(
                subsId = route.subsId,
                groupKey = route.groupKey,
                appId = targetAppId,
                forward = route.forward,
                initialDraft = result.text,
            )
        if (route.fromEditor) {
            mainVm.navigator.popFromFirst { it is AiRuleAssistantRoute }
        }
        mainVm.navigator.navigate(editorRoute, replaced = !route.fromEditor)
    }
}
