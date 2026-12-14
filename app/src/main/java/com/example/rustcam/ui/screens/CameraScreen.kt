package com.example.rustcam.ui.screens

import android.content.Intent
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.rustcam.model.CameraMode
import com.example.rustcam.model.DualViewLayout
import com.example.rustcam.model.FlashMode
import com.example.rustcam.ui.CameraUiState
import com.example.rustcam.ui.CameraViewModel
import com.example.rustcam.ui.components.BottomCaptureBar
import com.example.rustcam.ui.components.ModeSpecificPanel
import com.example.rustcam.ui.components.TopControlBar
import com.example.rustcam.ui.components.ViewfinderOverlays
import com.example.rustcam.ui.components.ZoomChipsRow
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CameraScreen(
    state: CameraUiState,
    viewModel: CameraViewModel,
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var showVideoSheet by remember { mutableStateOf(false) }

    var primarySurface by remember { mutableStateOf<Surface?>(null) }
    var secondarySurface by remember { mutableStateOf<Surface?>(null) }

    val rearLenses = remember(state.capabilities) {
        state.capabilities?.lenses?.filter { !it.isFront }.orEmpty()
    }

    Scaffold(
        containerColor = Color.Black,
        topBar = {
            TopControlBar(
                mode = state.currentMode,
                settings = state.settings,
                iconRotation = state.motionState.iconRotationDegrees,
                isRecording = state.isRecording,
                recordingElapsedSec = state.recordingElapsedSec,
                estimatedMinutes = state.estimatedStorageMinutes,
                onCycleFlash = {
                    val isVideo = state.currentMode == CameraMode.VIDEO ||
                        state.currentMode == CameraMode.SLOMO ||
                        state.currentMode == CameraMode.TIMELAPSE
                    val next = if (isVideo) {
                        if (state.settings.lastFlashMode == FlashMode.TORCH) FlashMode.OFF else FlashMode.TORCH
                    } else {
                        when (state.settings.lastFlashMode) {
                            FlashMode.OFF -> FlashMode.AUTO
                            FlashMode.AUTO -> FlashMode.ON
                            FlashMode.ON -> FlashMode.OFF
                            FlashMode.TORCH -> FlashMode.OFF
                        }
                    }
                    viewModel.updateSettings { it.copy(lastFlashMode = next) }
                },
                onToggleUltraSteady = {
                    viewModel.updateSettings { it.copy(ultraSteady = !it.ultraSteady) }
                },
                onOpenVideoQualitySheet = { showVideoSheet = true },
                onOpenSettings = onOpenSettings
            )
        },
        bottomBar = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (!state.useFrontCamera && rearLenses.isNotEmpty()) {
                    ZoomChipsRow(
                        rearLenses = rearLenses,
                        activeLens = state.activeLens,
                        zoomRatio = state.zoomRatio,
                        onSelectLens = { viewModel.selectLens(it) },
                        onSetZoomRatio = { viewModel.setZoom(it) }
                    )
                    Spacer(Modifier.height(6.dp))
                }
                ModeSpecificPanel(
                    mode = state.currentMode,
                    settings = state.settings,
                    proState = state.proState,
                    activeLens = state.activeLens,
                    rearLenses = rearLenses,
                    onUpdateSettings = viewModel::updateSettings,
                    onUpdatePro = viewModel::updateProState,
                    onSelectLens = viewModel::selectLens
                )
                BottomCaptureBar(
                    modes = state.availableModes,
                    currentMode = state.currentMode,
                    isRecording = state.isRecording,
                    isRecordingPaused = state.isRecordingPaused,
                    lastSavedUri = state.lastSavedUri,
                    iconRotation = state.motionState.iconRotationDegrees,
                    onSelectMode = { mode ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.selectMode(mode)
                    },
                    onShutter = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.onShutterPressed()
                    },
                    onPauseResume = { viewModel.togglePauseRecording() },
                    onStillDuringVideo = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.captureStillDuringVideo()
                    },
                    onFlipCamera = { viewModel.toggleFrontBackCamera() },
                    onOpenGallery = {
                        state.lastSavedUri?.let { uri ->
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                            }
                        }
                    }
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .pointerInput(state.currentMode, state.availableModes, state.zoomRatio) {
                    detectTransformGestures { _, _, zoom, _ ->
                        if (abs(zoom - 1f) > 0.01f) {
                            viewModel.setZoom(state.zoomRatio * zoom)
                        }
                    }
                }
                .pointerInput(state.currentMode, state.availableModes) {
                    var dragTotal = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { dragTotal = 0f },
                        onHorizontalDrag = { _, delta -> dragTotal += delta },
                        onDragEnd = {
                            if (abs(dragTotal) > 90f && !state.isRecording) {
                                val idx = state.availableModes.indexOf(state.currentMode)
                                val nextIdx = if (dragTotal < 0) {
                                    (idx + 1).coerceAtMost(state.availableModes.lastIndex)
                                } else {
                                    (idx - 1).coerceAtLeast(0)
                                }
                                if (nextIdx != idx) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.selectMode(state.availableModes[nextIdx])
                                }
                            }
                        }
                    )
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { offset ->
                            val nx = offset.x / size.width.toFloat().coerceAtLeast(1f)
                            val ny = offset.y / size.height.toFloat().coerceAtLeast(1f)
                            viewModel.tapToFocus(nx, ny, lockAeAf = false)
                        },
                        onLongPress = { offset ->
                            val nx = offset.x / size.width.toFloat().coerceAtLeast(1f)
                            val ny = offset.y / size.height.toFloat().coerceAtLeast(1f)
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            viewModel.tapToFocus(nx, ny, lockAeAf = true)
                        }
                    )
                }
        ) {
            if (state.currentMode == CameraMode.DUAL_VIEW && state.settings.dualViewLayout == DualViewLayout.SPLIT) {
                Column(modifier = Modifier.fillMaxSize()) {
                    AndroidView(
                        factory = { ctx ->
                            SurfaceView(ctx).apply {
                                holder.addCallback(object : SurfaceHolder.Callback {
                                    override fun surfaceCreated(h: SurfaceHolder) {
                                        primarySurface = h.surface
                                        viewModel.attachSurfaces(h.surface, secondarySurface)
                                    }
                                    override fun surfaceChanged(h: SurfaceHolder, f: Int, w: Int, h2: Int) = Unit
                                    override fun surfaceDestroyed(h: SurfaceHolder) { primarySurface = null }
                                })
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    )
                    AndroidView(
                        factory = { ctx ->
                            SurfaceView(ctx).apply {
                                holder.addCallback(object : SurfaceHolder.Callback {
                                    override fun surfaceCreated(h: SurfaceHolder) {
                                        secondarySurface = h.surface
                                        primarySurface?.let { viewModel.attachSurfaces(it, h.surface) }
                                    }
                                    override fun surfaceChanged(h: SurfaceHolder, f: Int, w: Int, h2: Int) = Unit
                                    override fun surfaceDestroyed(h: SurfaceHolder) { secondarySurface = null }
                                })
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    )
                }
            } else {
                AndroidView(
                    factory = { ctx ->
                        SurfaceView(ctx).apply {
                            holder.addCallback(object : SurfaceHolder.Callback {
                                override fun surfaceCreated(h: SurfaceHolder) {
                                    primarySurface = h.surface
                                    viewModel.attachSurfaces(h.surface, secondarySurface)
                                }
                                override fun surfaceChanged(h: SurfaceHolder, f: Int, w: Int, h2: Int) = Unit
                                override fun surfaceDestroyed(h: SurfaceHolder) { primarySurface = null }
                            })
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )

                if (state.currentMode == CameraMode.DUAL_VIEW) {
                    AndroidView(
                        factory = { ctx ->
                            SurfaceView(ctx).apply {
                                setZOrderMediaOverlay(true)
                                holder.addCallback(object : SurfaceHolder.Callback {
                                    override fun surfaceCreated(h: SurfaceHolder) {
                                        secondarySurface = h.surface
                                        primarySurface?.let { viewModel.attachSurfaces(it, h.surface) }
                                    }
                                    override fun surfaceChanged(h: SurfaceHolder, f: Int, w: Int, h2: Int) = Unit
                                    override fun surfaceDestroyed(h: SurfaceHolder) { secondarySurface = null }
                                })
                            }
                        },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(16.dp)
                            .size(width = 110.dp, height = 160.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .border(1.5.dp, Color.White, RoundedCornerShape(12.dp))
                    )
                }
            }

            ViewfinderOverlays(
                showGrid = state.settings.showGrid,
                showLevel = state.settings.showLevel,
                motionState = state.motionState,
                focusReticle = state.focusReticle,
                evSteps = state.settings.lastEvSteps,
                onEvDelta = { delta -> viewModel.setEvSteps(state.settings.lastEvSteps + delta) },
                overlayBitmap = state.overlayBitmap,
                showHistogram = state.currentMode == CameraMode.PRO && state.proState.showHistogram,
                histogram = state.histogram,
                showTelescopeMap = state.currentMode == CameraMode.TELESCOPE,
                zoomRatio = state.zoomRatio,
                nightProgress = state.nightProgress,
                timerRemainingSec = state.timerRemainingSec,
                qrResult = state.qrResult,
                onDismissQr = viewModel::dismissQrResult,
                showDirtyLensBanner = state.showDirtyLensBanner,
                onDismissDirtyLens = viewModel::dismissDirtyLensBanner,
                thermalPolicy = state.thermalPolicy
            )

            if (state.settings.ultraSteady &&
                (state.currentMode == CameraMode.VIDEO || state.currentMode == CameraMode.TIMELAPSE)
            ) {
                Text(
                    text = "Ultra Steady crop active",
                    color = Color(0xFFFFC107),
                    fontSize = 11.sp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 8.dp)
                        .background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }

            state.errorBanner?.let { msg ->
                Snackbar(
                    action = {
                        TextButton(onClick = viewModel::dismissError) {
                            Text("OK")
                        }
                    },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(12.dp)
                ) {
                    Text(msg)
                }
            }
        }
    }

    if (showVideoSheet) {
        ModalBottomSheet(onDismissRequest = { showVideoSheet = false }) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("Video Resolution & Frame Rate", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Spacer(Modifier.height(10.dp))

                val profiles = state.capabilities?.videoProfiles.orEmpty()
                profiles.groupBy { it.resolution }.forEach { (res, options) ->
                    Text(res.label, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(vertical = 4.dp)
                    ) {
                        options.forEach { opt ->
                            val selected = state.settings.lastVideoResolution == opt.resolution &&
                                state.settings.lastVideoFps == opt.fps
                            Column {
                                FilterChip(
                                    selected = selected,
                                    enabled = opt.supported,
                                    onClick = {
                                        viewModel.updateSettings {
                                            it.copy(
                                                lastVideoResolution = opt.resolution,
                                                lastVideoFps = opt.fps
                                            )
                                        }
                                        showVideoSheet = false
                                    },
                                    label = { Text("${opt.fps.fps} fps") }
                                )
                                if (!opt.supported && opt.unsupportedReason != null) {
                                    Text(
                                        text = opt.unsupportedReason,
                                        fontSize = 9.sp,
                                        color = Color.Gray
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}
