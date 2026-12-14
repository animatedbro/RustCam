package com.example.rustcam.camera

import android.content.Context
import android.os.Build
import android.os.PowerManager
import com.example.rustcam.model.ThermalLevel
import com.example.rustcam.model.ThermalPolicy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Monitors device thermal status via PowerManager and drives an adaptive degradation ladder
 * to keep the preview smooth and prevent unnecessary CPU/ISP heat.
 *
 * Note: Continuous 4K60/4K120 capture generates substantial SoC/sensor heat on any phone;
 * no app can eliminate physics, but shedding optional analysis (zebra, peaking, QR, lens check)
 * and avoiding wasted wakeups significantly extends sustained recording time.
 */
class ThermalMonitor(context: Context) {

    private val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    private val _policy = MutableStateFlow(ThermalPolicy())
    val policy: StateFlow<ThermalPolicy> = _policy.asStateFlow()

    private var listener: PowerManager.OnThermalStatusChangedListener? = null
    private var headroomJob: Job? = null

    fun start(scope: CoroutineScope) {
        updateFromStatus(powerManager.currentThermalStatus)

        val l = PowerManager.OnThermalStatusChangedListener { status ->
            updateFromStatus(status)
        }
        listener = l
        powerManager.addThermalStatusListener(l)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            headroomJob?.cancel()
            headroomJob = scope.launch(Dispatchers.Default) {
                while (isActive) {
                    val headroom = runCatching { powerManager.getThermalHeadroom(10) }.getOrDefault(1.0f)
                    val cur = _policy.value
                    if (!headroom.isNaN()) {
                        _policy.value = cur.copy(headroom = headroom)
                    }
                    delay(5000L)
                }
            }
        }
    }

    fun stop() {
        listener?.let {
            runCatching { powerManager.removeThermalStatusListener(it) }
        }
        listener = null
        headroomJob?.cancel()
        headroomJob = null
    }

    private fun updateFromStatus(status: Int) {
        val currentHeadroom = _policy.value.headroom
        _policy.value = when (status) {
            PowerManager.THERMAL_STATUS_NONE -> ThermalPolicy(
                level = ThermalLevel.NOMINAL,
                headroom = currentHeadroom,
                histogramFps = 20,
                qrFps = 8,
                allowPeakingAndZebra = true,
                allowDirtyLensCheck = true,
                capPreviewResolution = false,
                warningMessage = null
            )
            PowerManager.THERMAL_STATUS_LIGHT -> ThermalPolicy(
                level = ThermalLevel.LIGHT,
                headroom = currentHeadroom,
                histogramFps = 12,
                qrFps = 5,
                allowPeakingAndZebra = true,
                allowDirtyLensCheck = true,
                capPreviewResolution = false,
                warningMessage = null
            )
            PowerManager.THERMAL_STATUS_MODERATE -> ThermalPolicy(
                level = ThermalLevel.MODERATE,
                headroom = currentHeadroom,
                histogramFps = 8,
                qrFps = 3,
                allowPeakingAndZebra = false,
                allowDirtyLensCheck = false,
                capPreviewResolution = false,
                warningMessage = "Device warming up: paused zebra/peaking to stay cool."
            )
            PowerManager.THERMAL_STATUS_SEVERE -> ThermalPolicy(
                level = ThermalLevel.SEVERE,
                headroom = currentHeadroom,
                histogramFps = 4,
                qrFps = 1,
                allowPeakingAndZebra = false,
                allowDirtyLensCheck = false,
                capPreviewResolution = true,
                warningMessage = "High temperature: consider switching 4K120/4K60 to 1080p."
            )
            else -> ThermalPolicy(
                level = ThermalLevel.CRITICAL,
                headroom = currentHeadroom,
                histogramFps = 0,
                qrFps = 0,
                allowPeakingAndZebra = false,
                allowDirtyLensCheck = false,
                capPreviewResolution = true,
                warningMessage = "Thermal limit reached: lower video resolution to 1080p30."
            )
        }
    }
}
