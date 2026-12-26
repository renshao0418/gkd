package li.gkd.app.ai

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import li.gkd.app.model.AttrInfo
import li.gkd.app.model.ComplexSnapshot
import li.gkd.app.model.DeviceInfo
import li.gkd.app.model.NodeInfo

class AiSnapshotTextTest {
    @Test
    fun keepsUsefulNodesWithTheirAncestorsAndHierarchy() {
        val snapshot =
            snapshot(
                node(1, 0),
                node(2, 1),
                node(3, 2, vid = "skip_btn", text = "跳过 3s", desc = "关闭广告", clickable = true),
                node(4, 2, text = "广告"),
                node(5, 1),
                node(6, 0, vid = "root_banner"),
            )
        val text = AiSnapshotText.build(snapshot)
        assertTrue(text.contains("快照：appId=com.example.app activityId=.MainActivity"))
        assertTrue(text.contains("  #3 parent=2 vid=\"skip_btn\" text=\"跳过 3s\" desc=\"关闭广告\" clickable=true"))
        assertTrue(text.contains("#1 parent=0"))
        assertTrue(text.contains("#2 parent=1"))
        assertFalse(text.contains("#5 "))
        assertTrue(text.contains("#6 parent=0 vid=\"root_banner\""))
    }

    @Test
    fun escapesQuotesAndNewlinesInAttributeValues() {
        val snapshot =
            snapshot(
                node(1, 0, text = "点击\"跳过\"\n按钮", desc = "line1\\line2"),
            )
        val text = AiSnapshotText.build(snapshot)
        assertTrue(text.contains("text=\"点击\\\"跳过\\\"\\n按钮\""))
        assertTrue(text.contains("desc=\"line1\\\\line2\""))
    }

    @Test
    fun truncatesWhenExceedingMaxChars() {
        val nodes =
            buildList {
                for (index in 1..80) {
                    add(node(index, 0, text = "按钮$index"))
                }
            }
        val snapshot = snapshot(*nodes.toTypedArray())
        val text = AiSnapshotText.build(snapshot, maxChars = 400)
        assertTrue(text.contains("已截断"))
        assertTrue(text.length < 520)
    }

    @Test
    fun returnsEmptyWhenSnapshotHasNoNodes() {
        assertEquals("", AiSnapshotText.build(snapshot()))
        assertEquals("", AiSnapshotText.build(snapshot(node(1, 0))))
    }

    private fun snapshot(vararg nodes: NodeInfo): ComplexSnapshot =
        ComplexSnapshot(
            id = 1L,
            appId = "com.example.app",
            activityId = ".MainActivity",
            screenHeight = 2400,
            screenWidth = 1080,
            isLandscape = false,
            appInfo = null,
            gkdAppInfo = null,
            device =
                DeviceInfo(
                    device = "device",
                    model = "model",
                    manufacturer = "manufacturer",
                    brand = "brand",
                    sdkInt = 35,
                    release = "15",
                ),
            nodes = nodes.toList(),
        )

    private fun node(
        id: Int,
        parent: Int,
        vid: String? = null,
        text: String? = null,
        desc: String? = null,
        clickable: Boolean = false,
    ): NodeInfo =
        NodeInfo(
            id = id,
            pid = parent,
            idQf = null,
            textQf = null,
            attr =
                AttrInfo(
                    id = null,
                    vid = vid,
                    name = null,
                    text = text,
                    desc = desc,
                    clickable = clickable,
                    focusable = false,
                    checkable = false,
                    checked = null,
                    editable = false,
                    longClickable = false,
                    visibleToUser = true,
                    left = 0,
                    top = 0,
                    right = 10,
                    bottom = 10,
                    width = 10,
                    height = 10,
                    childCount = 0,
                    index = 0,
                    depth = 0,
                ),
        )
}
