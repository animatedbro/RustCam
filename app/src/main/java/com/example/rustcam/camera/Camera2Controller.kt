package com.example.rustcam.camera

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.graphics.Rect
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraConstrainedHighSpeedCaptureSession
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureFailure
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import android.hardware.camera2.params.DynamicRangeProfiles
import android.hardware.camera2.params.MeteringRectangle
import android.hardware.camera2.params.OutputConfiguration
import android.hardware.camera2.params.RggbChannelVector
import android.hardware.camera2.params.SessionConfiguration
import android.location.Location
import android.media.Image
import android.media.ImageReader
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.ParcelFileDescriptor
import android.util.Range
import android.util.Size
import android.view.Surface
import com.example.rustcam.engine.FrameBufferPool
import com.example.rustcam.engine.NativeEngine
import com.example.rustcam.model.CameraMode
import com.example.rustcam.model.CameraSettings
import com.example.rustcam.model.DeviceCameraCapabilities
import com.example.rustcam.model.FlashMode
import com.example.rustcam.model.LensInfo
import com.example.rustcam.model.ProManualState
import com.example.rustcam.model.QrKind
import com.example.rustcam.model.QrScanResult
import com.example.rustcam.model.ThermalPolicy
import com.example.rustcam.model.VideoFps
import com.example.rustcam.model.VideoResolution
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt

class Camera2Controller(
    private val context: Context,
    private val mediaSaver: MediaSaver,
    private val audioController: AudioController,
    private val scope: CoroutineScope,
    private val callbacks: Callbacks
) {
    interface Callbacks {
        fun onHistogramUpdated(bins: IntArray)
        fun onOverlayBitmapUpdated(bitmap: Bitmap)
        fun onQrDetected(result: QrScanResult?)
        fun onDirtyLensDetected(confidence: Float)
        fun onSubjectTracked(normX: Float, normY: Float, confidence: Float)
        fun onNightProgress(current: Int, total: Int)
        fun onMediaSaved(uri: Uri)
        fun onError(message: String)
        fun onRecordingStateChanged(recording: Boolean, paused: Boolean)
    }

    private val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager

    private val cameraThread = HandlerThread("RustCam-Camera").apply { start() }
    private val cameraHandler = Handler(cameraThread.looper)
    private val cameraExecutor = Executor { runnable -> cameraHandler.post(runnable) }

    private val analysisThread = HandlerThread("RustCam-Analysis").apply { start() }
    private val analysisHandler = Handler(analysisThread.looper)

    private val analysisWidth = 320
    private val analysisHeight = 240
    private val bufferPool = FrameBufferPool(analysisWidth, analysisHeight)
    private val overlayBitmap: Bitmap =
        Bitmap.createBitmap(analysisWidth, analysisHeight, Bitmap.Config.ARGB_8888)

    private var cameraDevice: CameraDevice? = null
    private var secondaryDevice: CameraDevice? = null
    private var captureSession: CameraCaptureSession? = null
    private var secondarySession: CameraCaptureSession? = null
    private var previewSurface: Surface? = null
    private var secondaryPreviewSurface: Surface? = null

    private var analysisReader: ImageReader? = null
    private var jpegReader: ImageReader? = null
    private var rawReader: ImageReader? = null

    private var currentLens: LensInfo? = null
    private var currentChars: CameraCharacteristics? = null
    private var currentMode: CameraMode = CameraMode.PHOTO
    private var currentSettings: CameraSettings = CameraSettings()
    private var currentPro: ProManualState = ProManualState()
    private var currentThermal: ThermalPolicy = ThermalPolicy()
    private var currentZoomRatio: Float = 1.0f
    private var currentEvSteps: Int = 0
    private var isAeAfLocked: Boolean = false
    private var activeMeteringRegions: Array<MeteringRectangle>? = null
    private var isTripodStable: Boolean = false

    // Burst / Night / HDR accumulators
    private val burstFrames = mutableListOf<ByteArray>()
    private var burstTargetCount = 0
    private var burstKind = BurstKind.NONE
    private var lastCaptureResult: TotalCaptureResult? = null
    private var pendingRawImage: Image? = null

    // Video / Slo-Mo / Time-Lapse state
    private var mediaRecorder: MediaRecorder? = null
    private var pendingVideoUri: Uri? = null
    private var pendingVideoPfd: ParcelFileDescriptor? = null
    private var isRecording = false
    private var isRecordingPaused = false

    // Throttling timestamps (ms)
    private var lastHistMs = 0L
    private var lastOverlayMs = 0L
    private var lastQrMs = 0L
    private var lastDirtyMs = 0L
    private var lastTrackMs = 0L
    private var dirtyLensStreak = 0
    private val isAnalyzing = AtomicBoolean(false)
    private val rowScratch = ByteArray(analysisWidth)

    private val segmenter by lazy {
        val opts = SelfieSegmenterOptions.Builder()
            .setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE)
            .enableRawSizeMask()
            .build()
        Segmentation.getClient(opts)
    }

    private enum class BurstKind { NONE, NIGHT, HDR }

    fun updateThermalPolicy(policy: ThermalPolicy) {
        currentThermal = policy
    }

    fun updateMotionState(tripodStable: Boolean) {
        isTripodStable = tripodStable
    }

    fun updateSettings(settings: CameraSettings) {
        val prevRes = currentSettings.lastVideoResolution
        val prevFps = currentSettings.lastVideoFps
        val prevHlg = currentSettings.tenBitHlg
        val prevSteady = currentSettings.ultraSteady
        currentSettings = settings
        currentEvSteps = settings.lastEvSteps

        val needsSessionRebuild = (currentMode == CameraMode.VIDEO ||
            currentMode == CameraMode.SLOMO ||
            currentMode == CameraMode.TIMELAPSE) &&
            (prevRes != settings.lastVideoResolution ||
                prevFps != settings.lastVideoFps ||
                prevHlg != settings.tenBitHlg ||
                prevSteady != settings.ultraSteady)

        if (needsSessionRebuild && !isRecording) {
            recreateSession()
        } else {
            applyRepeatingRequest()
        }
    }

    fun updateProState(pro: ProManualState) {
        val rawChanged = currentPro.rawDng != pro.rawDng
        currentPro = pro
        if (rawChanged && currentMode == CameraMode.PRO) {
            recreateSession()
        } else {
            applyRepeatingRequest()
        }
    }

    @SuppressLint("MissingPermission")
    fun openCamera(
        lens: LensInfo,
        mode: CameraMode,
        primarySurface: Surface,
        secondarySurface: Surface?,
        capabilities: DeviceCameraCapabilities
    ) {
        previewSurface = primarySurface
        secondaryPreviewSurface = secondarySurface
        currentMode = mode
        currentZoomRatio = 1.0f.coerceIn(lens.minZoomRatio, lens.maxZoomRatio)

        val targetDeviceId = if (lens.isOpenableDirectly || lens.logicalParentId == null) {
            lens.cameraId
        } else {
            lens.logicalParentId
        }
        val sameDevice = cameraDevice?.id == targetDeviceId && cameraDevice != null
        currentLens = lens
        currentChars = runCatching { cameraManager.getCameraCharacteristics(lens.cameraId) }.getOrNull()

        if (sameDevice && mode != CameraMode.DUAL_VIEW) {
            // Fast warm mode/lens switch without reopening the camera hardware
            closeSecondaryCamera()
            recreateSession()
            return
        }

        closeCameraInternal()

        try {
            cameraManager.openCamera(
                targetDeviceId,
                cameraExecutor,
                object : CameraDevice.StateCallback() {
                    override fun onOpened(device: CameraDevice) {
                        cameraDevice = device
                        recreateSession()
                        if (mode == CameraMode.DUAL_VIEW && secondarySurface != null) {
                            openSecondaryDualCamera(capabilities, lens.cameraId, secondarySurface)
                        }
                    }

                    override fun onDisconnected(device: CameraDevice) {
                        device.close()
                        if (cameraDevice == device) cameraDevice = null
                    }

                    override fun onError(device: CameraDevice, error: Int) {
                        device.close()
                        if (cameraDevice == device) cameraDevice = null
                        callbacks.onError("Camera error ($error). Reconnecting...")
                    }
                }
            )
        } catch (e: SecurityException) {
            callbacks.onError("Camera permission required.")
        } catch (e: CameraAccessException) {
            callbacks.onError("Camera unavailable: ${e.message}")
        }
    }

    @SuppressLint("MissingPermission")
    private fun openSecondaryDualCamera(
        capabilities: DeviceCameraCapabilities,
        primaryId: String,
        surface: Surface
    ) {
        val pair = capabilities.concurrentPairs.firstOrNull {
            it.first == primaryId || it.second == primaryId
        } ?: return
        val secondaryId = if (pair.first == primaryId) pair.second else pair.first

        runCatching {
            cameraManager.openCamera(
                secondaryId,
                cameraExecutor,
                object : CameraDevice.StateCallback() {
                    override fun onOpened(device: CameraDevice) {
                        secondaryDevice = device
                        val outCfg = OutputConfiguration(surface)
                        val cfg = SessionConfiguration(
                            SessionConfiguration.SESSION_REGULAR,
                            listOf(outCfg),
                            cameraExecutor,
                            object : CameraCaptureSession.StateCallback() {
                                override fun onConfigured(session: CameraCaptureSession) {
                                    secondarySession = session
                                    val req = device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                                        addTarget(surface)
                                    }.build()
                                    runCatching { session.setRepeatingRequest(req, null, cameraHandler) }
                                }

                                override fun onConfigureFailed(session: CameraCaptureSession) {
                                    callbacks.onError("Dual View secondary stream failed to configure.")
                                }
                            }
                        )
                        device.createCaptureSession(cfg)
                    }

                    override fun onDisconnected(device: CameraDevice) {
                        device.close()
                        if (secondaryDevice == device) secondaryDevice = null
                    }

                    override fun onError(device: CameraDevice, error: Int) {
                        device.close()
                        if (secondaryDevice == device) secondaryDevice = null
                    }
                }
            )
        }
    }

    private fun closeSecondaryCamera() {
        runCatching { secondarySession?.close() }
        secondarySession = null
        runCatching { secondaryDevice?.close() }
        secondaryDevice = null
    }

    fun closeCamera() {
        cameraHandler.post {
            if (isRecording) stopVideoRecording(null)
            closeCameraInternal()
        }
    }

    private fun closeCameraInternal() {
        closeSecondaryCamera()
        runCatching { captureSession?.close() }
        captureSession = null
        runCatching { cameraDevice?.close() }
        cameraDevice = null
        runCatching { analysisReader?.close() }
        analysisReader = null
        runCatching { jpegReader?.close() }
        jpegReader = null
        runCatching { rawReader?.close() }
        rawReader = null
    }

    private fun recreateSession() {
        val device = cameraDevice ?: return
        val surface = previewSurface ?: return
        val lens = currentLens ?: return

        runCatching { captureSession?.close() }
        captureSession = null

        analysisReader?.close()
        analysisReader = ImageReader.newInstance(
            analysisWidth,
            analysisHeight,
            ImageFormat.YUV_420_888,
            3
        ).apply {
            setOnImageAvailableListener({ reader ->
                val img = reader.acquireLatestImage() ?: return@setOnImageAvailableListener
                processAnalysisImage(img)
            }, analysisHandler)
        }

        val physicalSubId = if (!lens.isOpenableDirectly && lens.logicalParentId != null) lens.cameraId else null
        val outputs = mutableListOf<OutputConfiguration>()
        val previewCfg = OutputConfiguration(surface).apply {
            if (physicalSubId != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                setPhysicalCameraId(physicalSubId)
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            currentSettings.tenBitHlg &&
            lens.supportsHlg10 &&
            (currentMode == CameraMode.VIDEO || currentMode == CameraMode.SLOMO)
        ) {
            previewCfg.dynamicRangeProfile = DynamicRangeProfiles.HLG10
        }
        outputs += previewCfg
        outputs += OutputConfiguration(analysisReader!!.surface).apply {
            if (physicalSubId != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                setPhysicalCameraId(physicalSubId)
            }
        }

        if (currentMode == CameraMode.SLOMO) {
            val hsEntry = lens.highSpeedSizes.firstOrNull { (_, rng) ->
                (rng.upper ?: 0) >= currentSettings.slomoFps
            } ?: lens.highSpeedSizes.firstOrNull()
            if (hsEntry != null) {
                val (sz, _) = hsEntry
                setupMediaRecorderForVideo(sz, currentSettings.slomoFps)
                val recSurface = mediaRecorder?.surface
                if (recSurface != null) {
                    runCatching {
                        device.createConstrainedHighSpeedCaptureSession(
                            listOf(surface, recSurface),
                            object : CameraCaptureSession.StateCallback() {
                                override fun onConfigured(session: CameraCaptureSession) {
                                    captureSession = session
                                    applyRepeatingRequest()
                                }

                                override fun onConfigureFailed(session: CameraCaptureSession) {
                                    callbacks.onError("Slo-Mo high-speed session failed.")
                                }
                            },
                            cameraHandler
                        )
                    }
                    return
                }
            }
        }

        val photoSize = pickPhotoSize(lens)
        jpegReader?.close()
        jpegReader = ImageReader.newInstance(photoSize.width, photoSize.height, ImageFormat.JPEG, 4).apply {
            setOnImageAvailableListener({ reader ->
                val img = reader.acquireNextImage() ?: return@setOnImageAvailableListener
                handleCapturedJpeg(img)
            }, analysisHandler)
        }
        outputs += OutputConfiguration(jpegReader!!.surface).apply {
            if (physicalSubId != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                setPhysicalCameraId(physicalSubId)
            }
        }

        if (currentMode == CameraMode.PRO && currentPro.rawDng && lens.supportsRaw) {
            val rawSize = currentChars
                ?.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
                ?.getOutputSizes(ImageFormat.RAW_SENSOR)
                ?.maxByOrNull { it.width * it.height }
            if (rawSize != null) {
                rawReader?.close()
                rawReader = ImageReader.newInstance(rawSize.width, rawSize.height, ImageFormat.RAW_SENSOR, 2).apply {
                    setOnImageAvailableListener({ reader ->
                        val img = reader.acquireNextImage() ?: return@setOnImageAvailableListener
                        val chars = currentChars
                        val res = lastCaptureResult
                        if (chars != null && res != null) {
                            mediaSaver.saveDngRaw(chars, res, img, currentSettings.saveSubfolder)
                            img.close()
                        } else {
                            pendingRawImage?.close()
                            pendingRawImage = img
                        }
                    }, analysisHandler)
                }
                outputs += OutputConfiguration(rawReader!!.surface)
            }
        }

        val sessionConfig = SessionConfiguration(
            SessionConfiguration.SESSION_REGULAR,
            outputs,
            cameraExecutor,
            object : CameraCaptureSession.StateCallback() {
                override fun onConfigured(session: CameraCaptureSession) {
                    captureSession = session
                    applyRepeatingRequest()
                }

                override fun onConfigureFailed(session: CameraCaptureSession) {
                    callbacks.onError("Camera session configuration failed.")
                }
            }
        )
        runCatching { device.createCaptureSession(sessionConfig) }
            .onFailure { callbacks.onError("Failed to create session: ${it.message}") }
    }

    private fun pickPhotoSize(lens: LensInfo): Size {
        val sizes = lens.jpegSizes
        if (sizes.isEmpty()) return Size(1920, 1080)
        return if (currentSettings.highResPhoto) {
            sizes.first()
        } else {
            // ~12MP binned output for fast ZSL and low noise
            sizes.firstOrNull { it.width * it.height <= 13_000_000 } ?: sizes.last()
        }
    }

    private fun applyRepeatingRequest() {
        val device = cameraDevice ?: return
        val session = captureSession ?: return
        val surface = previewSurface ?: return

        val template = when (currentMode) {
            CameraMode.VIDEO, CameraMode.TIMELAPSE -> CameraDevice.TEMPLATE_RECORD
            CameraMode.SLOMO -> CameraDevice.TEMPLATE_RECORD
            else -> CameraDevice.TEMPLATE_PREVIEW
        }

        val builder = runCatching { device.createCaptureRequest(template) }.getOrNull() ?: return
        builder.addTarget(surface)
        if (!isRecording) {
            if (hasAnyActiveAnalyzer()) {
                analysisReader?.surface?.let { builder.addTarget(it) }
            }
        } else {
            mediaRecorder?.surface?.let { builder.addTarget(it) }
        }

        applyCommonRequestParams(builder)

        runCatching {
            if (session is CameraConstrainedHighSpeedCaptureSession && currentMode == CameraMode.SLOMO) {
                val hsList = session.createHighSpeedRequestList(builder.build())
                session.setRepeatingBurst(hsList, null, cameraHandler)
            } else {
                session.setRepeatingRequest(builder.build(), null, cameraHandler)
            }
        }
    }

    private fun applyCommonRequestParams(builder: CaptureRequest.Builder) {
        val lens = currentLens ?: return

        // Zoom
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            builder.set(
                CaptureRequest.CONTROL_ZOOM_RATIO,
                currentZoomRatio.coerceIn(lens.minZoomRatio, lens.maxZoomRatio)
            )
        } else {
            val active = currentChars?.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE)
            if (active != null && currentZoomRatio > 1.0f) {
                val w = (active.width() / currentZoomRatio).roundToInt()
                val h = (active.height() / currentZoomRatio).roundToInt()
                val dx = (active.width() - w) / 2
                val dy = (active.height() - h) / 2
                builder.set(CaptureRequest.SCALER_CROP_REGION, Rect(dx, dy, dx + w, dy + h))
            }
        }

        // Distortion correction (especially for Ultrawide)
        if (lens.supportsDistortionCorrection) {
            builder.set(
                CaptureRequest.DISTORTION_CORRECTION_MODE,
                CameraMetadata.DISTORTION_CORRECTION_MODE_HIGH_QUALITY
            )
        }

        // Video & Preview stabilization
        if (currentSettings.ultraSteady &&
            (currentMode == CameraMode.VIDEO || currentMode == CameraMode.TIMELAPSE || currentMode == CameraMode.TELESCOPE)
        ) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && lens.supportsPreviewStabilization) {
                builder.set(
                    CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE,
                    CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_PREVIEW_STABILIZATION
                )
            } else if (lens.supportsVideoStabilization) {
                builder.set(
                    CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE,
                    CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_ON
                )
            }
        } else {
            builder.set(
                CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE,
                CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_OFF
            )
        }

        // Flash / Torch
        when (currentSettings.lastFlashMode) {
            FlashMode.OFF -> {
                builder.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
                builder.set(CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_OFF)
            }
            FlashMode.AUTO -> {
                builder.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON_AUTO_FLASH)
            }
            FlashMode.ON -> {
                builder.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON_ALWAYS_FLASH)
            }
            FlashMode.TORCH -> {
                builder.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
                builder.set(CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_TORCH)
            }
        }

        // Exposure compensation
        val evClamped = currentEvSteps.coerceIn(lens.aeCompensationRange.lower, lens.aeCompensationRange.upper)
        builder.set(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION, evClamped)

        // AE/AF lock & metering regions
        builder.set(CaptureRequest.CONTROL_AE_LOCK, isAeAfLocked)
        activeMeteringRegions?.let { regions ->
            builder.set(CaptureRequest.CONTROL_AF_REGIONS, regions)
            builder.set(CaptureRequest.CONTROL_AE_REGIONS, regions)
        }

        // Pro Manual overrides
        if (currentMode == CameraMode.PRO && lens.supportsManualSensor) {
            if (!currentPro.isoAuto || !currentPro.shutterAuto) {
                builder.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF)
                val iso = if (currentPro.isoAuto) 200 else currentPro.iso
                val exp = if (currentPro.shutterAuto) 16_666_666L else currentPro.shutterNs
                builder.set(CaptureRequest.SENSOR_SENSITIVITY, iso)
                builder.set(CaptureRequest.SENSOR_EXPOSURE_TIME, exp)
            }
            if (!currentPro.focusAuto) {
                builder.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF)
                builder.set(
                    CaptureRequest.LENS_FOCUS_DISTANCE,
                    currentPro.focusDistanceDiopters.coerceIn(0f, lens.minFocusDistanceDiopters)
                )
            } else {
                builder.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
            }
            if (!currentPro.wbAuto) {
                builder.set(CaptureRequest.CONTROL_AWB_MODE, CaptureRequest.CONTROL_AWB_MODE_OFF)
                builder.set(CaptureRequest.COLOR_CORRECTION_MODE, CaptureRequest.COLOR_CORRECTION_MODE_TRANSFORM_MATRIX)
                builder.set(CaptureRequest.COLOR_CORRECTION_GAINS, kelvinToRggb(currentPro.wbKelvin))
            } else {
                builder.set(CaptureRequest.CONTROL_AWB_MODE, CaptureRequest.CONTROL_AWB_MODE_AUTO)
            }
        } else {
            val afMode = if (currentMode == CameraMode.VIDEO || currentMode == CameraMode.TIMELAPSE) {
                CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO
            } else {
                CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE
            }
            builder.set(CaptureRequest.CONTROL_AF_MODE, afMode)
        }

        // Keep preview & video frame rate smooth instead of dropping to 15fps
        val fpsRanges = currentChars?.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)
        if (fpsRanges != null && fpsRanges.isNotEmpty()) {
            val targetFps = if (currentMode == CameraMode.VIDEO) currentSettings.lastVideoFps.fps else 30
            val bestRange = fpsRanges
                .filter { it.upper >= targetFps && it.lower >= 24 }
                .minByOrNull { it.upper - it.lower }
                ?: fpsRanges.maxByOrNull { it.upper }
            if (bestRange != null) {
                builder.set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, bestRange)
            }
        }

        // Hardware color effect for Mono / B&W filters when supported
        val availEffects = currentChars?.get(CameraCharacteristics.CONTROL_AVAILABLE_EFFECTS)
        if (availEffects != null) {
            val wantMono = currentSettings.activeFilter.name == "MONO" || currentSettings.activeFilter.name == "BW"
            if (wantMono && availEffects.contains(CameraMetadata.CONTROL_EFFECT_MODE_MONO)) {
                builder.set(CaptureRequest.CONTROL_EFFECT_MODE, CameraMetadata.CONTROL_EFFECT_MODE_MONO)
            } else if (availEffects.contains(CameraMetadata.CONTROL_EFFECT_MODE_OFF)) {
                builder.set(CaptureRequest.CONTROL_EFFECT_MODE, CameraMetadata.CONTROL_EFFECT_MODE_OFF)
            }
        }
    }

    private fun kelvinToRggb(kelvin: Int): RggbChannelVector {
        // Smooth physical approximation for 2500K - 8000K white balance gains
        val t = ((kelvin.coerceIn(2500, 8000) - 2500) / 5500f)
        val rGain = 1.25f + t * 1.15f
        val bGain = 2.35f - t * 1.15f
        return RggbChannelVector(rGain, 1.0f, 1.0f, bGain)
    }

    fun setZoomRatio(ratio: Float) {
        val lens = currentLens ?: return
        currentZoomRatio = ratio.coerceIn(lens.minZoomRatio, lens.maxZoomRatio)
        // Trigger an active AF lock/refocus cycle on the tapped region
        val device = cameraDevice
        val session = captureSession
        val surface = previewSurface
        if (device != null && session != null && surface != null) {
            runCatching {
                val trig = device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                    addTarget(surface)
                    applyCommonRequestParams(this)
                    set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_AUTO)
                    set(CaptureRequest.CONTROL_AF_TRIGGER, CameraMetadata.CONTROL_AF_TRIGGER_START)
                }
                session.capture(trig.build(), null, cameraHandler)
            }
        }
        applyRepeatingRequest()
    }

    fun setEvSteps(steps: Int) {
        currentEvSteps = steps
        applyRepeatingRequest()
    }

    fun tapToFocus(normX: Float, normY: Float, lockAeAf: Boolean) {
        val active = currentChars?.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE) ?: return
        val cx = (normX.coerceIn(0f, 1f) * active.width()).roundToInt()
        val cy = (normY.coerceIn(0f, 1f) * active.height()).roundToInt()
        val halfW = (active.width() * 0.08f).roundToInt()
        val halfH = (active.height() * 0.08f).roundToInt()
        val rect = Rect(
            (cx - halfW).coerceAtLeast(0),
            (cy - halfH).coerceAtLeast(0),
            (cx + halfW).coerceAtMost(active.width()),
            (cy + halfH).coerceAtMost(active.height())
        )
        activeMeteringRegions = arrayOf(MeteringRectangle(rect, MeteringRectangle.METERING_WEIGHT_MAX))
        isAeAfLocked = lockAeAf

        if (currentSettings.focusLockEnabled) {
            NativeEngine.nativeLockSubject(
                bufferPool.lumaBuffer,
                analysisWidth,
                analysisHeight,
                normX,
                normY
            )
        } else {
            NativeEngine.nativeClearSubject()
        }
        applyRepeatingRequest()
    }

    fun capturePhoto(location: Location?) {
        val device = cameraDevice ?: return
        val session = captureSession ?: return
        val jSurface = jpegReader?.surface ?: return

        mediaSaver.playShutterSound(currentSettings.shutterSound)

        when (currentMode) {
            CameraMode.NIGHT -> captureNightBurst(device, session, jSurface, location)
            CameraMode.PHOTO -> captureSingleOrHdr(device, session, jSurface, location)
            else -> captureSinglePhoto(device, session, jSurface, location)
        }
    }

    private fun captureSingleOrHdr(
        device: CameraDevice,
        session: CameraCaptureSession,
        jSurface: Surface,
        location: Location?
    ) {
        // Standard fast ZSL-template capture
        captureSinglePhoto(device, session, jSurface, location)
    }

    private fun captureSinglePhoto(
        device: CameraDevice,
        session: CameraCaptureSession,
        jSurface: Surface,
        location: Location?
    ) {
        val template = if (currentLens?.supportsZsl == true) {
            CameraDevice.TEMPLATE_ZERO_SHUTTER_LAG
        } else {
            CameraDevice.TEMPLATE_STILL_CAPTURE
        }
        val builder = runCatching { device.createCaptureRequest(template) }.getOrNull() ?: return
        builder.addTarget(jSurface)
        if (currentMode == CameraMode.PRO && currentPro.rawDng) {
            rawReader?.surface?.let { builder.addTarget(it) }
        }
        applyCommonRequestParams(builder)
        pendingLocation = location

        runCatching {
            session.capture(
                builder.build(),
                object : CameraCaptureSession.CaptureCallback() {
                    override fun onCaptureCompleted(
                        session: CameraCaptureSession,
                        request: CaptureRequest,
                        result: TotalCaptureResult
                    ) {
                        lastCaptureResult = result
                    }

                    override fun onCaptureFailed(
                        session: CameraCaptureSession,
                        request: CaptureRequest,
                        failure: CaptureFailure
                    ) {
                        callbacks.onError("Capture failed (${failure.reason}).")
                    }
                },
                cameraHandler
            )
        }
    }

    private fun captureNightBurst(
        device: CameraDevice,
        session: CameraCaptureSession,
        jSurface: Surface,
        location: Location?
    ) {
        val frameCount = if (isTripodStable) 12 else 6
        burstFrames.clear()
        burstTargetCount = frameCount
        burstKind = BurstKind.NIGHT
        pendingLocation = location
        callbacks.onNightProgress(0, frameCount)

        val requests = (0 until frameCount).mapNotNull { idx ->
            runCatching {
                device.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE).apply {
                    addTarget(jSurface)
                    applyCommonRequestParams(this)
                    val evOffset = if (idx % 3 == 2) 3 else 0
                    set(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION, currentEvSteps + evOffset)
                }.build()
            }.getOrNull()
        }
        if (requests.isNotEmpty()) {
            runCatching { session.captureBurst(requests, null, cameraHandler) }
        }
    }

    private var pendingLocation: Location? = null

    private fun handleCapturedJpeg(image: Image) {
        val buffer = image.planes[0].buffer
        val bytes = ByteArray(buffer.remaining())
        buffer.get(bytes)
        image.close()

        if (burstKind == BurstKind.NIGHT && burstTargetCount > 0) {
            burstFrames += bytes
            callbacks.onNightProgress(burstFrames.size, burstTargetCount)
            if (burstFrames.size >= burstTargetCount) {
                val captured = burstFrames.toList()
                burstFrames.clear()
                burstTargetCount = 0
                burstKind = BurstKind.NONE
                scope.launch(Dispatchers.Default) {
                    mergeAndSaveNight(captured, pendingLocation)
                }
            }
            return
        }

        if (currentMode == CameraMode.PORTRAIT) {
            scope.launch(Dispatchers.Default) {
                applyPortraitBokehAndSave(bytes, pendingLocation)
            }
            return
        }

        scope.launch(Dispatchers.IO) {
            mediaSaver.saveJpegOrHeifBytes(
                bytes,
                currentSettings,
                currentLens?.isFront == true,
                pendingLocation
            )?.let { callbacks.onMediaSaved(it) }
        }
    }

    private fun mergeAndSaveNight(frames: List<ByteArray>, location: Location?) {
        val firstBmp = BitmapFactory.decodeByteArray(frames.first(), 0, frames.first().size) ?: return
        // Downscale to max 2048px wide for fast mobile Night merge (< 1.2s)
        val scale = (2048f / firstBmp.width).coerceAtMost(1f)
        val w = (firstBmp.width * scale).roundToInt().coerceAtLeast(64)
        val h = (firstBmp.height * scale).roundToInt().coerceAtLeast(64)

        val directBuffers = frames.mapNotNull { jpg ->
            val raw = BitmapFactory.decodeByteArray(jpg, 0, jpg.size) ?: return@mapNotNull null
            val scaled = if (raw.width != w || raw.height != h) {
                Bitmap.createScaledBitmap(raw, w, h, true).also { raw.recycle() }
            } else raw
            val buf = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.nativeOrder())
            scaled.copyPixelsToBuffer(buf)
            scaled.recycle()
            buf
        }.toTypedArray()

        firstBmp.recycle()
        if (directBuffers.isEmpty()) return

        val outBuf = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.nativeOrder())
        NativeEngine.nativeMergeNightFrames(directBuffers, w, h, outBuf)

        val outBmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        outBuf.rewind()
        outBmp.copyPixelsFromBuffer(outBuf)
        mediaSaver.saveRgbaBitmap(outBmp, currentSettings, currentLens?.isFront == true, location)
            ?.let { callbacks.onMediaSaved(it) }
        outBmp.recycle()
    }

    private fun applyPortraitBokehAndSave(bytes: ByteArray, location: Location?) {
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return
        val inputImage = InputImage.fromBitmap(bmp, 0)
        segmenter.process(inputImage)
            .addOnSuccessListener { mask ->
                scope.launch(Dispatchers.Default) {
                    val w = bmp.width
                    val h = bmp.height
                    val rgbaBuf = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.nativeOrder())
                    bmp.copyPixelsToBuffer(rgbaBuf)

                    val mw = mask.width
                    val mh = mask.height
                    val floatMask = mask.buffer
                    floatMask.rewind()
                    val byteMask = ByteBuffer.allocateDirect(mw * mh).order(ByteOrder.nativeOrder())
                    for (i in 0 until (mw * mh)) {
                        val conf = (floatMask.float * 255f).roundToInt().coerceIn(0, 255)
                        byteMask.put(conf.toByte())
                    }
                    byteMask.rewind()

                    NativeEngine.nativeApplyPortraitBokeh(
                        rgbaBuf,
                        w,
                        h,
                        byteMask,
                        mw,
                        mh,
                        currentSettings.portraitBlurStrength
                    )

                    rgbaBuf.rewind()
                    bmp.copyPixelsFromBuffer(rgbaBuf)
                    mediaSaver.saveRgbaBitmap(bmp, currentSettings, currentLens?.isFront == true, location)
                        ?.let { callbacks.onMediaSaved(it) }
                    bmp.recycle()
                }
            }
            .addOnFailureListener {
                scope.launch(Dispatchers.IO) {
                    mediaSaver.saveRgbaBitmap(bmp, currentSettings, currentLens?.isFront == true, location)
                        ?.let { callbacks.onMediaSaved(it) }
                    bmp.recycle()
                }
            }
    }

    fun startVideoRecording() {
        if (isRecording) return
        val lens = currentLens ?: return
        val res = currentSettings.lastVideoResolution
        val fps = if (currentMode == CameraMode.SLOMO) currentSettings.slomoFps else currentSettings.lastVideoFps.fps
        val targetSize = Size(res.width, res.height)

        if (currentMode != CameraMode.SLOMO) {
            setupMediaRecorderForVideo(targetSize, fps)
        }

        val device = cameraDevice ?: return
        val surface = previewSurface ?: return
        val recSurface = mediaRecorder?.surface ?: return

        mediaSaver.playVideoStartSound(currentSettings.shutterSound)

        runCatching {
            if (currentMode == CameraMode.SLOMO && captureSession is CameraConstrainedHighSpeedCaptureSession) {
                mediaRecorder?.start()
                isRecording = true
                isRecordingPaused = false
                callbacks.onRecordingStateChanged(recording = true, paused = false)
            } else {
                captureSession?.close()
                val outputs = listOf(OutputConfiguration(surface), OutputConfiguration(recSurface))
                val cfg = SessionConfiguration(
                    SessionConfiguration.SESSION_REGULAR,
                    outputs,
                    cameraExecutor,
                    object : CameraCaptureSession.StateCallback() {
                        override fun onConfigured(session: CameraCaptureSession) {
                            captureSession = session
                            val req = device.createCaptureRequest(CameraDevice.TEMPLATE_RECORD).apply {
                                addTarget(surface)
                                addTarget(recSurface)
                                applyCommonRequestParams(this)
                                set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, Range(fps, fps))
                            }.build()
                            runCatching {
                                session.setRepeatingRequest(req, null, cameraHandler)
                                mediaRecorder?.start()
                                isRecording = true
                                isRecordingPaused = false
                                callbacks.onRecordingStateChanged(recording = true, paused = false)
                            }.onFailure {
                                callbacks.onError("Could not start recording: ${it.message}")
                            }
                        }

                        override fun onConfigureFailed(session: CameraCaptureSession) {
                            callbacks.onError("Video session configure failed.")
                        }
                    }
                )
                device.createCaptureSession(cfg)
            }
        }
    }

    fun togglePauseRecording() {
        if (!isRecording) return
        runCatching {
            if (isRecordingPaused) {
                mediaRecorder?.resume()
                isRecordingPaused = false
            } else {
                mediaRecorder?.pause()
                isRecordingPaused = true
            }
            callbacks.onRecordingStateChanged(isRecording, isRecordingPaused)
        }
    }

    fun stopVideoRecording(location: Location?) {
        if (!isRecording) return
        isRecording = false
        isRecordingPaused = false
        callbacks.onRecordingStateChanged(recording = false, paused = false)
        mediaSaver.playVideoStopSound(currentSettings.shutterSound)

        runCatching { mediaRecorder?.stop() }
        runCatching { mediaRecorder?.reset() }
        runCatching { mediaRecorder?.release() }
        mediaRecorder = null
        runCatching { pendingVideoPfd?.close() }
        pendingVideoPfd = null

        pendingVideoUri?.let { uri ->
            mediaSaver.finalizePendingVideo(uri)
            callbacks.onMediaSaved(uri)
        }
        pendingVideoUri = null
        recreateSession()
    }

    private fun setupMediaRecorderForVideo(size: Size, fps: Int) {
        val (uri, _) = mediaSaver.createPendingVideoUri(currentSettings.saveSubfolder) ?: return
        val pfd = context.contentResolver.openFileDescriptor(uri, "w") ?: return
        pendingVideoUri = uri
        pendingVideoPfd = pfd

        val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }

        // Audio configured without AudioFocus so background music never stops
        if (currentMode != CameraMode.TIMELAPSE && currentMode != CameraMode.SLOMO) {
            audioController.configureRecorder(recorder, currentSettings.audioMode, currentZoomRatio)
        }

        recorder.setVideoSource(MediaRecorder.VideoSource.SURFACE)
        recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        recorder.setOutputFile(pfd.fileDescriptor)
        recorder.setVideoSize(size.width, size.height)
        recorder.setVideoFrameRate(fps)
        recorder.setVideoEncodingBitRate(computeBitrate(size, fps))

        val useHevc = currentSettings.hevcEnabled || currentSettings.tenBitHlg || fps >= 120
        recorder.setVideoEncoder(
            if (useHevc) MediaRecorder.VideoEncoder.HEVC else MediaRecorder.VideoEncoder.H264
        )
        if (currentMode == CameraMode.TIMELAPSE) {
            val captureFps = 1.0 / currentSettings.timelapseIntervalSec.coerceAtLeast(0.5f)
            recorder.setCaptureRate(captureFps)
        }

        runCatching { recorder.prepare() }.onFailure {
            callbacks.onError("MediaRecorder prepare failed: ${it.message}")
        }
        mediaRecorder = recorder
    }

    private fun computeBitrate(size: Size, fps: Int): Int {
        val base = when {
            size.width >= 3840 -> 45_000_000
            size.width >= 1920 -> 18_000_000
            size.width >= 1280 -> 10_000_000
            else -> 4_500_000
        }
        return if (fps >= 60) (base * 1.45f).roundToInt() else base
    }

    private fun hasAnyActiveAnalyzer(): Boolean {
        val policy = currentThermal
        val wantHist = currentMode == CameraMode.PRO && currentPro.showHistogram && policy.histogramFps > 0
        val wantPeaking = (currentMode == CameraMode.PRO && currentPro.showPeaking) || currentMode == CameraMode.MACRO
        val wantZebra = currentMode == CameraMode.PRO && currentPro.showZebra
        val wantOverlay = (wantPeaking || wantZebra) && policy.allowPeakingAndZebra
        val wantQr = currentSettings.qrScanningEnabled && policy.qrFps > 0
        val wantDirty = currentSettings.dirtyLensWarningEnabled && policy.allowDirtyLensCheck
        val wantTrack = currentSettings.focusLockEnabled
        return wantHist || wantOverlay || wantQr || wantDirty || wantTrack
    }

    private fun processAnalysisImage(image: Image) {
        if (!isAnalyzing.compareAndSet(false, true)) {
            image.close()
            return
        }
        try {
            val now = System.currentTimeMillis()
            val policy = currentThermal

            val dueHist = currentMode == CameraMode.PRO && currentPro.showHistogram && policy.histogramFps > 0 &&
                (now - lastHistMs >= 1000L / policy.histogramFps)
            val wantPeaking = (currentMode == CameraMode.PRO && currentPro.showPeaking) ||
                currentMode == CameraMode.MACRO
            val wantZebra = currentMode == CameraMode.PRO && currentPro.showZebra
            val dueOverlay = (wantPeaking || wantZebra) && policy.allowPeakingAndZebra &&
                (now - lastOverlayMs >= 66L)
            val dueQr = currentSettings.qrScanningEnabled && policy.qrFps > 0 &&
                (now - lastQrMs >= 1000L / policy.qrFps)
            val dueDirty = currentSettings.dirtyLensWarningEnabled && policy.allowDirtyLensCheck &&
                (now - lastDirtyMs >= 3500L)
            val dueTrack = currentSettings.focusLockEnabled && (now - lastTrackMs >= 50L)

            if (!dueHist && !dueOverlay && !dueQr && !dueDirty && !dueTrack) {
                image.close()
                return
            }

            val yPlane = image.planes[0]
            val yBuf = yPlane.buffer
            val rowStride = yPlane.rowStride
            val pixelStride = yPlane.pixelStride

            val dst = bufferPool.lumaBuffer
            dst.rewind()
            if (rowStride == analysisWidth && pixelStride == 1) {
                yBuf.rewind()
                val limit = yBuf.remaining().coerceAtMost(bufferPool.lumaSize)
                val slice = yBuf.slice()
                slice.limit(limit)
                dst.put(slice)
            } else if (pixelStride == 1) {
                for (row in 0 until analysisHeight) {
                    yBuf.position(row * rowStride)
                    yBuf.get(rowScratch, 0, analysisWidth)
                    dst.put(rowScratch, 0, analysisWidth)
                }
            } else {
                for (row in 0 until analysisHeight) {
                    val rowStart = row * rowStride
                    for (col in 0 until analysisWidth) {
                        dst.put(yBuf.get(rowStart + col * pixelStride))
                    }
                }
            }
            dst.rewind()
            image.close()

            // 1. Histogram (Pro mode)
            if (dueHist) {
                lastHistMs = now
                NativeEngine.nativeComputeHistogram(dst, bufferPool.lumaSize, bufferPool.histogramBins)
                callbacks.onHistogramUpdated(bufferPool.histogramBins)
            }

            // 2. Focus Peaking & Zebra (Pro & Macro)
            if (dueOverlay) {
                lastOverlayMs = now
                bufferPool.overlayRgbaBuffer.rewind()
                NativeEngine.nativeComputeOverlays(
                    dst,
                    analysisWidth,
                    analysisHeight,
                    wantPeaking,
                    110,
                    wantZebra,
                    240,
                    bufferPool.overlayRgbaBuffer
                )
                bufferPool.overlayRgbaBuffer.rewind()
                overlayBitmap.copyPixelsFromBuffer(bufferPool.overlayRgbaBuffer)
                callbacks.onOverlayBitmapUpdated(overlayBitmap)
            }

            // 3. QR code scanning (throttled; 0 CPU cost when disabled)
            if (dueQr) {
                lastQrMs = now
                val decoded = NativeEngine.nativeDecodeQr(dst, analysisWidth, analysisHeight)
                if (!decoded.isNullOrEmpty()) {
                    callbacks.onQrDetected(classifyQr(decoded))
                }
            }

            // 4. Dirty lens check (every ~3.5 seconds when enabled)
            if (dueDirty) {
                lastDirtyMs = now
                val score = NativeEngine.nativeCheckDirtyLens(dst, analysisWidth, analysisHeight)
                if (score > 0.68f) {
                    dirtyLensStreak++
                    if (dirtyLensStreak >= 2) {
                        callbacks.onDirtyLensDetected(score)
                    }
                } else {
                    dirtyLensStreak = 0
                }
            }

            // 5. Focus Lock subject tracking
            if (dueTrack) {
                lastTrackMs = now
                if (NativeEngine.nativeTrackSubject(dst, analysisWidth, analysisHeight, bufferPool.trackingRegion)) {
                    val cx = bufferPool.trackingRegion[0]
                    val cy = bufferPool.trackingRegion[1]
                    val conf = bufferPool.trackingRegion[4]
                    callbacks.onSubjectTracked(cx, cy, conf)
                    updateMeteringFromTracker(cx, cy)
                }
            }
        } catch (_: Throwable) {
            runCatching { image.close() }
        } finally {
            isAnalyzing.set(false)
        }
    }

    private fun updateMeteringFromTracker(normX: Float, normY: Float) {
        val active = currentChars?.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE) ?: return
        val cx = (normX.coerceIn(0f, 1f) * active.width()).roundToInt()
        val cy = (normY.coerceIn(0f, 1f) * active.height()).roundToInt()
        val half = (active.width() * 0.07f).roundToInt()
        val rect = Rect(
            (cx - half).coerceAtLeast(0),
            (cy - half).coerceAtLeast(0),
            (cx + half).coerceAtMost(active.width()),
            (cy + half).coerceAtMost(active.height())
        )
        activeMeteringRegions = arrayOf(MeteringRectangle(rect, MeteringRectangle.METERING_WEIGHT_MAX))
        applyRepeatingRequest()
    }

    private fun classifyQr(text: String): QrScanResult {
        val kind = when {
            text.startsWith("http://", true) || text.startsWith("https://", true) -> QrKind.URL
            text.startsWith("WIFI:", true) -> QrKind.WIFI
            text.startsWith("BEGIN:VCARD", true) || text.startsWith("MECARD:", true) -> QrKind.CONTACT
            else -> QrKind.TEXT
        }
        return QrScanResult(text, kind)
    }

    fun release() {
        closeCamera()
        cameraThread.quitSafely()
        analysisThread.quitSafely()
    }
}
