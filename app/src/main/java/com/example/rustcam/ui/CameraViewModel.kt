package com.example.rustcam.ui

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.os.Environment
import android.os.StatFs
import android.view.Surface
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.rustcam.camera.AudioController
import com.example.rustcam.camera.Camera2Controller
import com.example.rustcam.camera.CameraCapabilityDiscovery
import com.example.rustcam.camera.MediaSaver
import com.example.rustcam.camera.ThermalMonitor
import com.example.rustcam.data.SettingsRepository
import com.example.rustcam.model.CameraMode
import com.example.rustcam.model.CameraSettings
import com.example.rustcam.model.DeviceCameraCapabilities
import com.example.rustcam.model.FocusReticleState
import com.example.rustcam.model.LensInfo
import com.example.rustcam.model.LensRole
import com.example.rustcam.model.ProManualState
import com.example.rustcam.model.QrScanResult
import com.example.rustcam.model.ShutterHoldAction
import com.example.rustcam.model.ThermalLevel
import com.example.rustcam.model.ThermalPolicy
import com.example.rustcam.model.VolumeButtonAction
import com.example.rustcam.sensors.MotionState
import com.example.rustcam.sensors.SensorMonitor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@Immutable
data class CameraUiState(
    val capabilities: DeviceCameraCapabilities? = null,
    val availableModes: List<CameraMode> = listOf(
        CameraMode.NIGHT,
        CameraMode.VIDEO,
        CameraMode.PHOTO,
        CameraMode.PORTRAIT
    ),
    val currentMode: CameraMode = CameraMode.PHOTO,
    val activeLens: LensInfo? = null,
    val useFrontCamera: Boolean = false,
    val zoomRatio: Float = 1.0f,
    val settings: CameraSettings = CameraSettings(),
    val proState: ProManualState = ProManualState(),
    val thermalPolicy: ThermalPolicy = ThermalPolicy(),
    val focusReticle: FocusReticleState = FocusReticleState(),
    val qrResult: QrScanResult? = null,
    val showDirtyLensBanner: Boolean = false,
    val dirtyLensDismissed: Boolean = false,
    val nightProgress: Pair<Int, Int>? = null,
    val timerRemainingSec: Int = 0,
    val isRecording: Boolean = false,
    val isRecordingPaused: Boolean = false,
    val recordingElapsedSec: Long = 0L,
    val estimatedStorageMinutes: Long = 0L,
    val lastSavedUri: Uri? = null,
    val errorBanner: String? = null
) {
    /**
     * Only display a thermal warning when it is actually relevant to the current mode
     * (e.g. SEVERE/CRITICAL throttling, or MODERATE when Pro/Macro overlays are active).
     */
    val visibleThermalWarning: String?
        get() {
            val msg = thermalPolicy.warningMessage ?: return null
            return when (thermalPolicy.level) {
                ThermalLevel.SEVERE, ThermalLevel.CRITICAL -> msg
                ThermalLevel.MODERATE -> {
                    val usingOverlays = (currentMode == CameraMode.PRO && (proState.showPeaking || proState.showZebra)) ||
                        currentMode == CameraMode.MACRO
                    if (usingOverlays) msg else null
                }
                else -> null
            }
        }
}

class CameraViewModel(application: Application) : AndroidViewModel(application) {

    private val settingsRepo = SettingsRepository(application)
    private val mediaSaver = MediaSaver(application)
    private val audioController = AudioController(application)
    private val thermalMonitor = ThermalMonitor(application)
    private val sensorMonitor = SensorMonitor(application)

    private val _uiState = MutableStateFlow(CameraUiState())
    val uiState: StateFlow<CameraUiState> = _uiState.asStateFlow()

    // Decoupled high-frequency streams so sensor/histogram/overlay ticks never recompose CameraScreen
    private val _motionState = MutableStateFlow(MotionState())
    val motionState: StateFlow<MotionState> = _motionState.asStateFlow()

    private val _histogram = MutableStateFlow(IntArray(256))
    val histogram: StateFlow<IntArray> = _histogram.asStateFlow()

