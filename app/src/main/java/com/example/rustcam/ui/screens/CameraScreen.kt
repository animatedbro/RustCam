package com.example.rustcam.ui.screens

import android.content.Intent
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.rustcam.ui.theme.MotionTokens
import com.example.rustcam.ui.theme.rememberReducedMotion
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.rustcam.model.CameraMode
import com.example.rustcam.model.DualViewLayout
import com.example.rustcam.ui.CameraUiState
import com.example.rustcam.ui.CameraViewModel
import com.example.rustcam.ui.components.BottomCaptureBar
import com.example.rustcam.ui.components.FilterStrip
import com.example.rustcam.ui.components.FlashInlineDrawer
import com.example.rustcam.ui.components.ModeSpecificPanel
import com.example.rustcam.ui.components.MoreModesSheet
import com.example.rustcam.ui.components.QuickSettingsDrawer
import com.example.rustcam.ui.components.TopControlBar
import com.example.rustcam.ui.components.VideoQualityInlineDrawer
import com.example.rustcam.ui.components.ViewfinderOverlays
import com.example.rustcam.ui.components.ZoomChipsRow
import kotlin.math.abs

@Composable
fun CameraScreen(
    state: CameraUiState,
    viewModel: CameraViewModel,
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val reducedMotion = rememberReducedMotion()
    val capturePulseTick by viewModel.capturePulseTick.collectAsStateWithLifecycle()
    val switchingCamera by viewModel.switchingCamera.collectAsStateWithLifecycle()

    var showFlashBar by remember { mutableStateOf(false) }
    var showQuickDrawer by remember { mutableStateOf(false) }
    var showVideoBar by remember { mutableStateOf(false) }
    var showFilters by remember { mutableStateOf(false) }
    var showMoreModes by remember { mutableStateOf(false) }

    var primarySurface by remember { mutableStateOf<Surface?>(null) }
    var secondarySurface by remember { mutableStateOf<Surface?>(null) }

    val rearLenses = remember(state.capabilities) {
        state.capabilities?.lenses?.filter { !it.isFront }.orEmpty()
    }

    val isVideoFamily = state.currentMode == CameraMode.VIDEO ||
        state.currentMode == CameraMode.SLOMO ||
        state.currentMode == CameraMode.TIMELAPSE

    Scaffold(
        containerColor = Color.Black,
        topBar = {
            Column {
                TopControlBar(
                    mode = state.currentMode,
                    settings = state.settings,
                    motionStateFlow = viewModel.motionState,
                    isRecording = state.isRecording,
                    recordingElapsedSec = state.recordingElapsedSec,
                    estimatedMinutes = state.estimatedStorageMinutes,
                    showFlashBar = showFlashBar,
                    showQuickDrawer = showQuickDrawer,
                    showVideoBar = showVideoBar,
                    onToggleFlashBar = {
                        showFlashBar = !showFlashBar
                        showQuickDrawer = false
                        showVideoBar = false
                    },
                    onToggleAutoHdr = {
                        viewModel.updateSettings { it.copy(autoHdr = !it.autoHdr) }
                    },
                    onToggleQr = {
                        viewModel.updateSettings { it.copy(qrScanningEnabled = !it.qrScanningEnabled) }
                    },
                    onToggleUltraSteady = {
                        viewModel.updateSettings { it.copy(ultraSteady = !it.ultraSteady) }
                    },
                    onToggleAiHighlight = {
                        viewModel.updateSettings { it.copy(aiHighlightVideo = !it.aiHighlightVideo) }
                    },
                    onToggleVideoBar = {
                        showVideoBar = !showVideoBar
                        showFlashBar = false
                        showQuickDrawer = false
                    },
                    onToggleQuickDrawer = {
                        showQuickDrawer = !showQuickDrawer
                        showFlashBar = false
                        showVideoBar = false
                    }
                )

                AnimatedVisibility(visible = showFlashBar, enter = MotionTokens.drawerEnter(reducedMotion), exit = MotionTokens.drawerExit(reducedMotion)) {
                    FlashInlineDrawer(
                        currentFlash = state.settings.lastFlashMode,
                        isVideo = isVideoFamily,
                        isFront = state.useFrontCamera,
                        onSelect = { fm -> viewModel.updateSettings { it.copy(lastFlashMode = fm) } },
                        onDismiss = { showFlashBar = false }
                    )
                }

                AnimatedVisibility(visible = showQuickDrawer, enter = MotionTokens.drawerEnter(reducedMotion), exit = MotionTokens.drawerExit(reducedMotion)) {
                    QuickSettingsDrawer(
                        settings = state.settings,
                        onUpdateSettings = viewModel::updateSettings,
                        onOpenFullSettings = onOpenSettings,
                        onDismiss = { showQuickDrawer = false }
                    )
                }

                AnimatedVisibility(visible = showVideoBar && isVideoFamily, enter = MotionTokens.drawerEnter(reducedMotion), exit = MotionTokens.drawerExit(reducedMotion)) {
                    VideoQualityInlineDrawer(
                        settings = state.settings,
                        profiles = state.capabilities?.videoProfiles.orEmpty(),
                        onUpdateSettings = viewModel::updateSettings,
                        onDismiss = { showVideoBar = false }
                    )
                }
            }
        },
        bottomBar = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                AnimatedVisibility(
                    visible = showFilters,
                    enter = MotionTokens.bottomPanelEnter(reducedMotion),
                    exit = MotionTokens.bottomPanelExit(reducedMotion)
                ) {
                    FilterStrip(
                        activeFilter = state.settings.activeFilter,
                        onSelectFilter = { f -> viewModel.updateSettings { it.copy(activeFilter = f) } }
                    )
                }
                if (!state.useFrontCamera && rearLenses.isNotEmpty() && !showMoreModes) {
                    ZoomChipsRow(
                        rearLenses = rearLenses,
                        activeLens = state.activeLens,
                        zoomRatio = state.zoomRatio,
                        onSelectLens = { viewModel.selectLens(it) },
                        onSetZoomRatio = { viewModel.setZoom(it) }
                    )
                    Spacer(Modifier.height(4.dp))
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
                    currentMode = state.currentMode,
                    isRecording = state.isRecording,
                    isRecordingPaused = state.isRecordingPaused,
                    lastSavedUri = state.lastSavedUri,
                    quickShareEnabled = state.settings.quickShareAndEdit,
                    motionStateFlow = viewModel.motionState,
                    showingMore = showMoreModes,
                    onSelectMode = { mode ->
                        showMoreModes = false
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.selectMode(mode)
                    },
                    onToggleMore = { showMoreModes = !showMoreModes },
                    onShutter = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.onShutterPressed()
                    },
                    onShutterLongPressStart = viewModel::onShutterLongPressStart,
                    onShutterLongPressEnd = viewModel::onShutterLongPressEnd,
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
                    },
                    onShareLastMedia = {
                        state.lastSavedUri?.let { uri ->
                            val share = Intent(Intent.ACTION_SEND).apply {
                                type = "image/*"
                                putExtra(Intent.EXTRA_STREAM, uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            runCatching {
                                context.startActivity(Intent.createChooser(share, "Share photo"))
                            }
                        }
                    }
                )
            }
        }
    ) { innerPadding ->
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(Color.Black)
        ) {
            val rawAr = state.settings.aspectRatio.ratio
            val animatedAr by animateFloatAsState(
                targetValue = rawAr ?: 0.5625f,
                animationSpec = if (reducedMotion) tween(0) else MotionTokens.SmoothSettleSpring,
                label = "aspectRatioMorph"
            )
            val previewModifier = if (rawAr != null) {
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(animatedAr)
                    .clip(RoundedCornerShape(4.dp))
                    .clipToBounds()
            } else {
                Modifier
                    .fillMaxSize()
                    .clipToBounds()
            }

            Box(
                modifier = previewModifier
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
                                    val mainTabs = listOf(
                                        CameraMode.NIGHT,
                                        CameraMode.VIDEO,
                                        CameraMode.PHOTO,
                                        CameraMode.PORTRAIT
                                    )
                                    val idx = mainTabs.indexOf(state.currentMode)
                                    if (idx >= 0) {
                                        val nextIdx = if (dragTotal < 0) {
                                            (idx + 1).coerceAtMost(mainTabs.lastIndex)
                                        } else {
                                            (idx - 1).coerceAtLeast(0)
                                        }
                                        if (nextIdx != idx) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            viewModel.selectMode(mainTabs[nextIdx])
                                        }
                                    }
                                }
                            }
                        )
                    }
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = { offset ->
                                showFlashBar = false
                                showQuickDrawer = false
                                showVideoBar = false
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
                    // Keep SurfaceView locked to camera sensor stream ratio (center-crop, never stretch)
                    val streamAr = if (isVideoFamily) 9f / 16f else 3f / 4f
                    BoxWithConstraints(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        val containerAr = if (maxHeight.value > 0f) maxWidth.value / maxHeight.value else streamAr
                        val (svWidth, svHeight) = if (containerAr < streamAr) {
                            (maxHeight * streamAr) to maxHeight
                        } else {
                            maxWidth to (maxWidth / streamAr)
                        }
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
                            modifier = Modifier.requiredSize(svWidth, svHeight)
                        )
                    }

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
                    gridType = state.settings.gridType,
                    showLevel = state.settings.showLevel,
                    useFrontCamera = state.useFrontCamera,
                    flashMode = state.settings.lastFlashMode,
                    motionStateFlow = viewModel.motionState,
                    focusReticle = state.focusReticle,
                    evSteps = state.settings.lastEvSteps,
                    onEvDelta = { delta -> viewModel.setEvSteps(state.settings.lastEvSteps + delta, persist = false) },
                    overlayFrameFlow = viewModel.overlayFrame,
                    showHistogram = state.currentMode == CameraMode.PRO && state.proState.showHistogram,
                    histogramFlow = viewModel.histogram,
                    showTelescopeMap = state.currentMode == CameraMode.TELESCOPE,
                    zoomRatio = state.zoomRatio,
                    nightProgress = state.nightProgress,
                    timerRemainingSec = state.timerRemainingSec,
                    qrResult = state.qrResult,
                    onDismissQr = viewModel::dismissQrResult,
                    showDirtyLensBanner = state.showDirtyLensBanner,
                    onDismissDirtyLens = viewModel::dismissDirtyLensBanner,
                    thermalWarning = state.visibleThermalWarning,
                    capturePulseTick = capturePulseTick,
                    switchingCamera = switchingCamera,
                    onToggleFilters = { showFilters = !showFilters }
                )

                if (state.settings.ultraSteady &&
                    (state.currentMode == CameraMode.VIDEO || state.currentMode == CameraMode.TIMELAPSE)
                ) {
                    Text(
                        text = "Ultra Steady crop active",
                        color = Color(0xFFFFC107),
                        fontSize = 11.sp,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 8.dp)
                            .background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }

            AnimatedVisibility(
                visible = showMoreModes,
                enter = MotionTokens.bottomPanelEnter(reducedMotion),
                exit = MotionTokens.bottomPanelExit(reducedMotion),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                Box(
                    contentAlignment = Alignment.BottomCenter,
                    modifier = Modifier.fillMaxSize()
                ) {
                    MoreModesSheet(
                        availableModes = state.availableModes,
                        currentMode = state.currentMode,
                        onSelectMode = { mode ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.selectMode(mode)
                        },
                        onDismiss = { showMoreModes = false }
                    )
                }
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
}
