package li.gkd.app.ui.ai

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import li.gkd.app.model.ComplexSnapshot
import li.gkd.app.snapshot.SnapshotNodeTree
import li.gkd.app.snapshot.SnapshotStore
import li.gkd.app.ui.navigation.SnapshotNodePickerRoute
import li.gkd.app.ui.state.BaseViewModel
import li.gkd.app.util.JsonUtils
import li.gkd.app.resources.*
import li.gkd.db.Snapshot
import org.jetbrains.compose.resources.getString

data class SnapshotNodePickerState(
    val loading: Boolean = true,
    val snapshot: Snapshot? = null,
    val tree: SnapshotNodeTree? = null,
    val error: String? = null,
)

class SnapshotNodePickerViewModel(
    val route: SnapshotNodePickerRoute,
) : BaseViewModel() {
    val state: StateFlow<SnapshotNodePickerState>
        field = MutableStateFlow(SnapshotNodePickerState())

    /** Node currently highlighted in the preview; the tapped node is always selected too. */
    val selectedId: StateFlow<Int?>
        field = MutableStateFlow(null)

    /** Nodes the user wants to send to the AI; starts from earlier picks passed via the route. */
    val pickedIds: StateFlow<Set<Int>>
        field = MutableStateFlow(route.initialPickedNodeIds.toSet())

    private var loadJob: Job? = null

    init {
        reload()
    }

    fun reload() {
        loadJob?.cancel()
        loadJob = scope.launch {
            state.value = SnapshotNodePickerState(loading = true)
            try {
                val snapshot =
                    withContext(Dispatchers.IO) {
                        SnapshotStore.observeSnapshots().first().find { it.id == route.snapshotId }
                    }
                val complex = withContext(Dispatchers.IO) { loadComplexSnapshot(route.snapshotId) }
                if (complex == null || complex.nodes.isEmpty()) {
                    state.value =
                        SnapshotNodePickerState(
                            loading = false,
                            snapshot = snapshot,
                            error = getString(Res.string.ai_snapshot_empty),
                        )
                    return@launch
                }
                val tree = withContext(Dispatchers.Default) { SnapshotNodeTree(complex) }
                state.value =
                    SnapshotNodePickerState(
                        loading = false,
                        snapshot = snapshot,
                        tree = tree,
                    )
                val known = tree.nodes.keys
                pickedIds.value = pickedIds.value.filter { it in known }.toSet()
                selectedId.value = selectedId.value?.takeIf { it in known } ?: pickedIds.value.firstOrNull()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                state.value =
                    SnapshotNodePickerState(
                        loading = false,
                        error = e.message?.take(300) ?: e::class.simpleName.orEmpty(),
                    )
            }
        }
    }

    fun select(id: Int) {
        selectedId.value = id
    }

    fun togglePick(id: Int) {
        pickedIds.value =
            if (id in pickedIds.value) pickedIds.value - id else pickedIds.value + id
    }
}

private suspend fun loadComplexSnapshot(id: Long): ComplexSnapshot? =
    withContext(Dispatchers.IO) {
        val file = SnapshotStore.snapshotFile(id)
        if (!file.isFile) return@withContext null
        runCatching {
            JsonUtils.keepingNulls.decodeFromString<ComplexSnapshot>(file.readText())
        }.getOrNull()
    }
