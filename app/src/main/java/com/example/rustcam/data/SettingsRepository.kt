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
import com.example.rustcam.model.AudioMode
import com.example.rustcam.model.CameraMode
import com.example.rustcam.model.CameraSettings
import com.example.rustcam.model.DualViewLayout
import com.example.rustcam.model.FlashMode
import com.example.rustcam.model.VideoFps
import com.example.rustcam.model.VideoResolution
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "rustcam_settings")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val SHUTTER_SOUND = booleanPreferencesKey("shutter_sound")
        val TEN_BIT_HLG = booleanPreferencesKey("ten_bit_hlg")
        val HEIF = booleanPreferencesKey("heif_enabled")
        val HEVC = booleanPreferencesKey("hevc_enabled")
        val QR_SCAN = booleanPreferencesKey("qr_scan")
        val AUDIO_MODE = stringPreferencesKey("audio_mode")
        val FOCUS_LOCK = booleanPreferencesKey("focus_lock")
        val DIRTY_LENS = booleanPreferencesKey("dirty_lens_warning")
        val PRO_ASSIST = booleanPreferencesKey("pro_assistance")
        val PRESERVE = booleanPreferencesKey("preserve_settings")
        val GRID = booleanPreferencesKey("show_grid")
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
        CameraSettings(
            shutterSound = p[Keys.SHUTTER_SOUND] ?: true,
            tenBitHlg = p[Keys.TEN_BIT_HLG] ?: false,
            heifEnabled = p[Keys.HEIF] ?: true,
            hevcEnabled = p[Keys.HEVC] ?: true,
            qrScanningEnabled = p[Keys.QR_SCAN] ?: true,
            audioMode = runCatching { AudioMode.valueOf(p[Keys.AUDIO_MODE] ?: "") }
                .getOrDefault(AudioMode.STANDARD),
            focusLockEnabled = p[Keys.FOCUS_LOCK] ?: false,
            dirtyLensWarningEnabled = p[Keys.DIRTY_LENS] ?: true,
            proAssistanceEnabled = p[Keys.PRO_ASSIST] ?: true,
            preserveSettings = preserve,
            showGrid = if (preserve) p[Keys.GRID] ?: true else true,
            showLevel = if (preserve) p[Keys.LEVEL] ?: true else true,
            geotagEnabled = p[Keys.GEOTAG] ?: false,
            timerSeconds = if (preserve) p[Keys.TIMER] ?: 0 else 0,
            highResPhoto = p[Keys.HIGH_RES] ?: false,
            saveSubfolder = p[Keys.SAVE_SUBFOLDER] ?: "RustCam",
            lastMode = if (preserve) {
                runCatching { CameraMode.valueOf(p[Keys.LAST_MODE] ?: "") }.getOrDefault(CameraMode.PHOTO)
            } else CameraMode.PHOTO,
            lastFlashMode = if (preserve) {
                runCatching { FlashMode.valueOf(p[Keys.LAST_FLASH] ?: "") }.getOrDefault(FlashMode.AUTO)
            } else FlashMode.AUTO,
            lastVideoResolution = if (preserve) {
                runCatching { VideoResolution.valueOf(p[Keys.LAST_RES] ?: "") }.getOrDefault(VideoResolution.UHD4K)
            } else VideoResolution.UHD4K,
            lastVideoFps = if (preserve) {
                val f = p[Keys.LAST_FPS] ?: 60
                VideoFps.entries.firstOrNull { it.fps == f } ?: VideoFps.FPS_60
            } else VideoFps.FPS_60,
            lastEvSteps = if (preserve) p[Keys.LAST_EV] ?: 0 else 0,
            ultraSteady = if (preserve) p[Keys.ULTRA_STEADY] ?: false else false,
            portraitBlurStrength = p[Keys.PORTRAIT_BLUR] ?: 0.65f,
            timelapseIntervalSec = p[Keys.TIMELAPSE_INT] ?: 2.0f,
            slomoFps = p[Keys.SLOMO_FPS] ?: 120,
            dualViewLayout = runCatching { DualViewLayout.valueOf(p[Keys.DUAL_LAYOUT] ?: "") }
                .getOrDefault(DualViewLayout.PIP)
        )
    }

    suspend fun update(transform: (CameraSettings) -> CameraSettings) {
        context.dataStore.edit { p ->
            val current = CameraSettings(
                shutterSound = p[Keys.SHUTTER_SOUND] ?: true,
                tenBitHlg = p[Keys.TEN_BIT_HLG] ?: false,
                heifEnabled = p[Keys.HEIF] ?: true,
                hevcEnabled = p[Keys.HEVC] ?: true,
                qrScanningEnabled = p[Keys.QR_SCAN] ?: true,
                audioMode = runCatching { AudioMode.valueOf(p[Keys.AUDIO_MODE] ?: "") }
                    .getOrDefault(AudioMode.STANDARD),
                focusLockEnabled = p[Keys.FOCUS_LOCK] ?: false,
                dirtyLensWarningEnabled = p[Keys.DIRTY_LENS] ?: true,
                proAssistanceEnabled = p[Keys.PRO_ASSIST] ?: true,
                preserveSettings = p[Keys.PRESERVE] ?: true,
                showGrid = p[Keys.GRID] ?: true,
                showLevel = p[Keys.LEVEL] ?: true,
                geotagEnabled = p[Keys.GEOTAG] ?: false,
                timerSeconds = p[Keys.TIMER] ?: 0,
                highResPhoto = p[Keys.HIGH_RES] ?: false,
                saveSubfolder = p[Keys.SAVE_SUBFOLDER] ?: "RustCam",
                lastMode = runCatching { CameraMode.valueOf(p[Keys.LAST_MODE] ?: "") }
                    .getOrDefault(CameraMode.PHOTO),
                lastFlashMode = runCatching { FlashMode.valueOf(p[Keys.LAST_FLASH] ?: "") }
                    .getOrDefault(FlashMode.AUTO),
                lastVideoResolution = runCatching { VideoResolution.valueOf(p[Keys.LAST_RES] ?: "") }
                    .getOrDefault(VideoResolution.UHD4K),
                lastVideoFps = VideoFps.entries.firstOrNull { it.fps == (p[Keys.LAST_FPS] ?: 60) }
                    ?: VideoFps.FPS_60,
                lastEvSteps = p[Keys.LAST_EV] ?: 0,
                ultraSteady = p[Keys.ULTRA_STEADY] ?: false,
                portraitBlurStrength = p[Keys.PORTRAIT_BLUR] ?: 0.65f,
                timelapseIntervalSec = p[Keys.TIMELAPSE_INT] ?: 2.0f,
                slomoFps = p[Keys.SLOMO_FPS] ?: 120,
                dualViewLayout = runCatching { DualViewLayout.valueOf(p[Keys.DUAL_LAYOUT] ?: "") }
                    .getOrDefault(DualViewLayout.PIP)
            )
            val next = transform(current)
            p[Keys.SHUTTER_SOUND] = next.shutterSound
            p[Keys.TEN_BIT_HLG] = next.tenBitHlg
            p[Keys.HEIF] = next.heifEnabled
            p[Keys.HEVC] = next.hevcEnabled
            p[Keys.QR_SCAN] = next.qrScanningEnabled
            p[Keys.AUDIO_MODE] = next.audioMode.name
            p[Keys.FOCUS_LOCK] = next.focusLockEnabled
            p[Keys.DIRTY_LENS] = next.dirtyLensWarningEnabled
            p[Keys.PRO_ASSIST] = next.proAssistanceEnabled
            p[Keys.PRESERVE] = next.preserveSettings
            p[Keys.GRID] = next.showGrid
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
}