    private val _overlayFrame = MutableStateFlow<Pair<Bitmap?, Long>>(null to 0L)
    val overlayFrame: StateFlow<Pair<Bitmap?, Long>> = _overlayFrame.asStateFlow()

    private val _capturePulseTick = MutableStateFlow(0L)
    val capturePulseTick: StateFlow<Long> = _capturePulseTick.asStateFlow()

    private val _switchingCamera = MutableStateFlow(false)
    val switchingCamera: StateFlow<Boolean> = _switchingCamera.asStateFlow()
    private var switchVeilJob: Job? = null

    private var primarySurface: Surface? = null
    private var secondarySurface: Surface? = null
    private var quickMainLens: LensInfo? = null
    private var lastOpenedKey: String? = null
    private var recordingTimerJob: Job? = null
    private var countdownJob: Job? = null
    private var burstJob: Job? = null

    private val controller = Camera2Controller(
        context = application,
        mediaSaver = mediaSaver,
        audioController = audioController,
        scope = viewModelScope,
        callbacks = object : Camera2Controller.Callbacks {
            override fun onHistogramUpdated(bins: IntArray) {
                _histogram.value = bins.copyOf()
            }

            override fun onOverlayBitmapUpdated(bitmap: Bitmap) {
                _overlayFrame.value = bitmap to (_overlayFrame.value.second + 1L)
            }

            override fun onQrDetected(result: QrScanResult?) {
                _uiState.value = _uiState.value.copy(qrResult = result)
            }

            override fun onDirtyLensDetected(confidence: Float) {
                if (!_uiState.value.dirtyLensDismissed) {
                    _uiState.value = _uiState.value.copy(showDirtyLensBanner = true)
                }
            }

            override fun onSubjectTracked(normX: Float, normY: Float, confidence: Float) {
                _uiState.value = _uiState.value.copy(
                    focusReticle = _uiState.value.focusReticle.copy(
                        normX = normX,
                        normY = normY,
                        visible = true,
                        trackingActive = true,
                        trackingConfidence = confidence
                    )
                )
            }

            override fun onNightProgress(current: Int, total: Int) {
                _uiState.value = _uiState.value.copy(
                    nightProgress = if (current >= total) null else (current to total)
                )
            }

            override fun onMediaSaved(uri: Uri) {
                _uiState.value = _uiState.value.copy(lastSavedUri = uri)
                _capturePulseTick.value = _capturePulseTick.value + 1L
            }

            override fun onError(message: String) {
                _uiState.value = _uiState.value.copy(errorBanner = message)
            }

            override fun onRecordingStateChanged(recording: Boolean, paused: Boolean) {
                _uiState.value = _uiState.value.copy(
                    isRecording = recording,
                    isRecordingPaused = paused
                )
                if (recording) startRecordingTimer() else stopRecordingTimer()
            }
        }
    )

    init {
        // Fast-path lens (< 5ms) so SurfaceView opens the camera immediately without waiting for full discovery
        quickMainLens = CameraCapabilityDiscovery.quickMainLens(application)
        quickMainLens?.let { qm ->
            _uiState.value = _uiState.value.copy(activeLens = qm)
        }

        viewModelScope.launch(Dispatchers.Default) {
            val caps = CameraCapabilityDiscovery.discover(application)
            val modes = buildAvailableModes(caps)
            val latestUri = mediaSaver.queryLatestMediaUri()
            val storageMin = estimateAvailableVideoMinutes()
            _uiState.value = _uiState.value.copy(
                capabilities = caps,
                availableModes = modes,
                lastSavedUri = latestUri,
                estimatedStorageMinutes = storageMin
            )
            reopenActiveCamera()
        }

        viewModelScope.launch {
            settingsRepo.settingsFlow.collectLatest { settings ->
                val cur = _uiState.value
                val targetMode = if (cur.availableModes.contains(settings.lastMode)) {
                    settings.lastMode
                } else cur.currentMode
                _uiState.value = cur.copy(
                    settings = settings,
                    currentMode = targetMode
                )
                controller.updateSettings(settings)
            }
        }

        viewModelScope.launch {
            thermalMonitor.policy.collectLatest { policy ->
                _uiState.value = _uiState.value.copy(thermalPolicy = policy)
                controller.updateThermalPolicy(policy)
            }
        }

        viewModelScope.launch {
            sensorMonitor.motion.collectLatest { motion ->
                _motionState.value = motion
                controller.updateMotionState(motion.isTripodStable)
            }
        }
    }

