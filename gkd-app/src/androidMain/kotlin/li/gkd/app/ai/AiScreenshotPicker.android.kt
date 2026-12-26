package li.gkd.app.ai

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.provider.MediaStore
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import li.gkd.app.app
import li.gkd.app.ui.MainViewModel
import li.gkd.app.ui.androidState

private const val MAX_SIDE = 1280
private const val JPEG_QUALITY = 82

actual suspend fun pickAiScreenshot(): AiScreenshot? =
    withContext(Dispatchers.IO) {
        val uri =
            MainViewModel.requireCurrent().androidState.activityResults.pickImage()
                ?: return@withContext null
        val context = app
        val fileName =
            runCatching {
                context.contentResolver.query(
                    uri,
                    arrayOf(MediaStore.Images.Media.DISPLAY_NAME),
                    null,
                    null,
                    null,
                )?.use { cursor ->
                    val index = cursor.getColumnIndex(MediaStore.Images.Media.DISPLAY_NAME)
                    if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
                }
            }.getOrNull() ?: uri.lastPathSegment.orEmpty().ifBlank { "screenshot.jpg" }
        val original =
            context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
                ?: return@withContext null
        original.toAiScreenshot(fileName)
    }

actual suspend fun loadAiScreenshotFile(path: String, fileName: String): AiScreenshot? =
    withContext(Dispatchers.IO) {
        val original = BitmapFactory.decodeFile(path) ?: return@withContext null
        original.toAiScreenshot(fileName)
    }

private fun Bitmap.toAiScreenshot(fileName: String): AiScreenshot? {
    val scale =
        minOf(
            1f,
            MAX_SIDE.toFloat() / maxOf(width, height).coerceAtLeast(1),
        )
    val bitmap =
        if (scale < 1f) {
            Bitmap.createScaledBitmap(
                this,
                (width * scale).toInt().coerceAtLeast(1),
                (height * scale).toInt().coerceAtLeast(1),
                true,
            )
        } else this
    return try {
        val output = ByteArrayOutputStream()
        if (!bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, output)) return null
        val compressed = output.toByteArray()
        val base64 = android.util.Base64.encodeToString(compressed, android.util.Base64.NO_WRAP)
        AiScreenshot(
            dataUrl = "data:image/jpeg;base64,$base64",
            fileName = fileName,
            sizeBytes = compressed.size.toLong(),
            bytes = compressed,
        )
    } finally {
        if (bitmap !== this) bitmap.recycle()
        recycle()
    }
}
