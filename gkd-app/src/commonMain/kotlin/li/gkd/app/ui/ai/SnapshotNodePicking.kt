package li.gkd.app.ui.ai

import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Result handed back by the snapshot node picker page to the AI assistant that opened it.
 *
 * The picker pops back to the existing assistant page instead of replacing it, so the form
 * (scope, app id, requirement, config...) stays intact.
 */
data class SnapshotNodePickResult(
    val snapshotId: Long,
    val snapshotIds: List<Long>,
    val pickedNodeIds: List<Int>,
)

/**
 * Single-entry in-memory handoff between the assistant page and the picker page. The assistant
 * writes the request before navigating; the picker writes the result and pops back.
 */
object SnapshotNodePicking {
    val pendingResult: MutableStateFlow<SnapshotNodePickResult?> = MutableStateFlow(null)

    fun publish(result: SnapshotNodePickResult) {
        pendingResult.value = result
    }

    fun consume(): SnapshotNodePickResult? {
        val current = pendingResult.value ?: return null
        pendingResult.value = null
        return current
    }

    fun clear() {
        pendingResult.value = null
    }
}
