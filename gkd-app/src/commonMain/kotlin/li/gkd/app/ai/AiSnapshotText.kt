package li.gkd.app.ai

import li.gkd.app.model.ComplexSnapshot
import li.gkd.app.model.NodeInfo

/**
 * Converts a captured snapshot into a compact text block for the AI prompt.
 *
 * Only nodes that carry useful selector material (text/desc/id/vid or clickable state) and their
 * ancestors are kept, so layout wrappers do not waste context tokens while the parent/child
 * hierarchy still remains visible through indentation and `parent=`.
 */
object AiSnapshotText {
    const val MAX_CHARS = 12_000
    private const val MAX_VALUE_LENGTH = 80
    private const val MAX_INDENT_DEPTH = 12

    fun build(
        snapshot: ComplexSnapshot,
        maxChars: Int = MAX_CHARS,
        includeOnlyIds: Set<Int>? = null,
    ): String {
        val nodes = snapshot.nodes
        if (nodes.isEmpty()) return ""
        val byId = nodes.associateBy { it.id }
        val children = nodes.groupBy { it.pid }

        val keep = HashSet<Int>()
        if (includeOnlyIds != null) {
            for (id in includeOnlyIds) {
                var current: NodeInfo? = byId[id]
                var guard = 0
                while (current != null && guard++ <= nodes.size) {
                    if (!keep.add(current.id)) break
                    current = byId[current.pid] ?: break
                }
            }
        } else {
            for (node in nodes) {
                if (!node.isInteresting()) continue
                var current: NodeInfo? = node
                var guard = 0
                while (current != null && guard++ <= nodes.size) {
                    if (!keep.add(current.id)) break
                    current = byId[current.pid] ?: break
                }
            }
        }
        if (keep.isEmpty()) return ""

        val roots = nodes.filter { it.pid !in byId && it.id in keep }
        val output = StringBuilder()
        output.append("快照：appId=").append(snapshot.appId)
        snapshot.activityId?.takeIf(String::isNotBlank)?.let {
            output.append(" activityId=").append(it)
        }
        output
            .append(" 屏幕=")
            .append(snapshot.screenWidth)
            .append('x')
            .append(snapshot.screenHeight)
            .append(" 节点总数=")
            .append(nodes.size)
            .append('\n')
        output.append("节点行格式：#节点id parent=父节点id，只列出存在的属性；缩进表示层级\n")

        var listed = 0
        var truncated = false
        val stack = ArrayDeque<Pair<NodeInfo, Int>>()
        roots.asReversed().forEach { stack.addLast(it to 0) }
        while (stack.isNotEmpty()) {
            val (node, depth) = stack.removeLast()
            if (node.id !in keep) continue
            val line = formatNode(node, depth)
            if (listed > 0 && output.length + line.length > maxChars) {
                truncated = true
                break
            }
            output.append(line).append('\n')
            listed++
            val childDepth = depth + 1
            children[node.id].orEmpty().asReversed().forEach { child ->
                if (child.id in keep) stack.addLast(child to childDepth)
            }
        }
        if (listed == 0) return ""
        if (truncated) {
            output.append("…（快照节点较多，已截断，仅列出前 ").append(listed).append(" 个节点）")
        }
        return output.toString().trimEnd()
    }

    private fun NodeInfo.isInteresting(): Boolean {
        val a = attr
        return a.clickable ||
            a.longClickable ||
            a.checkable ||
            a.editable ||
            !a.vid.isNullOrBlank() ||
            !a.id.isNullOrBlank() ||
            !a.text.isNullOrBlank() ||
            !a.desc.isNullOrBlank()
    }

    private fun formatNode(node: NodeInfo, depth: Int): String {
        val a = node.attr
        val line = StringBuilder()
        repeat(minOf(depth, MAX_INDENT_DEPTH) * 2) { line.append(' ') }
        line.append('#').append(node.id).append(" parent=").append(node.pid)
        appendValue(line, "id", a.id)
        appendValue(line, "vid", a.vid)
        appendValue(line, "name", a.name)
        appendValue(line, "text", a.text)
        appendValue(line, "desc", a.desc)
        if (a.clickable) line.append(" clickable=true")
        if (a.longClickable) line.append(" longClickable=true")
        if (a.checkable) line.append(" checkable=true")
        if (a.checked == true) line.append(" checked=true")
        if (a.editable) line.append(" editable=true")
        if (!a.visibleToUser) line.append(" visible=false")
        return line.toString()
    }

    private fun appendValue(line: StringBuilder, name: String, value: String?) {
        if (value.isNullOrBlank()) return
        val clipped =
            if (value.length > MAX_VALUE_LENGTH) value.take(MAX_VALUE_LENGTH) + "…" else value
        line.append(' ').append(name).append("=\"").append(escape(clipped)).append('"')
    }

    private fun escape(value: String): String =
        buildString(value.length) {
            value.forEach { ch ->
                when (ch) {
                    '\\' -> append("\\\\")
                    '"' -> append("\\\"")
                    '\n' -> append("\\n")
                    '\r' -> Unit
                    '\t' -> append("\\t")
                    else -> append(ch)
                }
            }
        }
}
