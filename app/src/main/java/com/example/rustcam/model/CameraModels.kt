package com.example.rustcam.model

import android.util.Range
import android.util.Size

enum class CameraMode(val label: String) {
    PHOTO("Photo"),
    PORTRAIT("Portrait"),
    NIGHT("Night"),
    ULTRAWIDE("Ultrawide"),
    TELESCOPE("Telescope"),
    MACRO("Macro"),
    PRO("Pro"),
    VIDEO("Video"),
    SLOMO("Slo-Mo"),
    TIMELAPSE("Time-Lapse"),
    DUAL_VIEW("Dual View")
}

enum class LensRole(val label: String) {
    ULTRAWIDE("0.6x"),
    MAIN("1x"),
    TELEPHOTO("3x"),
    FRONT("Front")
}

enum class FlashMode(val label: String) {
    OFF("Off"),
    AUTO("Auto"),
    ON("On"),
    TORCH("Torch")
}

enum class AudioMode(
    val label: String,
    val description: String,
    val mayInterruptMusicOnSomeOems: Boolean
) {
    STANDARD(
        "Standard",
        "Uses CAMCORDER mic without requesting audio focus so background music keeps playing.",
        false
    ),
    STEREO(
        "Stereo",
        "Dual-mic stereo capture via CAMCORDER without audio focus takeover.",
        false
    ),
    WIND_REDUCTION(
        "Wind Reduction",
        "Hardware/platform wind-filter routing when supported; preserves background music.",
        false
    ),
    VOICE_FOCUS(
        "Voice Focus",
        "Prioritizes front-facing/voice mic; on some OEM builds VOICE_RECOGNITION can pause music.",
        true
    ),
    ZOOM_IN_MIC(
        "Zoom-In Mic",
        "Directional mic gain coupled to zoom ratio via CAMCORDER; preserves background music.",
        false
    )
}

enum class VideoResolution(val label: String, val width: Int, val height: Int) {
    P480("480p", 854, 480),
    P720("720p", 1280, 720),
    P1080("1080p", 1920, 1080),
    UHD4K("4K", 3840, 2160)
}

enum class VideoFps(val fps: Int) {
    FPS_30(30),
    FPS_60(60),
    FPS_120(120)
}

enum class DualViewLayout(val label: String) {
    PIP("PiP"),
    SPLIT("Split")
}

data class VideoProfileOption(
    val resolution: VideoResolution,
    val fps: VideoFps,
    val supported: Boolean,
    val unsupportedReason: String? = null
)

data class LensInfo(
    val cameraId: String,
    val logicalParentId: String?,
    val isPhysical: Boolean,
    val isFront: Boolean,
    val role: LensRole,
    val focalLengthMm: Float,
    val focalLength35mmEq: Float,
    val minFocusDistanceDiopters: Float,
    val hasFlash: Boolean,
    val supportsManualSensor: Boolean,
    val supportsRaw: Boolean,
    val supportsBurst: Boolean,
    val supportsHlg10: Boolean,
    val supportsVideoStabilization: Boolean,
    val supportsPreviewStabilization: Boolean,
    val supportsDistortionCorrection: Boolean,
    val supportsZsl: Boolean,
    val aeCompensationRange: Range<Int>,
    val aeCompensationStep: Float,
    val isoRange: Range<Int>?,
    val exposureTimeRangeNs: Range<Long>?,
    val maxZoomRatio: Float,
    val minZoomRatio: Float,
    val jpegSizes: List<Size>,
    val highSpeedSizes: List<Pair<Size, Range<Int>>>,
    val videoSizes: List<Size>
)

data class DeviceCameraCapabilities(
    val lenses: List<LensInfo>,
    val concurrentPairs: List<Pair<String, String>>,
    val supportsHevcEncoder: Boolean,
    val supportsHlg10Encoder: Boolean,
    val videoProfiles: List<VideoProfileOption>,
    val slomoFpsOptions: List<Int>,
    val hardwareSummaryLines: List<String>
) {
    val hasUltrawide: Boolean get() = lenses.any { !it.isFront && it.role == LensRole.ULTRAWIDE }
    val hasTelephoto: Boolean get() = lenses.any { !it.isFront && it.role == LensRole.TELEPHOTO }
    val hasDualView: Boolean get() = concurrentPairs.isNotEmpty()
    val hasAnyHlg10: Boolean get() = lenses.any { it.supportsHlg10 } && supportsHlg10Encoder
}

enum class ThermalLevel(val label: String) {
    NOMINAL("Cool"),
    LIGHT("Warm"),
    MODERATE("Hot"),
    SEVERE("Throttled"),
    CRITICAL("Overheating")
}

data class ThermalPolicy(
    val level: ThermalLevel = ThermalLevel.NOMINAL,
    val headroom: Float = 1.0f,
    val histogramFps: Int = 20,
    val qrFps: Int = 8,
    val allowPeakingAndZebra: Boolean = true,
    val allowDirtyLensCheck: Boolean = true,
    val capPreviewResolution: Boolean = false,
    val warningMessage: String? = null
)

data class ProManualState(
    val isoAuto: Boolean = true,
    val iso: Int = 200,
    val shutterAuto: Boolean = true,
    val shutterNs: Long = 16_666_666L, // 1/60s
    val focusAuto: Boolean = true,
    val focusDistanceDiopters: Float = 0f,
    val wbAuto: Boolean = true,
    val wbKelvin: Int = 5500,
    val rawDng: Boolean = false,
    val showHistogram: Boolean = true,
    val showZebra: Boolean = false,
    val showPeaking: Boolean = false
)

data class QrScanResult(
    val rawText: String,
    val kind: QrKind
)

enum class QrKind { URL, WIFI, CONTACT, TEXT }

data class FocusReticleState(
    val normX: Float = 0.5f,
    val normY: Float = 0.5f,
    val visible: Boolean = false,
    val locked: Boolean = false,
    val trackingActive: Boolean = false,
    val trackingConfidence: Float = 0f
)

data class CameraSettings(
    val shutterSound: Boolean = true,
    val tenBitHlg: Boolean = false,
    val heifEnabled: Boolean = true,
    val hevcEnabled: Boolean = true,
    val qrScanningEnabled: Boolean = true,
    val audioMode: AudioMode = AudioMode.STANDARD,
    val focusLockEnabled: Boolean = false,
    val dirtyLensWarningEnabled: Boolean = true,
    val proAssistanceEnabled: Boolean = true,
    val preserveSettings: Boolean = true,
    val showGrid: Boolean = true,
    val showLevel: Boolean = true,
    val geotagEnabled: Boolean = false,
    val timerSeconds: Int = 0,
    val highResPhoto: Boolean = false,
    val saveSubfolder: String = "RustCam",
    val lastMode: CameraMode = CameraMode.PHOTO,
    val lastFlashMode: FlashMode = FlashMode.AUTO,
    val lastVideoResolution: VideoResolution = VideoResolution.UHD4K,
    val lastVideoFps: VideoFps = VideoFps.FPS_60,
    val lastEvSteps: Int = 0,
    val ultraSteady: Boolean = false,
    val portraitBlurStrength: Float = 0.65f,
    val timelapseIntervalSec: Float = 2.0f,
    val slomoFps: Int = 120,
    val dualViewLayout: DualViewLayout = DualViewLayout.PIP
)
