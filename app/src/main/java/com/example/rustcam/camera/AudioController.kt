package com.example.rustcam.camera

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaRecorder
import android.os.Build
import com.example.rustcam.model.AudioMode

/**
 * Configures video audio capture WITHOUT interrupting background music playback.
 *
 * CRITICAL RULES:
 * 1. NEVER call AudioManager.requestAudioFocus() or abandonAudioFocus() from this app.
 * 2. NEVER set AudioManager.mode = AudioManager.MODE_IN_COMMUNICATION or MODE_IN_CALL.
 * 3. NEVER alter or mute STREAM_MUSIC volume.
 *
 * OEM note: On some OxygenOS / ColorOS / AOSP builds, MediaRecorder.AudioSource.VOICE_RECOGNITION
 * or aggressive vendor wind-noise DSP profiles may trigger an internal audio policy duck/pause
 * on active media players. CAMCORDER and MIC do not request audio focus and keep music playing.
 */
class AudioController(private val context: Context) {

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    fun resolveAudioSource(mode: AudioMode): Int {
        return when (mode) {
            AudioMode.STANDARD -> MediaRecorder.AudioSource.CAMCORDER
            AudioMode.STEREO -> MediaRecorder.AudioSource.CAMCORDER
            AudioMode.WIND_REDUCTION -> MediaRecorder.AudioSource.CAMCORDER
            AudioMode.VOICE_FOCUS -> MediaRecorder.AudioSource.MIC
            AudioMode.ZOOM_IN_MIC -> MediaRecorder.AudioSource.CAMCORDER
        }
    }

    fun configureRecorder(recorder: MediaRecorder, mode: AudioMode, zoomRatio: Float) {
        recorder.setAudioSource(resolveAudioSource(mode))
        recorder.setAudioEncodingBitRate(if (mode == AudioMode.STEREO) 256_000 else 192_000)
        recorder.setAudioSamplingRate(48_000)
        recorder.setAudioChannels(if (mode == AudioMode.STEREO) 2 else 1)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val mics = audioManager.getDevices(AudioManager.GET_DEVICES_INPUTS)
            val preferred = when (mode) {
                AudioMode.VOICE_FOCUS -> mics.firstOrNull {
                    it.type == AudioDeviceInfo.TYPE_BUILTIN_MIC &&
                        it.address.contains("top", ignoreCase = true)
                }
                AudioMode.ZOOM_IN_MIC -> mics.firstOrNull {
                    it.type == AudioDeviceInfo.TYPE_BUILTIN_MIC &&
                        (it.address.contains("back", ignoreCase = true) || zoomRatio > 1.5f)
                }
                else -> mics.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_MIC }
            }
            if (preferred != null) {
                runCatching { recorder.setPreferredDevice(preferred) }
            }
        }
    }
}