    fun onResume() {
        thermalMonitor.start(viewModelScope)
        sensorMonitor.start()
        reopenActiveCamera()
    }

    fun onPause() {
        thermalMonitor.stop()
        sensorMonitor.stop()
        lastOpenedKey = null
        controller.closeCamera()
    }

    fun attachSurfaces(primary: Surface, secondary: Surface?) {
        primarySurface = primary
        secondarySurface = secondary
        reopenActiveCamera()
    }

    private fun triggerSwitchVeil(durationMs: Long = 220L) {
        switchVeilJob?.cancel()
        _switchingCamera.value = true
        switchVeilJob = viewModelScope.launch {
            delay(durationMs)
            _switchingCamera.value = false
        }
    }

    fun selectMode(mode: CameraMode) {
        if (_uiState.value.isRecording || _uiState.value.currentMode == mode) return
        triggerSwitchVeil(180L)
        _overlayFrame.value = null to (_overlayFrame.value.second + 1L)
        _uiState.value = _uiState.value.copy(
            currentMode = mode,
            qrResult = null
        )
        viewModelScope.launch {
            settingsRepo.update { it.copy(lastMode = mode) }
        }
        reopenActiveCamera()
    }

    fun toggleFrontBackCamera() {
        if (_uiState.value.isRecording) return
        triggerSwitchVeil(240L)
        _uiState.value = _uiState.value.copy(useFrontCamera = !_uiState.value.useFrontCamera)
        reopenActiveCamera()
    }

    fun selectLens(lens: LensInfo) {
        if (_uiState.value.isRecording || _uiState.value.activeLens?.cameraId == lens.cameraId) return
        triggerSwitchVeil(180L)
        _uiState.value = _uiState.value.copy(
            activeLens = lens,
            useFrontCamera = lens.isFront,
            zoomRatio = 1.0f
        )
        reopenActiveCamera(explicitLens = lens)
    }

    fun setZoom(ratio: Float) {
        val lens = _uiState.value.activeLens ?: return
        val clamped = ratio.coerceIn(lens.minZoomRatio, lens.maxZoomRatio)
        _uiState.value = _uiState.value.copy(zoomRatio = clamped)
        controller.setZoomRatio(clamped)
    }

    fun setEvSteps(steps: Int, persist: Boolean = true) {
        val lens = _uiState.value.activeLens ?: return
        val clamped = steps.coerceIn(lens.aeCompensationRange.lower, lens.aeCompensationRange.upper)
        _uiState.value = _uiState.value.copy(
            settings = _uiState.value.settings.copy(lastEvSteps = clamped)
        )
        controller.setEvSteps(clamped)
        if (persist) {
            viewModelScope.launch {
                settingsRepo.update { it.copy(lastEvSteps = clamped) }
            }
        }
    }

    fun tapToFocus(normX: Float, normY: Float, lockAeAf: Boolean) {
        if (_uiState.value.settings.tapToCapture && !lockAeAf && _uiState.value.currentMode == CameraMode.PHOTO) {
            onShutterPressed()
            return
        }
        _uiState.value = _uiState.value.copy(
            focusReticle = FocusReticleState(
                normX = normX,
                normY = normY,
                visible = true,
                locked = lockAeAf,
                trackingActive = _uiState.value.settings.focusLockEnabled
            )
        )
        controller.tapToFocus(normX, normY, lockAeAf)
    }

