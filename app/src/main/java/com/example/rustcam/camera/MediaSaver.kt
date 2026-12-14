package com.example.rustcam.camera

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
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
                if (isHeic) {
                    // Re-encode via Bitmap.CompressFormat.WEBP_LOSSLESS fallback or JPEG if HEIC encoder unavailable
                    val bmp = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    if (bmp != null) {
                        bmp.compress(Bitmap.CompressFormat.JPEG, 95, out)
                        bmp.recycle()
                    } else {
                        out.write(bytes)
                    }
                } else {
                    out.write(bytes)
                }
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

    fun saveRgbaBitmap(
        bitmap: Bitmap,
        subfolder: String,
        location: Location?
    ): Uri? {
        val stream = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 95, stream)
        return saveJpegOrHeifBytes(stream.toByteArray(), subfolder, useHeif = false, location = location)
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
