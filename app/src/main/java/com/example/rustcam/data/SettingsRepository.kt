package com.example.rustcam.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.rustcam.model.AspectRatioMode
import com.example.rustcam.model.AudioMode
import com.example.rustcam.model.CameraMode
import com.example.rustcam.model.CameraSettings
import com.example.rustcam.model.DualViewLayout
import com.example.rustcam.model.FlashMode
import com.example.rustcam.model.GridType
import com.example.rustcam.model.PhotoFilter
import com.example.rustcam.model.PhotoOrientationMode
import com.example.rustcam.model.ShutterHoldAction
import com.example.rustcam.model.VideoFps
import com.example.rustcam.model.VideoResolution
import com.example.rustcam.model.VolumeButtonAction
import com.example.rustcam.model.WatermarkMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "rustcam_settings")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val SHUTTER_SOUND = booleanPreferencesKey("shutter_sound")
        val MIRROR_SELFIE = booleanPreferencesKey("mirror_selfie")
        val TEN_BIT_HLG = booleanPreferencesKey("ten_bit_hlg")
        val HEIF = booleanPreferencesKey("heif_enabled")
        val HEVC = booleanPreferencesKey("hevc_enabled")
        val QR_SCAN = booleanPreferencesKey("qr_scan")
        val PORTRAIT_DISTORT = booleanPreferencesKey("portrait_distort")
        val AUTO_HDR = booleanPreferencesKey("auto_hdr")
        val AI_HIGHLIGHT = booleanPreferencesKey("ai_highlight")
        val WATERMARK_MODE = stringPreferencesKey("watermark_mode")
        val WATERMARK_TEXT = stringPreferencesKey("watermark_text")
        val ASPECT_RATIO = stringPreferencesKey("aspect_ratio")
        val GRID_TYPE = stringPreferencesKey("grid_type")
        val SHUTTER_HOLD = stringPreferencesKey("shutter_hold")
        val TAP_TO_CAPTURE = booleanPreferencesKey("tap_to_capture")
        val SHOW_PALM = booleanPreferencesKey("show_palm")
        val VOLUME_ACTION = stringPreferencesKey("volume_action")
        val PHOTO_ORIENTATION = stringPreferencesKey("photo_orientation")
        val QUICK_SHARE = booleanPreferencesKey("quick_share")
        val ACTIVE_FILTER = stringPreferencesKey("active_filter")
        val AUDIO_MODE = stringPreferencesKey("audio_mode")
        val FOCUS_LOCK = booleanPreferencesKey("focus_lock")
        val DIRTY_LENS = booleanPreferencesKey("dirty_lens_warning")
        val PRO_ASSIST = booleanPreferencesKey("pro_assistance")
        val PRESERVE = booleanPreferencesKey("preserve_settings")
        val PRESERVE_FILTERS = booleanPreferencesKey("preserve_filters")
        val PRESERVE_CREATIVE = booleanPreferencesKey("preserve_creative")
        val LEVEL = booleanPreferencesKey("show_level")
        val GEOTAG = booleanPreferencesKey("geotag")
        val TIMER = intPreferencesKey("timer_seconds")
        val HIGH_RES = booleanPreferencesKey("high_res_photo")
        val SAVE_SUBFOLDER = stringPreferencesKey("save_subfolder")
        val LAST_MODE = stringPreferencesKey("last_mode")
        val LAST_FLASH = stringPreferencesKey("last_flash")
        val LAST_RES = stringPreferencesKey("last_video_res")
        val LAST_FPS = intPreferencesKey("last_video_fps")
        val LAST_EV = intPreferencesKey("last_ev_steps")
        val ULTRA_STEADY = booleanPreferencesKey("ultra_steady")
        val PORTRAIT_BLUR = floatPreferencesKey("portrait_blur")
        val TIMELAPSE_INT = floatPreferencesKey("timelapse_interval")
        val SLOMO_FPS = intPreferencesKey("slomo_fps")
        val DUAL_LAYOUT = stringPreferencesKey("dual_layout")
    }

    val settingsFlow: Flow<CameraSettings> = context.dataStore.data.map { p ->
        val preserve = p[Keys.PRESERVE] ?: true
        val preserveFilters = p[Keys.PRESERVE_FILTERS] ?: false
        val preserveCreative = p[Keys.PRESERVE_CREATIVE] ?: true
        CameraSettings(
            shutterSound = p[Keys.SHUTTER_SOUND] ?: false,
            mirrorSelfie = p[Keys.MIRROR_SELFIE] ?: true,
            tenBitHlg = p[Keys.TEN_BIT_HLG] ?: false,
            heifEnabled = p[Keys.HEIF] ?: true,
            hevcEnabled = p[Keys.HEVC] ?: true,
            qrScanningEnabled = p[Keys.QR_SCAN] ?: true,
            portraitDistortionCorrection = p[Keys.PORTRAIT_DISTORT] ?: true,
            autoHdr = p[Keys.AUTO_HDR] ?: true,
            aiHighlightVideo = p[Keys.AI_HIGHLIGHT] ?: false,
            watermarkMode = enumOrDefault(p[Keys.WATERMARK_MODE], WatermarkMode.OFF),
            watermarkCustomText = p[Keys.WATERMARK_TEXT] ?: "Shot on RustCam",
            aspectRatio = enumOrDefault(p[Keys.ASPECT_RATIO], AspectRatioMode.RATIO_4_3),
            gridType = enumOrDefault(p[Keys.GRID_TYPE], GridType.GRID_3X3),
            shutterHoldAction = enumOrDefault(p[Keys.SHUTTER_HOLD], ShutterHoldAction.BURST_PHOTOS),
            tapToCapture = p[Keys.TAP_TO_CAPTURE] ?: false,
            showPalmToCapture = p[Keys.SHOW_PALM] ?: false,
            volumeButtonAction = enumOrDefault(p[Keys.VOLUME_ACTION], VolumeButtonAction.SHUTTER),
            photoOrientationMode = enumOrDefault(p[Keys.PHOTO_ORIENTATION], PhotoOrientationMode.FOLLOW_SYSTEM),
            quickShareAndEdit = p[Keys.QUICK_SHARE] ?: true,
            activeFilter = if (preserveFilters) enumOrDefault(p[Keys.ACTIVE_FILTER], PhotoFilter.ORIGINAL) else PhotoFilter.ORIGINAL,
            audioMode = enumOrDefault(p[Keys.AUDIO_MODE], AudioMode.STANDARD),
            focusLockEnabled = p[Keys.FOCUS_LOCK] ?: false,
            dirtyLensWarningEnabled = p[Keys.DIRTY_LENS] ?: true,
            proAssistanceEnabled = p[Keys.PRO_ASSIST] ?: true,
            preserveSettings = preserve,
            preserveFilters = preserveFilters,
            preserveCreativeEffects = preserveCreative,
            showLevel = p[Keys.LEVEL] ?: false,
            geotagEnabled = p[Keys.GEOTAG] ?: false,
            timerSeconds = if (preserve) p[Keys.TIMER] ?: 0 else 0,
            highResPhoto = p[Keys.HIGH_RES] ?: false,
            saveSubfolder = p[Keys.SAVE_SUBFOLDER] ?: "RustCam",
            lastMode = if (preserve) enumOrDefault(p[Keys.LAST_MODE], CameraMode.PHOTO) else CameraMode.PHOTO,
            lastFlashMode = if (preserve) enumOrDefault(p[Keys.LAST_FLASH], FlashMode.AUTO) else FlashMode.AUTO,
            lastVideoResolution = if (preserve) enumOrDefault(p[Keys.LAST_RES], VideoResolution.P1080) else VideoResolution.P1080,
            lastVideoFps = if (preserve) {
                val f = p[Keys.LAST_FPS] ?: 60
                VideoFps.entries.firstOrNull { it.fps == f } ?: VideoFps.FPS_60
            } else VideoFps.FPS_60,
            lastEvSteps = if (preserve) p[Keys.LAST_EV] ?: 0 else 0,
            ultraSteady = if (preserve) p[Keys.ULTRA_STEADY] ?: false else false,
            portraitBlurStrength = if (preserveCreative) p[Keys.PORTRAIT_BLUR] ?: 0.65f else 0.65f,
            timelapseIntervalSec = p[Keys.TIMELAPSE_INT] ?: 2.0f,
            slomoFps = p[Keys.SLOMO_FPS] ?: 120,
            dualViewLayout = enumOrDefault(p[Keys.DUAL_LAYOUT], DualViewLayout.PIP)
        )
    }

    suspend fun resetDefaults() {
        context.dataStore.edit { it.clear() }
    }

    suspend fun update(transform: (CameraSettings) -> CameraSettings) {
        context.dataStore.edit { p ->
            val current = CameraSettings(
                shutterSound = p[Keys.SHUTTER_SOUND] ?: false,
                mirrorSelfie = p[Keys.MIRROR_SELFIE] ?: true,
                tenBitHlg = p[Keys.TEN_BIT_HLG] ?: false,
                heifEnabled = p[Keys.HEIF] ?: true,
                hevcEnabled = p[Keys.HEVC] ?: true,
                qrScanningEnabled = p[Keys.QR_SCAN] ?: true,
                portraitDistortionCorrection = p[Keys.PORTRAIT_DISTORT] ?: true,
                autoHdr = p[Keys.AUTO_HDR] ?: true,
                aiHighlightVideo = p[Keys.AI_HIGHLIGHT] ?: false,
                watermarkMode = enumOrDefault(p[Keys.WATERMARK_MODE], WatermarkMode.OFF),
                watermarkCustomText = p[Keys.WATERMARK_TEXT] ?: "Shot on RustCam",
                aspectRatio = enumOrDefault(p[Keys.ASPECT_RATIO], AspectRatioMode.RATIO_4_3),
                gridType = enumOrDefault(p[Keys.GRID_TYPE], GridType.GRID_3X3),
                shutterHoldAction = enumOrDefault(p[Keys.SHUTTER_HOLD], ShutterHoldAction.BURST_PHOTOS),
                tapToCapture = p[Keys.TAP_TO_CAPTURE] ?: false,
                showPalmToCapture = p[Keys.SHOW_PALM] ?: false,
                volumeButtonAction = enumOrDefault(p[Keys.VOLUME_ACTION], VolumeButtonAction.SHUTTER),
                photoOrientationMode = enumOrDefault(p[Keys.PHOTO_ORIENTATION], PhotoOrientationMode.FOLLOW_SYSTEM),
                quickShareAndEdit = p[Keys.QUICK_SHARE] ?: true,
                activeFilter = enumOrDefault(p[Keys.ACTIVE_FILTER], PhotoFilter.ORIGINAL),
                audioMode = enumOrDefault(p[Keys.AUDIO_MODE], AudioMode.STANDARD),
                focusLockEnabled = p[Keys.FOCUS_LOCK] ?: false,
                dirtyLensWarningEnabled = p[Keys.DIRTY_LENS] ?: true,
                proAssistanceEnabled = p[Keys.PRO_ASSIST] ?: true,
                preserveSettings = p[Keys.PRESERVE] ?: true,
                preserveFilters = p[Keys.PRESERVE_FILTERS] ?: false,
                preserveCreativeEffects = p[Keys.PRESERVE_CREATIVE] ?: true,
                showLevel = p[Keys.LEVEL] ?: false,
                geotagEnabled = p[Keys.GEOTAG] ?: false,
                timerSeconds = p[Keys.TIMER] ?: 0,
                highResPhoto = p[Keys.HIGH_RES] ?: false,
                saveSubfolder = p[Keys.SAVE_SUBFOLDER] ?: "RustCam",
                lastMode = enumOrDefault(p[Keys.LAST_MODE], CameraMode.PHOTO),
                lastFlashMode = enumOrDefault(p[Keys.LAST_FLASH], FlashMode.AUTO),
                lastVideoResolution = enumOrDefault(p[Keys.LAST_RES], VideoResolution.P1080),
                lastVideoFps = VideoFps.entries.firstOrNull { it.fps == (p[Keys.LAST_FPS] ?: 60) } ?: VideoFps.FPS_60,
                lastEvSteps = p[Keys.LAST_EV] ?: 0,
                ultraSteady = p[Keys.ULTRA_STEADY] ?: false,
                portraitBlurStrength = p[Keys.PORTRAIT_BLUR] ?: 0.65f,
                timelapseIntervalSec = p[Keys.TIMELAPSE_INT] ?: 2.0f,
                slomoFps = p[Keys.SLOMO_FPS] ?: 120,
                dualViewLayout = enumOrDefault(p[Keys.DUAL_LAYOUT], DualViewLayout.PIP)
            )
            val next = transform(current)
            p[Keys.SHUTTER_SOUND] = next.shutterSound
            p[Keys.MIRROR_SELFIE] = next.mirrorSelfie
            p[Keys.TEN_BIT_HLG] = next.tenBitHlg
            p[Keys.HEIF] = next.heifEnabled
            p[Keys.HEVC] = next.hevcEnabled
            p[Keys.QR_SCAN] = next.qrScanningEnabled
            p[Keys.PORTRAIT_DISTORT] = next.portraitDistortionCorrection
            p[Keys.AUTO_HDR] = next.autoHdr
            p[Keys.AI_HIGHLIGHT] = next.aiHighlightVideo
            p[Keys.WATERMARK_MODE] = next.watermarkMode.name
            p[Keys.WATERMARK_TEXT] = next.watermarkCustomText
            p[Keys.ASPECT_RATIO] = next.aspectRatio.name
            p[Keys.GRID_TYPE] = next.gridType.name
            p[Keys.SHUTTER_HOLD] = next.shutterHoldAction.name
            p[Keys.TAP_TO_CAPTURE] = next.tapToCapture
            p[Keys.SHOW_PALM] = next.showPalmToCapture
            p[Keys.VOLUME_ACTION] = next.volumeButtonAction.name
            p[Keys.PHOTO_ORIENTATION] = next.photoOrientationMode.name
            p[Keys.QUICK_SHARE] = next.quickShareAndEdit
            p[Keys.ACTIVE_FILTER] = next.activeFilter.name
            p[Keys.AUDIO_MODE] = next.audioMode.name
            p[Keys.FOCUS_LOCK] = next.focusLockEnabled
            p[Keys.DIRTY_LENS] = next.dirtyLensWarningEnabled
            p[Keys.PRO_ASSIST] = next.proAssistanceEnabled
            p[Keys.PRESERVE] = next.preserveSettings
            p[Keys.PRESERVE_FILTERS] = next.preserveFilters
            p[Keys.PRESERVE_CREATIVE] = next.preserveCreativeEffects
            p[Keys.LEVEL] = next.showLevel
            p[Keys.GEOTAG] = next.geotagEnabled
            p[Keys.TIMER] = next.timerSeconds
            p[Keys.HIGH_RES] = next.highResPhoto
            p[Keys.SAVE_SUBFOLDER] = next.saveSubfolder
            p[Keys.LAST_MODE] = next.lastMode.name
            p[Keys.LAST_FLASH] = next.lastFlashMode.name
            p[Keys.LAST_RES] = next.lastVideoResolution.name
            p[Keys.LAST_FPS] = next.lastVideoFps.fps
            p[Keys.LAST_EV] = next.lastEvSteps
            p[Keys.ULTRA_STEADY] = next.ultraSteady
            p[Keys.PORTRAIT_BLUR] = next.portraitBlurStrength
            p[Keys.TIMELAPSE_INT] = next.timelapseIntervalSec
            p[Keys.SLOMO_FPS] = next.slomoFps
            p[Keys.DUAL_LAYOUT] = next.dualViewLayout.name
        }
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(raw: String?, fallback: T): T {
        if (raw.isNullOrEmpty()) return fallback
        return runCatching { enumValueOf<T>(raw) }.getOrDefault(fallback)
    }
}