    fun handleVolumeKey(isUp: Boolean): Boolean {
        return when (_uiState.value.settings.volumeButtonAction) {
            VolumeButtonAction.SHUTTER -> {
                onShutterPressed()
                true
            }
            VolumeButtonAction.ZOOM -> {
                val delta = if (isUp) 0.5f else -0.5f
                setZoom(_uiState.value.zoomRatio + delta)
                true
            }
            VolumeButtonAction.VOLUME -> false
        }
    }

    fun updateSettings(transform: (CameraSettings) -> CameraSettings) {
        viewModelScope.launch { settingsRepo.update(transform) }
    }

    fun resetSettingsToDefaults() {
        viewModelScope.launch { settingsRepo.resetDefaults() }
    }

    fun updateProState(transform: (ProManualState) -> ProManualState) {
        val next = transform(_uiState.value.proState)
        _uiState.value = _uiState.value.copy(proState = next)
        controller.updateProState(next)
    }

    fun dismissDirtyLensBanner() {
        _uiState.value = _uiState.value.copy(showDirtyLensBanner = false, dirtyLensDismissed = true)
    }

    fun dismissQrResult() {
        _uiState.value = _uiState.value.copy(qrResult = null)
    }

    fun dismissError() {
        _uiState.value = _uiState.value.copy(errorBanner = null)
    }

    fun onShutterLongPressStart() {
        if (_uiState.value.currentMode != CameraMode.PHOTO) return
        when (_uiState.value.settings.shutterHoldAction) {
            ShutterHoldAction.BURST_PHOTOS -> {
                burstJob?.cancel()
                burstJob = viewModelScope.launch {
                    repeat(15) {
                        controller.capturePhoto(resolveLastLocation())
                        delay(180L)
                    }
                }
            }
            ShutterHoldAction.RECORD_VIDEO -> {
                selectMode(CameraMode.VIDEO)
                controller.startVideoRecording()
            }
        }
    }

    fun onShutterLongPressEnd() {
        burstJob?.cancel()
        burstJob = null
    }

    fun onShutterPressed() {
        val mode = _uiState.value.currentMode
        if (mode == CameraMode.VIDEO || mode == CameraMode.SLOMO || mode == CameraMode.TIMELAPSE) {
            if (_uiState.value.isRecording) {
                controller.stopVideoRecording(resolveLastLocation())
            } else {
                controller.startVideoRecording()
            }
            return
        }

        val timer = _uiState.value.settings.timerSeconds
        if (timer > 0) {
            countdownJob?.cancel()
            countdownJob = viewModelScope.launch {
                for (s in timer downTo 1) {
                    _uiState.value = _uiState.value.copy(timerRemainingSec = s)
                    delay(1000L)
                }
                _uiState.value = _uiState.value.copy(timerRemainingSec = 0)
                controller.capturePhoto(resolveLastLocation())
            }
        } else {
            controller.capturePhoto(resolveLastLocation())
        }
    }

    fun togglePauseRecording() = controller.togglePauseRecording()

    fun captureStillDuringVideo() {
        controller.capturePhoto(resolveLastLocation())
    }

    private fun reopenActiveCamera(explicitLens: LensInfo? = null) {
        val surface = primarySurface ?: return
        val mode = _uiState.value.currentMode
        val caps = _uiState.value.capabilities

        val lens = explicitLens
            ?: (if (caps != null) resolveLensForMode(caps, mode, _uiState.value.useFrontCamera) else quickMainLens)
            ?: return

        val key = "${lens.cameraId}|${mode.name}|${System.identityHashCode(surface)}|${System.identityHashCode(secondarySurface)}"
        if (key == lastOpenedKey) return
        lastOpenedKey = key

        _uiState.value = _uiState.value.copy(activeLens = lens, zoomRatio = 1.0f)
        val effectiveCaps = caps ?: DeviceCameraCapabilities(
            lenses = listOf(lens),
            concurrentPairs = emptyList(),
            supportsHevcEncoder = true,
            supportsHlg10Encoder = false,
            videoProfiles = emptyList(),
            slomoFpsOptions = emptyList(),
            hardwareSummaryLines = emptyList()
        )
        controller.openCamera(lens, mode, surface, secondarySurface, effectiveCaps)
    }

