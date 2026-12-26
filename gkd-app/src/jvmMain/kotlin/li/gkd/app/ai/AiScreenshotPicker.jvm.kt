package li.gkd.app.ai

import java.io.File
import java.util.Base64
import javax.swing.JFileChooser
import javax.swing.SwingUtilities
import javax.swing.filechooser.FileNameExtensionFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val MAX_BYTES = 5 * 1024 * 1024

actual suspend fun pickAiScreenshot(): AiScreenshot? =
    withContext(Dispatchers.IO) {
        val selected =
            try {
                var result: File? = null
                SwingUtilities.invokeAndWait {
                    val chooser = JFileChooser()
                    chooser.dialogTitle = "Select screenshot"
                    chooser.fileFilter =
                        FileNameExtensionFilter("Images", "png", "jpg", "jpeg", "webp", "bmp")
                    if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
                        result = chooser.selectedFile
                    }
                }
                result
            } catch (_: Exception) {
                null
            } ?: return@withContext null
        val bytes = selected.readBytes()
        if (bytes.isEmpty() || bytes.size > MAX_BYTES) return@withContext null
        val mime =
            when (selected.extension.lowercase()) {
                "png" -> "image/png"
                "webp" -> "image/webp"
                "bmp" -> "image/bmp"
                else -> "image/jpeg"
            }
        val base64 = Base64.getEncoder().encodeToString(bytes)
        AiScreenshot(
            dataUrl = "data:$mime;base64,$base64",
            fileName = selected.name,
            sizeBytes = bytes.size.toLong(),
            bytes = bytes,
        )
    }

actual suspend fun loadAiScreenshotFile(path: String, fileName: String): AiScreenshot? =
    withContext(Dispatchers.IO) {
        val file = File(path)
        if (!file.isFile) return@withContext null
        val bytes = file.readBytes()
        if (bytes.isEmpty() || bytes.size > MAX_BYTES) return@withContext null
        val mime = detectImageMime(bytes)
        AiScreenshot(
            dataUrl = "data:$mime;base64,${Base64.getEncoder().encodeToString(bytes)}",
            fileName = fileName,
            sizeBytes = bytes.size.toLong(),
            bytes = bytes,
        )
    }

private fun detectImageMime(bytes: ByteArray): String {
    fun matches(vararg expected: Int): Boolean =
        bytes.size >= expected.size &&
            expected.indices.all { (bytes[it].toInt() and 0xff) == expected[it] }
    return when {
        matches(0x89, 0x50, 0x4e, 0x47) -> "image/png"
        matches(0xff, 0xd8, 0xff) -> "image/jpeg"
        matches(0x52, 0x49, 0x46, 0x46) && bytes.size >= 12 -> "image/webp"
        matches(0x47, 0x49, 0x46, 0x38) -> "image/gif"
        matches(0x42, 0x4d) -> "image/bmp"
        else -> "image/jpeg"
    }
}
