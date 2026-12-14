package com.example.rustcam.camera

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.DngCreator
import android.location.Location
import android.media.Image
import android.media.MediaActionSound
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import com.example.rustcam.model.CameraSettings
import com.example.rustcam.model.PhotoFilter
import com.example.rustcam.model.WatermarkMode
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MediaSaver(private val context: Context) {

    // Note: In some jurisdictions (e.g., Japan/South Korea), shutter sound is legally required.
    private val actionSound = MediaActionSound().apply {
        load(MediaActionSound.SHUTTER_CLICK)
        load(MediaActionSound.START_VIDEO_RECORDING)
        load(MediaActionSound.STOP_VIDEO_RECORDING)
    }

    fun playShutterSound(enabled: Boolean) {
        if (enabled) {
            runCatching { actionSound.play(MediaActionSound.SHUTTER_CLICK) }
        }
    }

    fun playVideoStartSound(enabled: Boolean) {
        if (enabled) {
            runCatching { actionSound.play(MediaActionSound.START_VIDEO_RECORDING) }
        }
    }

    fun playVideoStopSound(enabled: Boolean) {
        if (enabled) {
            runCatching { actionSound.play(MediaActionSound.STOP_VIDEO_RECORDING) }
        }
    }

    fun release() {
        runCatching { actionSound.release() }
    }

    fun saveJpegOrHeifBytes(
        bytes: ByteArray,
        settings: CameraSettings,
        isFrontCamera: Boolean,
        location: Location?
    ): Uri? {
        val needBitmapEdit = (isFrontCamera && settings.mirrorSelfie) ||
            settings.watermarkMode != WatermarkMode.OFF ||
            settings.activeFilter != PhotoFilter.ORIGINAL

        val finalBytes = if (needBitmapEdit) {
            val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            if (raw != null) {
                val processed = applyPostProcessing(raw, settings, isFrontCamera)
                val out = ByteArrayOutputStream()
                processed.compress(Bitmap.CompressFormat.JPEG, 95, out)
                if (processed !== raw) processed.recycle()
                raw.recycle()
                out.toByteArray()
            } else bytes
        } else bytes

        return writeImageBytesToMediaStore(
            bytes = finalBytes,
            subfolder = settings.saveSubfolder,
            useHeif = settings.heifEnabled,
            location = location
        )
    }

    fun saveRgbaBitmap(
        bitmap: Bitmap,
        settings: CameraSettings,
        isFrontCamera: Boolean,
        location: Location?
    ): Uri? {
        val processed = applyPostProcessing(bitmap, settings, isFrontCamera)
        val stream = ByteArrayOutputStream()
        processed.compress(Bitmap.CompressFormat.JPEG, 95, stream)
        if (processed !== bitmap) processed.recycle()
        return writeImageBytesToMediaStore(
            bytes = stream.toByteArray(),
            subfolder = settings.saveSubfolder,
            useHeif = settings.heifEnabled,
            location = location
        )
    }

    private fun applyPostProcessing(
        src: Bitmap,
        settings: CameraSettings,
        isFrontCamera: Boolean
    ): Bitmap {
        val w = src.width
        val h = src.height
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        filterColorMatrix(settings.activeFilter)?.let { cm ->
            paint.colorFilter = ColorMatrixColorFilter(cm)
        }

        val matrix = Matrix()
        if (isFrontCamera && settings.mirrorSelfie) {
            matrix.preScale(-1f, 1f, w / 2f, h / 2f)
        }
        canvas.drawBitmap(src, matrix, paint)

        if (settings.watermarkMode != WatermarkMode.OFF) {
            val text = when (settings.watermarkMode) {
                WatermarkMode.DEVICE_DATE -> {
                    val date = SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.US).format(Date())
                    "${Build.MODEL}  •  $date"
                }
                WatermarkMode.CUSTOM -> settings.watermarkCustomText.ifBlank { "Shot on RustCam" }
                WatermarkMode.OFF -> ""
            }
            if (text.isNotEmpty()) {
                val textSize = (w.coerceAtMost(h) * 0.026f).coerceIn(24f, 64f)
                val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    this.textSize = textSize
                    setShadowLayer(4f, 1.5f, 1.5f, Color.argb(180, 0, 0, 0))
                }
                val pad = textSize * 1.1f
                canvas.drawText(text, pad, h - pad, textPaint)
            }
        }
        return out
    }

    private fun filterColorMatrix(filter: PhotoFilter): ColorMatrix? {
        return when (filter) {
            PhotoFilter.ORIGINAL -> null
            PhotoFilter.FRESH -> ColorMatrix().apply { setSaturation(1.22f) }
            PhotoFilter.VINTAGE -> ColorMatrix(
                floatArrayOf(
                    0.95f, 0.10f, 0.05f, 0f, 10f,
                    0.02f, 0.90f, 0.05f, 0f, 5f,
                    0.00f, 0.08f, 0.78f, 0f, -5f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            PhotoFilter.CLEAR -> ColorMatrix(
                floatArrayOf(
                    1.10f, 0f, 0f, 0f, -8f,
                    0f, 1.10f, 0f, 0f, -8f,
                    0f, 0f, 1.12f, 0f, -4f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            PhotoFilter.VIVID -> ColorMatrix().apply { setSaturation(1.45f) }
            PhotoFilter.WARM -> ColorMatrix(
                floatArrayOf(
                    1.12f, 0f, 0f, 0f, 8f,
                    0f, 1.02f, 0f, 0f, 2f,
                    0f, 0f, 0.88f, 0f, -6f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            PhotoFilter.COOL -> ColorMatrix(
                floatArrayOf(
                    0.90f, 0f, 0f, 0f, -4f,
                    0f, 1.00f, 0f, 0f, 2f,
                    0f, 0f, 1.15f, 0f, 10f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            PhotoFilter.MONO, PhotoFilter.BW -> ColorMatrix().apply { setSaturation(0f) }
        }
    }

    private fun writeImageBytesToMediaStore(
        bytes: ByteArray,
        subfolder: String,
        useHeif: Boolean,
        location: Location?
    ): Uri? {
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
        val isHeic = useHeif && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
        val ext = if (isHeic) "heic" else "jpg"
        val mime = if (isHeic) "image/heic" else "image/jpeg"

        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "RUST_$timestamp.$ext")
            put(MediaStore.Images.Media.MIME_TYPE, mime)
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_DCIM}/$subfolder")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }

        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        return runCatching {
            resolver.openOutputStream(uri)?.use { out ->
                out.write(bytes)
            }
            if (location != null) {
                resolver.openFileDescriptor(uri, "rw")?.use { pfd ->
                    val exif = ExifInterface(pfd.fileDescriptor)
                    exif.setGpsInfo(location)
                    exif.saveAttributes()
                }
            }
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            uri
        }.getOrNull()
    }

    fun saveDngRaw(
        characteristics: CameraCharacteristics,
        captureResult: CaptureResult,
        rawImage: Image,
        subfolder: String
    ): Uri? {
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "RUST_$timestamp.dng")
            put(MediaStore.Images.Media.MIME_TYPE, "image/x-adobe-dng")
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_DCIM}/$subfolder")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        return runCatching {
            resolver.openOutputStream(uri)?.use { out ->
                DngCreator(characteristics, captureResult).use { dng ->
                    dng.writeImage(out, rawImage)
                }
            }
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            uri
        }.getOrNull()
    }

    fun createPendingVideoUri(subfolder: String): Pair<Uri, File?>? {
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, "RUST_VID_$timestamp.mp4")
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_DCIM}/$subfolder")
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        val uri = context.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
            ?: return null
        return uri to null
    }

    fun finalizePendingVideo(uri: Uri) {
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.IS_PENDING, 0)
        }
        runCatching { context.contentResolver.update(uri, values, null, null) }
    }

    fun queryLatestMediaUri(): Uri? {
        val projection = arrayOf(MediaStore.Images.Media._ID)
        val sort = "${MediaStore.Images.Media.DATE_ADDED} DESC"
        return runCatching {
            context.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                sort
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val id = cursor.getLong(0)
                    ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
                } else null
            }
        }.getOrNull()
    }
}