    private fun resolveLensForMode(
        caps: DeviceCameraCapabilities,
        mode: CameraMode,
        front: Boolean
    ): LensInfo? {
        if (front) {
            return caps.lenses.firstOrNull { it.isFront } ?: caps.lenses.firstOrNull()
        }
        val rear = caps.lenses.filter { !it.isFront }
        return when (mode) {
            CameraMode.ULTRAWIDE -> rear.firstOrNull { it.role == LensRole.ULTRAWIDE && it.isOpenableDirectly }
                ?: rear.firstOrNull { it.role == LensRole.ULTRAWIDE }
            CameraMode.TELESCOPE -> rear.firstOrNull { it.role == LensRole.TELEPHOTO && it.isOpenableDirectly }
                ?: rear.firstOrNull { it.role == LensRole.TELEPHOTO }
            CameraMode.MACRO -> rear.firstOrNull { it.cameraId != "0" && it.minFocusDistanceDiopters >= 8f }
                ?: rear.firstOrNull { it.role == LensRole.ULTRAWIDE && it.minFocusDistanceDiopters > 0f }
                ?: rear.maxByOrNull { it.minFocusDistanceDiopters }
            else -> rear.firstOrNull { it.role == LensRole.MAIN && !it.isPhysical }
                ?: rear.firstOrNull { it.role == LensRole.MAIN }
                ?: rear.firstOrNull()
        }
    }

    private fun buildAvailableModes(caps: DeviceCameraCapabilities): List<CameraMode> {
        val list = mutableListOf(
            CameraMode.NIGHT,
            CameraMode.VIDEO,
            CameraMode.PHOTO,
            CameraMode.PORTRAIT,
            CameraMode.PRO,
            CameraMode.PANO,
            CameraMode.MACRO,
            CameraMode.TIMELAPSE,
            CameraMode.LONG_EXPOSURE,
            CameraMode.TILT_SHIFT
        )
        if (caps.slomoFpsOptions.isNotEmpty()) list += CameraMode.SLOMO
        if (caps.hasUltrawide) list += CameraMode.ULTRAWIDE
        if (caps.hasTelephoto) list += CameraMode.TELESCOPE
        if (caps.hasDualView) list += CameraMode.DUAL_VIEW
        return list
    }

    private fun startRecordingTimer() {
        recordingTimerJob?.cancel()
        _uiState.value = _uiState.value.copy(recordingElapsedSec = 0L)
        recordingTimerJob = viewModelScope.launch {
            while (isActive) {
                delay(1000L)
                if (!_uiState.value.isRecordingPaused) {
                    _uiState.value = _uiState.value.copy(
                        recordingElapsedSec = _uiState.value.recordingElapsedSec + 1L,
                        estimatedStorageMinutes = estimateAvailableVideoMinutes()
                    )
                }
            }
        }
    }

    private fun stopRecordingTimer() {
        recordingTimerJob?.cancel()
        recordingTimerJob = null
        _uiState.value = _uiState.value.copy(recordingElapsedSec = 0L)
    }

    private fun estimateAvailableVideoMinutes(): Long {
        return runCatching {
            val stat = StatFs(Environment.getExternalStorageDirectory().path)
            val availBytes = stat.availableBytes
            (availBytes / (337L * 1024L * 1024L)).coerceAtLeast(0L)
        }.getOrDefault(60L)
    }

    @Suppress("MissingPermission")
    private fun resolveLastLocation(): Location? {
        if (!_uiState.value.settings.geotagEnabled) return null
        val lm = getApplication<Application>().getSystemService(Context.LOCATION_SERVICE) as LocationManager
        return runCatching {
            lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                ?: lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
        }.getOrNull()
    }

    override fun onCleared() {
        super.onCleared()
        controller.release()
        mediaSaver.release()
    }
}
