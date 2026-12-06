package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max

private const val MAX_INLINE_IMAGE_BYTES = 18L * 1024L * 1024L
private const val MAX_IMAGE_DIMENSION_PX = 1600
private val SUPPORTED_IMAGE_MIME_TYPES = setOf(
    "image/jpeg",
    "image/jpg",
    "image/png",
    "image/webp",
    "image/heic",
    "image/heif"
)

data class PreparedImage(
    val uri: Uri,
    val bitmap: Bitmap,
    val displayName: String,
    val mimeType: String,
    val byteSize: Long
)

object ImageAttachmentHelper {

    fun createCameraTempUri(context: Context): Uri {
        val dir = File(context.cacheDir, "camera").apply { mkdirs() }
        val file = File(dir, "kadix_capture_${System.currentTimeMillis()}.jpg")
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
    }

    suspend fun loadAndValidateImage(
        context: Context,
        uri: Uri
    ): Result<PreparedImage> = withContext(Dispatchers.IO) {
        try {
            val resolver = context.contentResolver
            val mimeType = resolver.getType(uri)?.lowercase() ?: "image/jpeg"
            if (mimeType !in SUPPORTED_IMAGE_MIME_TYPES && !mimeType.startsWith("image/")) {
                return@withContext Result.failure(
                    IllegalArgumentException("Unsupported file type ($mimeType). Select a JPEG, PNG, or WEBP image.")
                )
            }

            var displayName = "Attached image"
            var fileSize = -1L
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIndex >= 0) {
                        displayName = cursor.getString(nameIndex) ?: displayName
                    }
                    if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) {
                        fileSize = cursor.getLong(sizeIndex)
                    }
                }
            }

            if (fileSize > MAX_INLINE_IMAGE_BYTES) {
                return@withContext Result.failure(
                    IllegalArgumentException("Image is larger than 18 MB. Please select a smaller image.")
                )
            }

            val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOptions)
            }

            if (boundsOptions.outWidth <= 0 || boundsOptions.outHeight <= 0) {
                return@withContext Result.failure(
                    IllegalArgumentException("Could not decode the selected image.")
                )
            }

            var sampleSize = 1
            val longestSide = max(boundsOptions.outWidth, boundsOptions.outHeight)
            while (longestSide / sampleSize > MAX_IMAGE_DIMENSION_PX) {
                sampleSize *= 2
            }

            val decodeOptions = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }

            val bitmap = resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOptions)
            } ?: return@withContext Result.failure(
                IllegalArgumentException("Failed to read image data.")
            )

            Result.success(
                PreparedImage(
                    uri = uri,
                    bitmap = bitmap,
                    displayName = displayName,
                    mimeType = mimeType,
                    byteSize = fileSize.coerceAtLeast(0L)
                )
            )
        } catch (e: Exception) {
            Result.failure(
                IllegalArgumentException(e.localizedMessage ?: "Failed to attach image.", e)
            )
        }
    }
}
