package com.example.data

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

data class ProcessedVideo(
    val thumbnailDataUri: String,
    val durationSec: Long,
    val persistedUri: String
)

object MediaUtils {

    private const val DATA_URI_PREFIX = "data:image/jpeg;base64,"

    suspend fun compressImageToDataUri(
        context: Context,
        uri: Uri,
        maxDimension: Int = 720,
        maxBase64Length: Int = 420_000
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            }

            val sampleSize = computeInSampleSize(boundsOpts.outWidth, boundsOpts.outHeight, maxDimension)
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val rawBitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: error("Unable to open selected image.")

            val scaled = scaleDown(rawBitmap, maxDimension)
            if (scaled !== rawBitmap) rawBitmap.recycle()

            var quality = 82
            var encoded = ""
            while (quality >= 25) {
                val out = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
                val bytes = out.toByteArray()
                encoded = DATA_URI_PREFIX + Base64.encodeToString(bytes, Base64.NO_WRAP)
                if (encoded.length <= maxBase64Length) break
                quality -= 12
            }
            scaled.recycle()

            require(encoded.length <= maxBase64Length) {
                "Image is too large even after compression. Please pick a smaller image."
            }
            encoded
        }
    }

    suspend fun processSelectedVideo(
        context: Context,
        uri: Uri
    ): Result<ProcessedVideo> = withContext(Dispatchers.IO) {
        runCatching {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: SecurityException) {
                // Photo picker may grant temporary read access only; still valid for current session.
            }

            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull() ?: 0L
                val durationSec = (durationMs / 1000L).coerceIn(0L, 600L)
                val frame = retriever.getFrameAtTime(500_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: retriever.frameAtTime
                val thumbDataUri = if (frame != null) {
                    val scaled = scaleDown(frame, 640)
                    if (scaled !== frame) frame.recycle()
                    val out = ByteArrayOutputStream()
                    scaled.compress(Bitmap.CompressFormat.JPEG, 72, out)
                    scaled.recycle()
                    val candidate = DATA_URI_PREFIX + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                    if (candidate.length <= 420_000) candidate else ""
                } else {
                    ""
                }
                ProcessedVideo(
                    thumbnailDataUri = thumbDataUri,
                    durationSec = durationSec,
                    persistedUri = uri.toString()
                )
            } finally {
                try {
                    retriever.release()
                } catch (_: Exception) {
                }
            }
        }
    }

    fun decodeDataUri(dataUri: String): Bitmap? {
        if (!dataUri.startsWith("data:image/")) return null
        val commaIndex = dataUri.indexOf(',')
        if (commaIndex == -1) return null
        return try {
            val base64 = dataUri.substring(commaIndex + 1)
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (_: Exception) {
            null
        }
    }

    private fun computeInSampleSize(width: Int, height: Int, reqMax: Int): Int {
        var inSampleSize = 1
        val maxSide = max(width, height)
        if (maxSide > reqMax) {
            while (maxSide / (inSampleSize * 2) >= reqMax) {
                inSampleSize *= 2
            }
        }
        return inSampleSize
    }

    private fun scaleDown(bitmap: Bitmap, maxDimension: Int): Bitmap {
        val width = bitmap.width
        val height = bitmap.height
        val maxSide = max(width, height)
        if (maxSide <= maxDimension || maxSide <= 0) return bitmap
        val ratio = maxDimension.toFloat() / maxSide.toFloat()
        val newWidth = (width * ratio).roundToInt().coerceAtLeast(1)
        val newHeight = (height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, newWidth, newHeight, true)
    }
}
