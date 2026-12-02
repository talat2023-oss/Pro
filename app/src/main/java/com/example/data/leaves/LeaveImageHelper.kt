package com.example.data.leaves

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.util.Base64
import android.util.LruCache
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Compresses selected leave attachment & employee avatar images cleanly to JPEG Base64
 * so they fit comfortably inside Firestore documents without needing external storage permissions.
 */
object LeaveImageHelper {
    private const val MAX_DIM_PX = 960
    private const val MAX_RAW_BYTES = 220_000
    private const val MAX_BASE64_CHARS = 380_000
    private const val MAX_INPUT_BYTES = 25 * 1024 * 1024 // 25 MB safety cap

    private const val AVATAR_MAX_DIM_PX = 360
    private const val AVATAR_MAX_RAW_BYTES = 120_000
    private const val AVATAR_MAX_BASE64_CHARS = 180_000
    private val decodedCache = object : LruCache<String, Bitmap>(32) {}

    fun createCameraPhotoUri(context: Context): Uri {
        val dir = File(context.cacheDir, "camera").apply { mkdirs() }
        val file = File(dir, "emp_photo_${System.currentTimeMillis()}.jpg")
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    suspend fun compressAvatarUriToBase64(
        context: Context,
        uri: Uri
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val resolver = context.contentResolver
            val decoded = decodeUriToSoftwareBitmap(resolver, uri)
                ?: return@withContext Result.failure(IllegalArgumentException("تعذر قراءة الصورة المختارة، يرجى اختيار صورة أخرى"))
            try {
                compressBitmapWithLimits(
                    sourceBitmap = decoded,
                    dimCandidates = listOf(AVATAR_MAX_DIM_PX, 280, 220, 160),
                    qualities = listOf(82, 70, 58, 45),
                    maxRawBytes = AVATAR_MAX_RAW_BYTES,
                    maxBase64Chars = AVATAR_MAX_BASE64_CHARS
                )
            } finally {
                if (!decoded.isRecycled) decoded.recycle()
            }
        } catch (e: OutOfMemoryError) {
            Result.failure(IllegalArgumentException("حجم الصورة كبير جداً على الذاكرة، يرجى اختيار صورة أصغر"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun compressImageUriToBase64(
        context: Context,
        uri: Uri
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val resolver = context.contentResolver
            val decoded = decodeUriToSoftwareBitmap(resolver, uri)
                ?: return@withContext Result.failure(IllegalArgumentException("تعذر قراءة الصورة المختارة، يرجى اختيار صورة أخرى"))

            try {
                compressBitmapToBase64(decoded)
            } finally {
                if (!decoded.isRecycled) {
                    decoded.recycle()
                }
            }
        } catch (e: OutOfMemoryError) {
            Result.failure(IllegalArgumentException("حجم الصورة كبير جداً على الذاكرة، يرجى اختيار صورة أصغر"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun decodeUriToSoftwareBitmap(resolver: ContentResolver, uri: Uri): Bitmap? {
        // Primary path on Android 9+ (API 28+): single-pass ImageDecoder handles EXIF, HEIC, WebP, and Photo Picker URIs.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val imageDecoderBitmap = runCatching {
                val source = ImageDecoder.createSource(resolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val w = info.size.width
                    val h = info.size.height
                    val longest = max(w, h)
                    if (longest > MAX_DIM_PX && w > 0 && h > 0) {
                        val ratio = MAX_DIM_PX.toFloat() / longest.toFloat()
                        val targetW = (w * ratio).roundToInt().coerceAtLeast(1)
                        val targetH = (h * ratio).roundToInt().coerceAtLeast(1)
                        decoder.setTargetSize(targetW, targetH)
                    }
                }
            }.getOrNull()
            if (imageDecoderBitmap != null) {
                return imageDecoderBitmap
            }
        }

        // Fallback 1: Read stream ONCE into memory (bounded) so one-shot ContentProvider URIs never fail on a second open.
        val bytes = resolver.openInputStream(uri)?.use { stream ->
            readBoundedBytes(stream, MAX_INPUT_BYTES)
        }
        if (bytes != null && bytes.isNotEmpty()) {
            val fromBytes = decodeByteArrayDownsampled(bytes)
            if (fromBytes != null) {
                return applyExifRotationIfNeeded(fromBytes, bytes)
            }
        }

        // Fallback 2: ParcelFileDescriptor decode (useful for very large images or providers without byte stream rewind).
        return resolver.openFileDescriptor(uri, "r")?.use { pfd ->
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFileDescriptor(pfd.fileDescriptor, null, boundsOpts)
            if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) {
                return@use null
            }
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = computeInSampleSize(boundsOpts.outWidth, boundsOpts.outHeight, MAX_DIM_PX)
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeFileDescriptor(pfd.fileDescriptor, null, decodeOpts)
        }
    }

    private fun decodeByteArrayDownsampled(bytes: ByteArray): Bitmap? {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, boundsOpts)
        val origW = boundsOpts.outWidth
        val origH = boundsOpts.outHeight
        if (origW <= 0 || origH <= 0) return null

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = computeInSampleSize(origW, origH, MAX_DIM_PX)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
    }

    private fun applyExifRotationIfNeeded(bitmap: Bitmap, bytes: ByteArray): Bitmap {
        val orientation = runCatching {
            ExifInterface(ByteArrayInputStream(bytes))
                .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (degrees == 0f) return bitmap

        return runCatching {
            val matrix = Matrix().apply { postRotate(degrees) }
            val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            if (rotated !== bitmap) bitmap.recycle()
            rotated
        }.getOrDefault(bitmap)
    }

    private fun readBoundedBytes(stream: InputStream, maxBytes: Int): ByteArray? {
        val buffer = ByteArrayOutputStream()
        val chunk = ByteArray(16 * 1024)
        var total = 0
        while (true) {
            val read = stream.read(chunk)
            if (read == -1) break
            total += read
            if (total > maxBytes) {
                return null
            }
            buffer.write(chunk, 0, read)
        }
        return buffer.toByteArray()
    }

    private fun computeInSampleSize(origW: Int, origH: Int, targetMaxDim: Int): Int {
        var inSampleSize = 1
        val longest = max(origW, origH)
        while ((longest / inSampleSize) > targetMaxDim * 2) {
            inSampleSize *= 2
        }
        return inSampleSize.coerceAtLeast(1)
    }

    internal fun compressBitmapToBase64(sourceBitmap: Bitmap): Result<String> {
        return compressBitmapWithLimits(
            sourceBitmap = sourceBitmap,
            dimCandidates = listOf(MAX_DIM_PX, 720, 540, 380, 260),
            qualities = listOf(80, 68, 55, 42, 30),
            maxRawBytes = MAX_RAW_BYTES,
            maxBase64Chars = MAX_BASE64_CHARS
        )
    }

    private fun compressBitmapWithLimits(
        sourceBitmap: Bitmap,
        dimCandidates: List<Int>,
        qualities: List<Int>,
        maxRawBytes: Int,
        maxBase64Chars: Int
    ): Result<String> {
        for (dim in dimCandidates) {
            val scaled = scaleBitmapIfNeeded(sourceBitmap, dim)
            try {
                for (q in qualities) {
                    val out = ByteArrayOutputStream()
                    val ok = scaled.compress(Bitmap.CompressFormat.JPEG, q, out)
                    if (!ok) continue
                    val bytes = out.toByteArray()
                    val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                    if (bytes.size <= maxRawBytes && b64.length <= maxBase64Chars && b64.isNotBlank()) {
                        return Result.success(b64)
                    }
                }
            } finally {
                if (scaled !== sourceBitmap && !scaled.isRecycled) {
                    scaled.recycle()
                }
            }
        }
        return Result.failure(IllegalArgumentException("حجم الصورة كبير جداً، يرجى اختيار صورة أصغر"))
    }

    private fun scaleBitmapIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        val longest = max(w, h)
        if (longest <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / longest.toFloat()
        val targetW = (w * ratio).roundToInt().coerceAtLeast(1)
        val targetH = (h * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }

    fun decodeBase64ToBitmap(base64: String): Bitmap? {
        if (base64.isBlank()) return null
        val key = "${base64.length}:${base64.hashCode()}"
        decodedCache.get(key)?.let { cached ->
            if (!cached.isRecycled) return cached
        }
        return try {
            val clean = if (base64.contains(",")) base64.substringAfter(",") else base64
            val bytes = Base64.decode(clean.trim(), Base64.DEFAULT)
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            if (bmp != null) {
                decodedCache.put(key, bmp)
            }
            bmp
        } catch (_: Exception) {
            null
        }
    }
}
