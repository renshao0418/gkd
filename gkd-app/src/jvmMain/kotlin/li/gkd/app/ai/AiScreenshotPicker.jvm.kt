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
        )
    }
