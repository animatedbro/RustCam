package com.example.rustcam.camera

import android.content.Context
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.params.DynamicRangeProfiles
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.media.MediaRecorder
import android.os.Build
import android.util.Range
import android.util.Size
import com.example.rustcam.model.DeviceCameraCapabilities
import com.example.rustcam.model.LensInfo
import com.example.rustcam.model.LensRole
import com.example.rustcam.model.VideoFps
import com.example.rustcam.model.VideoProfileOption
import com.example.rustcam.model.VideoResolution
import kotlin.math.atan2
import kotlin.math.hypot

object CameraCapabilityDiscovery {

    /**
     * Ultra-fast (< 5ms) lookup of the primary rear camera so live preview can open
     * immediately on cold start without waiting for full multi-camera/codec enumeration.
     */
    fun quickMainLens(context: Context): LensInfo? {
        val manager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val ids = runCatching { manager.cameraIdList }.getOrDefault(emptyArray())
        val primaryId = if (ids.contains("0")) "0" else ids.firstOrNull() ?: return null
        val chars = runCatching { manager.getCameraCharacteristics(primaryId) }.getOrNull() ?: return null
        val facing = chars.get(CameraCharacteristics.LENS_FACING)
        val caps = chars.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES) ?: IntArray(0)
        val isLogical = caps.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_LOGICAL_MULTI_CAMERA)
        return buildLensInfo(
            cameraId = primaryId,
            logicalParentId = null,
            isPhysical = !isLogical,
            isOpenableDirectly = true,
            isFront = facing == CameraCharacteristics.LENS_FACING_FRONT,
            chars = chars
        )
    }

    fun discover(context: Context): DeviceCameraCapabilities {
        val manager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val lenses = mutableListOf<LensInfo>()
        val summary = mutableListOf<String>()
        val seenIds = mutableSetOf<String>()

        val cameraIds = runCatching { manager.cameraIdList }.getOrDefault(emptyArray())
        val openableSet = cameraIds.toHashSet()
        for (id in cameraIds) {
            val chars = runCatching { manager.getCameraCharacteristics(id) }.getOrNull() ?: continue
            val facing = chars.get(CameraCharacteristics.LENS_FACING) ?: continue
            val isFront = facing == CameraCharacteristics.LENS_FACING_FRONT

            val caps = chars.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES) ?: IntArray(0)
            val isLogical = caps.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_LOGICAL_MULTI_CAMERA)

            if (seenIds.add(id)) {
                lenses += buildLensInfo(
                    cameraId = id,
                    logicalParentId = null,
                    isPhysical = !isLogical,
                    isOpenableDirectly = openableSet.contains(id),
                    isFront = isFront,
                    chars = chars
                )
            }

            if (isLogical) {
                val physicalIds = chars.physicalCameraIds
                for (pid in physicalIds) {
                    if (seenIds.add(pid)) {
                        val pChars = runCatching { manager.getCameraCharacteristics(pid) }.getOrNull() ?: continue
                        lenses += buildLensInfo(
                            cameraId = pid,
                            logicalParentId = id,
                            isPhysical = true,
                            isOpenableDirectly = openableSet.contains(pid),
                            isFront = isFront,
                            chars = pChars
                        )
                    }
                }
            }
        }

        // Concurrent camera pairs (API 30+)
        val concurrentPairs = mutableListOf<Pair<String, String>>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val sets = runCatching { manager.concurrentCameraIds }.getOrDefault(emptySet())
            for (set in sets) {
                val list = set.toList()
                if (list.size >= 2) {
                    concurrentPairs += list[0] to list[1]
                }
            }
        }

        val (hevcSupported, hlg10EncoderSupported) = checkEncoderCapabilities()
        val mainRear = lenses.firstOrNull { !it.isFront && it.role == LensRole.MAIN }
            ?: lenses.firstOrNull { !it.isFront }

        val videoProfiles = buildVideoProfiles(mainRear, hevcSupported)
        val slomoFps = mainRear?.highSpeedSizes
            ?.mapNotNull { it.second.upper }
            ?.distinct()
            ?.filter { it >= 120 }
            ?.sorted()
            ?: emptyList()

        summary += "Total discovered camera streams: ${lenses.size}"
        lenses.forEach { l ->
            summary += "${l.role.label} (ID=${l.cameraId}${if (l.isPhysical) ", phys" else ", logical"}): " +
                "~${l.focalLength35mmEq.toInt()}mm eq, " +
                "RAW=${l.supportsRaw}, Manual=${l.supportsManualSensor}, " +
                "HLG10=${l.supportsHlg10}, ZSL=${l.supportsZsl}"
        }
        summary += "HEVC Encoder: $hevcSupported | 10-bit HLG Encoder: $hlg10EncoderSupported"
        summary += "Concurrent Dual Camera Pairs: ${concurrentPairs.size}"

        return DeviceCameraCapabilities(
            lenses = lenses,
            concurrentPairs = concurrentPairs,
            supportsHevcEncoder = hevcSupported,
            supportsHlg10Encoder = hlg10EncoderSupported,
            videoProfiles = videoProfiles,
            slomoFpsOptions = slomoFps,
            hardwareSummaryLines = summary
        )
    }

    private fun buildLensInfo(
        cameraId: String,
        logicalParentId: String?,
        isPhysical: Boolean,
        isOpenableDirectly: Boolean,
        isFront: Boolean,
        chars: CameraCharacteristics
    ): LensInfo {
        val focalLengths = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
        val focalMm = focalLengths?.firstOrNull() ?: 4.7f
        val sensorSize = chars.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)
        val focal35Eq = if (sensorSize != null && sensorSize.width > 0f && sensorSize.height > 0f) {
            val sensorDiag = hypot(sensorSize.width.toDouble(), sensorSize.height.toDouble()).toFloat()
            val fullFrameDiag = 43.27f
            focalMm * (fullFrameDiag / sensorDiag)
        } else {
            focalMm * 5.2f
        }

        val role = when {
            isFront -> LensRole.FRONT
            focal35Eq < 20f -> LensRole.ULTRAWIDE
            focal35Eq > 45f -> LensRole.TELEPHOTO
            else -> LensRole.MAIN
        }

        val caps = chars.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES) ?: IntArray(0)
        val supportsManual = caps.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR)
        val supportsRaw = caps.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW)
        val supportsBurst = caps.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_BURST_CAPTURE)
        val supportsZsl = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            caps.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_PRIVATE_REPROCESSING) ||
                caps.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_YUV_REPROCESSING)
        } else false

        val supportsHlg10 = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val profiles = chars.get(CameraCharacteristics.REQUEST_AVAILABLE_DYNAMIC_RANGE_PROFILES)
            profiles?.supportedProfiles?.contains(DynamicRangeProfiles.HLG10) == true
        } else false

        val videoStabModes = chars.get(CameraCharacteristics.CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES) ?: IntArray(0)
        val supportsVideoStab = videoStabModes.contains(CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_ON)
        val supportsPreviewStab = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            videoStabModes.contains(CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_PREVIEW_STABILIZATION)
        } else false

        val distModes = chars.get(CameraCharacteristics.DISTORTION_CORRECTION_AVAILABLE_MODES) ?: IntArray(0)
        val supportsDistortion = distModes.contains(CameraMetadata.DISTORTION_CORRECTION_MODE_HIGH_QUALITY) ||
            distModes.contains(CameraMetadata.DISTORTION_CORRECTION_MODE_FAST)

        val map = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
        val jpegSizes = map?.getOutputSizes(ImageFormat.JPEG)?.toList()?.sortedByDescending { it.width * it.height } ?: emptyList()
        val videoSizes = map?.getOutputSizes(MediaRecorder::class.java)?.toList()?.sortedByDescending { it.width * it.height } ?: emptyList()

        val highSpeed = mutableListOf<Pair<Size, Range<Int>>>()
        if (map != null) {
            for (sz in map.highSpeedVideoSizes) {
                for (rng in map.getHighSpeedVideoFpsRangesFor(sz)) {
                    highSpeed += sz to rng
                }
            }
        }

        val zoomRange = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            chars.get(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE)
        } else null
        val maxDigital = chars.get(CameraCharacteristics.SCALER_AVAILABLE_MAX_DIGITAL_ZOOM) ?: 8f

        return LensInfo(
            cameraId = cameraId,
            logicalParentId = logicalParentId,
            isPhysical = isPhysical,
            isOpenableDirectly = isOpenableDirectly,
            isFront = isFront,
            role = role,
            focalLengthMm = focalMm,
            focalLength35mmEq = focal35Eq,
            minFocusDistanceDiopters = chars.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE) ?: 0f,
            hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true,
            supportsManualSensor = supportsManual,
            supportsRaw = supportsRaw,
            supportsBurst = supportsBurst,
            supportsHlg10 = supportsHlg10,
            supportsVideoStabilization = supportsVideoStab,
            supportsPreviewStabilization = supportsPreviewStab,
            supportsDistortionCorrection = supportsDistortion,
            supportsZsl = supportsZsl,
            aeCompensationRange = chars.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_RANGE) ?: Range(-12, 12),
            aeCompensationStep = chars.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_STEP)?.toFloat() ?: (1f / 6f),
            isoRange = chars.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE),
            exposureTimeRangeNs = chars.get(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE),
            maxZoomRatio = zoomRange?.upper ?: maxDigital,
            minZoomRatio = zoomRange?.lower ?: 1f,
            jpegSizes = jpegSizes,
            highSpeedSizes = highSpeed,
            videoSizes = videoSizes
        )
    }

    private fun checkEncoderCapabilities(): Pair<Boolean, Boolean> {
        var hasHevc = false
        var hasHlg10 = false
        val list = MediaCodecList(MediaCodecList.REGULAR_CODECS)
        for (info in list.codecInfos) {
            if (!info.isEncoder) continue
            if (info.supportedTypes.any { it.equals(MediaFormat.MIMETYPE_VIDEO_HEVC, ignoreCase = true) }) {
                hasHevc = true
                val caps = runCatching { info.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_HEVC) }.getOrNull()
                if (caps?.profileLevels?.any {
                        it.profile == MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10 ||
                            it.profile == MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10HDR10
                    } == true
                ) {
                    hasHlg10 = true
                }
            }
        }
        return hasHevc to hasHlg10
    }

    private fun buildVideoProfiles(mainLens: LensInfo?, hasHevc: Boolean): List<VideoProfileOption> {
        val out = mutableListOf<VideoProfileOption>()
        val sizes = mainLens?.videoSizes.orEmpty()
        val hs = mainLens?.highSpeedSizes.orEmpty()

        for (res in VideoResolution.entries) {
            val sizeSupported = sizes.any { it.width >= res.width && it.height >= res.height } ||
                res == VideoResolution.P480
            for (fps in VideoFps.entries) {
                if (!sizeSupported) {
                    out += VideoProfileOption(res, fps, false, "Resolution unsupported by sensor")
                    continue
                }
                when (fps) {
                    VideoFps.FPS_30 -> out += VideoProfileOption(res, fps, true)
                    VideoFps.FPS_60 -> {
                        val ok = sizes.any { it.width >= res.width && it.height >= res.height }
                        out += VideoProfileOption(
                            res,
                            fps,
                            ok,
                            if (ok) null else "60fps unsupported at ${res.label}"
                        )
                    }
                    VideoFps.FPS_120 -> {
                        val hsOk = hs.any { (sz, rng) ->
                            sz.width >= res.width && sz.height >= res.height && (rng.upper ?: 0) >= 120
                        }
                        val reason = when {
                            !hsOk && res == VideoResolution.UHD4K -> "4K120 not exposed in Camera2 high-speed map"
                            !hsOk -> "120fps not exposed for ${res.label}"
                            !hasHevc -> "Requires HEVC encoder"
                            else -> null
                        }
                        out += VideoProfileOption(res, fps, hsOk, reason)
                    }
                }
            }
        }
        return out
    }
}
