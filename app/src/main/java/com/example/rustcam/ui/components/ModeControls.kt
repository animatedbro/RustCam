package com.example.rustcam.ui.components

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.rustcam.sensors.MotionState
import com.example.rustcam.ui.theme.MotionTokens
import com.example.rustcam.ui.theme.rememberMotionRotation
import com.example.rustcam.ui.theme.rememberReducedMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FlashAuto
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.HdrAuto
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Highlight
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShutterSpeed
import androidx.compose.material.icons.filled.VideoStable
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.rustcam.model.AspectRatioMode
import com.example.rustcam.model.CameraMode
import com.example.rustcam.model.CameraSettings
import com.example.rustcam.model.DualViewLayout
import com.example.rustcam.model.FlashMode
import com.example.rustcam.model.GridType
import com.example.rustcam.model.LensInfo
import com.example.rustcam.model.LensRole
import com.example.rustcam.model.PhotoFilter
import com.example.rustcam.model.ProManualState
import com.example.rustcam.model.VideoProfileOption

private val AccentYellow = Color(0xFFFFC107)

@Composable
fun TopControlBar(
    mode: CameraMode,
    settings: CameraSettings,
    motionStateFlow: StateFlow<MotionState>,
    isRecording: Boolean,
    recordingElapsedSec: Long,
    estimatedMinutes: Long,
    showFlashBar: Boolean,
    showQuickDrawer: Boolean,
    showVideoBar: Boolean,
    onToggleFlashBar: () -> Unit,
    onToggleAutoHdr: () -> Unit,
    onToggleQr: () -> Unit,
    onToggleUltraSteady: () -> Unit,
    onToggleAiHighlight: () -> Unit,
    onToggleVideoBar: () -> Unit,
    onToggleQuickDrawer: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isVideoFamily = mode == CameraMode.VIDEO || mode == CameraMode.SLOMO || mode == CameraMode.TIMELAPSE
    val motion by motionStateFlow.collectAsStateWithLifecycle()
    val smoothRotation by rememberMotionRotation(motion.iconRotationDegrees)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = modifier
            .fillMaxWidth()
            .background(Color.Black)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        // TOP-LEFT: Flash / Torch icon
        IconButton(onClick = onToggleFlashBar) {
            val icon = when (settings.lastFlashMode) {
                FlashMode.OFF -> Icons.Default.FlashOff
                FlashMode.AUTO -> Icons.Default.FlashAuto
                FlashMode.ON -> Icons.Default.FlashOn
                FlashMode.TORCH -> Icons.Default.Highlight
            }
            val tint = if (showFlashBar || settings.lastFlashMode != FlashMode.OFF) AccentYellow else Color.White
            Icon(
                imageVector = icon,
                contentDescription = "Flash",
                tint = tint,
                modifier = Modifier.graphicsLayer { rotationZ = smoothRotation }
            )
        }

        if (isRecording) {
            val pulse = rememberInfiniteTransition(label = "recPulse")
            val dotAlpha by pulse.animateFloat(
                initialValue = 1f,
                targetValue = 0.25f,
                animationSpec = infiniteRepeatable(
                    animation = tween(650),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "recDotAlpha"
            )
            Surface(color = Color(0xCC1E1E22), shape = RoundedCornerShape(16.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .graphicsLayer { alpha = dotAlpha }
                            .clip(CircleShape)
                            .background(Color(0xFFFF3B30))
                    )
                    Spacer(Modifier.width(7.dp))
                    Text(
                        text = "${formatSeconds(recordingElapsedSec)}  •  ~${estimatedMinutes}m",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        } else if (isVideoFamily) {
            // Video Top Bar: Ultra Steady | AI Highlight | 1080p 60
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                IconButton(onClick = onToggleUltraSteady) {
                    Icon(
                        imageVector = Icons.Default.VideoStable,
                        contentDescription = "Ultra Steady",
                        tint = if (settings.ultraSteady) AccentYellow else Color.White,
                        modifier = Modifier.graphicsLayer { rotationZ = smoothRotation }
                    )
                }
                IconButton(onClick = onToggleAiHighlight) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = "AI Highlight",
                        tint = if (settings.aiHighlightVideo) AccentYellow else Color.White,
                        modifier = Modifier.graphicsLayer { rotationZ = smoothRotation }
                    )
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .border(1.3.dp, if (showVideoBar) AccentYellow else Color.White, RoundedCornerShape(6.dp))
                        .clickable(onClick = onToggleVideoBar)
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    val label = when (mode) {
                        CameraMode.SLOMO -> "${settings.slomoFps}fps"
                        CameraMode.TIMELAPSE -> "${settings.lastVideoResolution.label} ${settings.timelapseIntervalSec}s"
                        else -> "${settings.lastVideoResolution.label}\n${settings.lastVideoFps.fps}"
                    }
                    Text(
                        text = label,
                        color = if (showVideoBar) AccentYellow else Color.White,
                        fontSize = 10.sp,
                        lineHeight = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        } else {
            // Photo Top Bar: Auto HDR | QR Scanner
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                IconButton(onClick = onToggleAutoHdr) {
                    Icon(
                        imageVector = Icons.Default.HdrAuto,
                        contentDescription = "Auto HDR",
                        tint = if (settings.autoHdr) AccentYellow else Color.White,
                        modifier = Modifier.graphicsLayer { rotationZ = smoothRotation }
                    )
                }
                IconButton(onClick = onToggleQr) {
                    Icon(
                        imageVector = Icons.Default.QrCodeScanner,
                        contentDescription = "QR Scanner",
                        tint = if (settings.qrScanningEnabled) AccentYellow else Color.White,
                        modifier = Modifier.graphicsLayer { rotationZ = smoothRotation }
                    )
                }
            }
        }

        // TOP-RIGHT: Hamburger / Close Drawer button
        IconButton(onClick = onToggleQuickDrawer, enabled = !isRecording) {
            Icon(
                imageVector = if (showQuickDrawer) Icons.Default.Close else Icons.Default.Menu,
                contentDescription = "Menu",
                tint = Color.White,
                modifier = Modifier.graphicsLayer { rotationZ = smoothRotation }
            )
        }
    }
}

@Composable
fun FlashInlineDrawer(
    currentFlash: FlashMode,
    isVideo: Boolean,
    isFront: Boolean,
    onSelect: (FlashMode) -> Unit,
    onDismiss: () -> Unit
) {
    val options = if (isVideo) {
        listOf(FlashMode.OFF, FlashMode.TORCH)
    } else if (isFront) {
        listOf(FlashMode.OFF, FlashMode.AUTO, FlashMode.TORCH)
    } else {
        listOf(FlashMode.OFF, FlashMode.ON, FlashMode.AUTO, FlashMode.TORCH)
    }

    Surface(
        color = Color(0xEB141416),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Row(
            horizontalArrangement = Arrangement.SpaceEvenly,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp)
        ) {
            options.forEach { fm ->
                val selected = fm == currentFlash
                Text(
                    text = if (isFront && fm == FlashMode.AUTO) "Fill light: Auto" else fm.label,
                    color = if (selected) AccentYellow else Color.White,
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                    modifier = Modifier
                        .clickable {
                            onSelect(fm)
                            onDismiss()
                        }
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
fun QuickSettingsDrawer(
    settings: CameraSettings,
    onUpdateSettings: ((CameraSettings) -> CameraSettings) -> Unit,
    onOpenFullSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xF20D0D0F))
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        // Row 1: Aspect Ratio (1:1 | 4:3 | 16:9 | Full)
        Surface(
            color = Color(0xFF1C1C1F),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                horizontalArrangement = Arrangement.SpaceEvenly,
                modifier = Modifier.padding(vertical = 12.dp)
            ) {
                AspectRatioMode.entries.forEach { ar ->
                    val selected = settings.aspectRatio == ar
                    Text(
                        text = ar.label,
                        color = if (selected) AccentYellow else Color.White,
                        fontSize = 14.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier
                            .clickable { onUpdateSettings { it.copy(aspectRatio = ar) } }
                            .padding(horizontal = 12.dp, vertical = 2.dp)
                    )
                }
            }
        }

        // Row 2: Timer (Off | 3 s | 10 s)
        Surface(
            color = Color(0xFF1C1C1F),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                horizontalArrangement = Arrangement.SpaceEvenly,
                modifier = Modifier.padding(vertical = 12.dp)
            ) {
                listOf(0, 3, 10).forEach { sec ->
                    val selected = settings.timerSeconds == sec
                    val label = if (sec == 0) "Timer: Off" else if (selected) "Timer: ${sec}s" else "${sec} s"
                    Text(
                        text = label,
                        color = if (selected) AccentYellow else Color.White,
                        fontSize = 14.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier
                            .clickable { onUpdateSettings { it.copy(timerSeconds = sec) } }
                            .padding(horizontal = 12.dp, vertical = 2.dp)
                    )
                }
            }
        }

        // Row 3: Quick Tiles (Hi-res | Auto HDR | Grid | Settings)
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            DrawerTile(
                icon = Icons.Default.HighQuality,
                label = "Hi-res",
                active = settings.highResPhoto,
                onClick = { onUpdateSettings { it.copy(highResPhoto = !it.highResPhoto) } },
                modifier = Modifier.weight(1f)
            )
            DrawerTile(
                icon = Icons.Default.HdrAuto,
                label = "Auto HDR",
                active = settings.autoHdr,
                onClick = { onUpdateSettings { it.copy(autoHdr = !it.autoHdr) } },
                modifier = Modifier.weight(1f)
            )
            DrawerTile(
                icon = Icons.Default.GridOn,
                label = "Grid",
                active = settings.gridType != GridType.OFF,
                onClick = {
                    val next = if (settings.gridType == GridType.OFF) GridType.GRID_3X3 else GridType.OFF
                    onUpdateSettings { it.copy(gridType = next) }
                },
                modifier = Modifier.weight(1f)
            )
            DrawerTile(
                icon = Icons.Default.Settings,
                label = "Settings",
                active = false,
                onClick = {
                    onDismiss()
                    onOpenFullSettings()
                },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun DrawerTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(if (active) AccentYellow else Color(0xFF1C1C1F))
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) Color.Black else Color.White,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = label,
            color = if (active) AccentYellow else Color.White.copy(alpha = 0.85f),
            fontSize = 11.sp
        )
    }
}

@Composable
fun VideoQualityInlineDrawer(
    settings: CameraSettings,
    profiles: List<VideoProfileOption>,
    onUpdateSettings: ((CameraSettings) -> CameraSettings) -> Unit,
    onDismiss: () -> Unit
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xEB121214))
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Surface(
            color = Color(0xFF1E1E22),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                horizontalArrangement = Arrangement.SpaceEvenly,
                modifier = Modifier.padding(vertical = 10.dp)
            ) {
                profiles.map { it.resolution }.distinct().forEach { res ->
                    val selected = settings.lastVideoResolution == res
                    Text(
                        text = res.label,
                        color = if (selected) AccentYellow else Color.White,
                        fontSize = 13.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier
                            .clickable {
                                onUpdateSettings { it.copy(lastVideoResolution = res) }
                            }
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }
        Surface(
            color = Color(0xFF1E1E22),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                horizontalArrangement = Arrangement.SpaceEvenly,
                modifier = Modifier.padding(vertical = 10.dp)
            ) {
                val optionsForRes = profiles.filter { it.resolution == settings.lastVideoResolution }
                optionsForRes.forEach { opt ->
                    val selected = settings.lastVideoFps == opt.fps
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "${opt.fps.fps}fps",
                            color = when {
                                !opt.supported -> Color.Gray
                                selected -> AccentYellow
                                else -> Color.White
                            },
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier
                                .clickable(enabled = opt.supported) {
                                    onUpdateSettings { it.copy(lastVideoFps = opt.fps) }
                                    onDismiss()
                                }
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                        if (!opt.supported) {
                            Text("N/A", color = Color.Gray, fontSize = 9.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FilterStrip(
    activeFilter: PhotoFilter,
    onSelectFilter: (PhotoFilter) -> Unit
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.Black.copy(alpha = 0.72f))
    ) {
        items(PhotoFilter.entries) { filter ->
            val selected = filter == activeFilter
            val cardScale by animateFloatAsState(
                targetValue = if (selected) 1.06f else 1f,
                animationSpec = MotionTokens.TactileBounceSpring,
                label = "filterScale"
            )
            val borderColor by animateColorAsState(
                targetValue = if (selected) AccentYellow else Color.White.copy(alpha = 0.2f),
                animationSpec = tween(MotionTokens.FastMs),
                label = "filterBorder"
            )
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .graphicsLayer {
                        scaleX = cardScale
                        scaleY = cardScale
                    }
                    .clickable { onSelectFilter(filter) }
            ) {
                val swatchColors = when (filter) {
                    PhotoFilter.ORIGINAL -> listOf(Color(0xFF3A3A40), Color(0xFF232328))
                    PhotoFilter.FRESH -> listOf(Color(0xFF4CAF50), Color(0xFF81C784))
                    PhotoFilter.VINTAGE -> listOf(Color(0xFFA1887F), Color(0xFF5D4037))
                    PhotoFilter.CLEAR -> listOf(Color(0xFF4FC3F7), Color(0xFF0288D1))
                    PhotoFilter.VIVID -> listOf(Color(0xFFFF7043), Color(0xFFAB47BC))
                    PhotoFilter.WARM -> listOf(Color(0xFFFFB74D), Color(0xFFE65100))
                    PhotoFilter.COOL -> listOf(Color(0xFF64B5F6), Color(0xFF1A237E))
                    PhotoFilter.MONO -> listOf(Color(0xFFBDBDBD), Color(0xFF424242))
                    PhotoFilter.BW -> listOf(Color(0xFFE0E0E0), Color(0xFF111111))
                }
                Box(
                    contentAlignment = Alignment.BottomCenter,
                    modifier = Modifier
                        .size(width = 58.dp, height = 52.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Brush.linearGradient(swatchColors))
                        .border(
                            width = if (selected) 2.dp else 1.dp,
                            color = borderColor,
                            shape = RoundedCornerShape(8.dp)
                        )
                ) {
                    if (filter.tag != null) {
                        Text(
                            text = filter.tag,
                            color = Color.Black,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(AccentYellow)
                                .padding(vertical = 1.dp)
                        )
                    }
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    text = filter.label,
                    color = if (selected) AccentYellow else Color.White,
                    fontSize = 10.sp
                )
            }
        }
    }
}

@Composable
fun ZoomChipsRow(
    rearLenses: List<LensInfo>,
    activeLens: LensInfo?,
    zoomRatio: Float,
    onSelectLens: (LensInfo) -> Unit,
    onSetZoomRatio: (Float) -> Unit
) {
    val uw = rearLenses.firstOrNull { it.role == LensRole.ULTRAWIDE }
    val main = rearLenses.firstOrNull { it.role == LensRole.MAIN }
    val tele = rearLenses.firstOrNull { it.role == LensRole.TELEPHOTO }
    var showZoomDial by remember { mutableStateOf(false) }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        val reduced = rememberReducedMotion()
        AnimatedVisibility(
            visible = showZoomDial && activeLens != null,
            enter = MotionTokens.bottomPanelEnter(reduced),
            exit = MotionTokens.bottomPanelExit(reduced)
        ) {
            if (activeLens != null) {
                val minZ = activeLens.minZoomRatio
                val maxZ = activeLens.maxZoomRatio.coerceAtMost(10f).coerceAtLeast(minZ + 0.5f)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .padding(horizontal = 24.dp, vertical = 4.dp)
                        .background(Color.Black.copy(alpha = 0.68f), RoundedCornerShape(22.dp))
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.width(230.dp)
                    ) {
                        Text(
                            text = "${"%.1f".format(zoomRatio)}x",
                            color = AccentYellow,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        IconButton(onClick = { showZoomDial = false }, modifier = Modifier.size(20.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Close Zoom", tint = Color.White, modifier = Modifier.size(13.dp))
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    // OxygenOS ticked horizontal zoom ruler
                    val frac = ((zoomRatio - minZ) / (maxZ - minZ)).coerceIn(0f, 1f)
                    Canvas(
                        modifier = Modifier
                            .width(230.dp)
                            .height(26.dp)
                            .pointerInput(minZ, maxZ, zoomRatio) {
                                detectHorizontalDragGestures { _, dragAmount ->
                                    val deltaFrac = -dragAmount / size.width.toFloat().coerceAtLeast(1f)
                                    val next = (zoomRatio + deltaFrac * (maxZ - minZ)).coerceIn(minZ, maxZ)
                                    onSetZoomRatio(next)
                                }
                            }
                    ) {
                        val tickCount = 30
                        val spacing = size.width / tickCount
                        val centerX = size.width / 2f
                        val shift = (frac - 0.5f) * size.width * 0.7f
                        for (i in 0..tickCount) {
                            val x = i * spacing - shift
                            if (x in 0f..size.width) {
                                val major = i % 5 == 0
                                val tickH = if (major) size.height * 0.65f else size.height * 0.35f
                                val top = (size.height - tickH) / 2f
                                drawLine(
                                    color = Color.White.copy(alpha = if (major) 0.85f else 0.4f),
                                    start = Offset(x, top),
                                    end = Offset(x, top + tickH),
                                    strokeWidth = if (major) 2.5f else 1.5f
                                )
                            }
                        }
                        // Center yellow indicator needle
                        drawLine(
                            color = Color(0xFFFFC107),
                            start = Offset(centerX, 0f),
                            end = Offset(centerX, size.height),
                            strokeWidth = 4f
                        )
                    }
                }
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
                .pointerInput(Unit) {
                    detectHorizontalDragGestures { _, dragAmount ->
                        if (kotlin.math.abs(dragAmount) > 6f) showZoomDial = true
                    }
                }
                .padding(horizontal = 6.dp, vertical = 3.dp)
        ) {
            if (uw != null) {
                ZoomChip(
                    text = "0.6",
                    selected = activeLens?.cameraId == uw.cameraId,
                    onClick = { onSelectLens(uw) }
                )
            }
            if (main != null) {
                ZoomChip(
                    text = if (activeLens?.cameraId == main.cameraId && zoomRatio > 1.05f && zoomRatio < 1.95f) {
                        "${"%.1f".format(zoomRatio)}x"
                    } else "1x",
                    selected = activeLens?.cameraId == main.cameraId && zoomRatio < 1.95f,
                    onClick = {
                        if (activeLens?.cameraId != main.cameraId) onSelectLens(main)
                        onSetZoomRatio(1.0f)
                    }
                )
                ZoomChip(
                    text = "2",
                    selected = activeLens?.cameraId == main.cameraId && zoomRatio >= 1.95f,
                    onClick = {
                        if (activeLens?.cameraId != main.cameraId) onSelectLens(main)
                        onSetZoomRatio(2.0f)
                    }
                )
            }
            if (tele != null) {
                ZoomChip(
                    text = "3",
                    selected = activeLens?.cameraId == tele.cameraId,
                    onClick = { onSelectLens(tele) }
                )
            }
        }
    }
}

@Composable
private fun ZoomChip(text: String, selected: Boolean, onClick: () -> Unit) {
    val bgColor by animateColorAsState(
        targetValue = if (selected) Color(0xFF2B2B2F) else Color.Transparent,
        animationSpec = tween(MotionTokens.FastMs),
        label = "zoomChipBg"
    )
    val textColor by animateColorAsState(
        targetValue = if (selected) AccentYellow else Color.White,
        animationSpec = tween(MotionTokens.FastMs),
        label = "zoomChipText"
    )
    val scale by animateFloatAsState(
        targetValue = if (selected) 1.08f else 1f,
        animationSpec = MotionTokens.TactileBounceSpring,
        label = "zoomChipScale"
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(bgColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            color = textColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun ModeSpecificPanel(
    mode: CameraMode,
    settings: CameraSettings,
    proState: ProManualState,
    activeLens: LensInfo?,
    rearLenses: List<LensInfo>,
    onUpdateSettings: ((CameraSettings) -> CameraSettings) -> Unit,
    onUpdatePro: ((ProManualState) -> ProManualState) -> Unit,
    onSelectLens: (LensInfo) -> Unit
) {
    when (mode) {
        CameraMode.PORTRAIT -> {
            val fStop = 1.4f + (1f - settings.portraitBlurStrength) * 6.6f
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(horizontal = 16.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "f${"%.1f".format(fStop)}",
                    color = AccentYellow,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.width(44.dp)
                )
                Slider(
                    value = settings.portraitBlurStrength,
                    onValueChange = { v -> onUpdateSettings { it.copy(portraitBlurStrength = v) } },
                    modifier = Modifier.weight(1f)
                )
            }
        }
        CameraMode.TIMELAPSE -> {
            val intervals = listOf(0.5f, 1f, 2f, 5f, 10f, 30f)
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(horizontal = 16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(intervals) { sec ->
                    FilterChip(
                        selected = settings.timelapseIntervalSec == sec,
                        onClick = { onUpdateSettings { it.copy(timelapseIntervalSec = sec) } },
                        label = { Text("${sec}s (${(30f * sec).toInt()}x)") }
                    )
                }
            }
        }
        CameraMode.DUAL_VIEW -> {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(vertical = 4.dp)
            ) {
                DualViewLayout.entries.forEach { layout ->
                    FilterChip(
                        selected = settings.dualViewLayout == layout,
                        onClick = { onUpdateSettings { it.copy(dualViewLayout = layout) } },
                        label = { Text(layout.label) }
                    )
                }
            }
        }
        CameraMode.PRO -> {
            ProControlDeck(
                proState = proState,
                proAssistance = settings.proAssistanceEnabled,
                activeLens = activeLens,
                rearLenses = rearLenses,
                onUpdatePro = onUpdatePro,
                onSelectLens = onSelectLens
            )
        }
        CameraMode.MACRO -> {
            val maxDiopters = activeLens?.minFocusDistanceDiopters?.coerceAtLeast(1f) ?: 10f
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Text("Macro Focus Distance (Peaking ON)", color = Color(0xFF00E5FF), fontSize = 11.sp)
                Slider(
                    value = proState.focusDistanceDiopters.coerceIn(0f, maxDiopters),
                    valueRange = 0f..maxDiopters,
                    onValueChange = { d -> onUpdatePro { it.copy(focusAuto = false, focusDistanceDiopters = d) } }
                )
            }
        }
        else -> Unit
    }
}

@Composable
private fun ProControlDeck(
    proState: ProManualState,
    proAssistance: Boolean,
    activeLens: LensInfo?,
    rearLenses: List<LensInfo>,
    onUpdatePro: ((ProManualState) -> ProManualState) -> Unit,
    onSelectLens: (LensInfo) -> Unit
) {
    var activeTab by remember { mutableStateOf("ISO") }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.Black.copy(alpha = 0.7f))
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        val distinctLenses = remember(rearLenses) { rearLenses.distinctBy { it.role } }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(distinctLenses) { lens ->
                FilterChip(
                    selected = activeLens?.cameraId == lens.cameraId,
                    onClick = { onSelectLens(lens) },
                    label = { Text(lens.role.label) }
                )
            }
            if (activeLens?.supportsRaw == true) {
                item {
                    FilterChip(
                        selected = proState.rawDng,
                        onClick = { onUpdatePro { it.copy(rawDng = !it.rawDng) } },
                        label = { Text("RAW") }
                    )
                }
            }
            item {
                FilterChip(
                    selected = proState.showHistogram,
                    onClick = { onUpdatePro { it.copy(showHistogram = !it.showHistogram) } },
                    label = { Text("Hist") }
                )
            }
            item {
                FilterChip(
                    selected = proState.showZebra,
                    onClick = { onUpdatePro { it.copy(showZebra = !it.showZebra) } },
                    label = { Text("Zebra") }
                )
            }
            item {
                FilterChip(
                    selected = proState.showPeaking,
                    onClick = { onUpdatePro { it.copy(showPeaking = !it.showPeaking) } },
                    label = { Text("Peak") }
                )
            }
        }

        val minIso = activeLens?.isoRange?.lower ?: 100
        val maxIso = (activeLens?.isoRange?.upper ?: 3200).coerceAtMost(6400)
        when (activeTab) {
            "ISO" -> Slider(
                value = proState.iso.toFloat().coerceIn(minIso.toFloat(), maxIso.toFloat()),
                valueRange = minIso.toFloat()..maxIso.toFloat(),
                onValueChange = { v -> onUpdatePro { it.copy(isoAuto = false, iso = v.toInt()) } }
            )
            "WB" -> Slider(
                value = proState.wbKelvin.toFloat(),
                valueRange = 2500f..8000f,
                onValueChange = { v -> onUpdatePro { it.copy(wbAuto = false, wbKelvin = v.toInt()) } }
            )
            "Focus" -> {
                val maxD = activeLens?.minFocusDistanceDiopters?.coerceAtLeast(1f) ?: 10f
                Slider(
                    value = proState.focusDistanceDiopters.coerceIn(0f, maxD),
                    valueRange = 0f..maxD,
                    onValueChange = { d -> onUpdatePro { it.copy(focusAuto = false, focusDistanceDiopters = d) } }
                )
            }
            "Shutter" -> {
                val ms = (proState.shutterNs / 1_000_000f).coerceIn(1f, 500f)
                Slider(
                    value = ms,
                    valueRange = 1f..500f,
                    onValueChange = { m -> onUpdatePro { it.copy(shutterAuto = false, shutterNs = (m * 1_000_000L).toLong()) } }
                )
            }
        }

        // Bottom OxygenOS Pro parameter strip: Reset | ISO | Shutter | Focus | WB
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            IconButton(
                onClick = {
                    onUpdatePro {
                        it.copy(isoAuto = true, shutterAuto = true, focusAuto = true, wbAuto = true)
                    }
                },
                modifier = Modifier.size(28.dp)
            ) {
                Icon(Icons.Default.Refresh, contentDescription = "Reset Pro", tint = Color.White, modifier = Modifier.size(16.dp))
            }
            ProParamPill(
                label = "ISO",
                value = if (proState.isoAuto) "AUTO" else "${proState.iso}",
                selected = activeTab == "ISO",
                onClick = { activeTab = "ISO" }
            )
            ProParamPill(
                label = "Shutter",
                value = if (proState.shutterAuto) "AUTO" else "1/${(1_000_000_000L / proState.shutterNs.coerceAtLeast(1L)).coerceAtLeast(1)}",
                selected = activeTab == "Shutter",
                onClick = { activeTab = "Shutter" }
            )
            ProParamPill(
                label = "Focus",
                value = if (proState.focusAuto) "AUTO" else "${"%.2f".format(proState.focusDistanceDiopters)}",
                selected = activeTab == "Focus",
                onClick = { activeTab = "Focus" }
            )
            ProParamPill(
                label = "WB",
                value = if (proState.wbAuto) "AUTO" else "${proState.wbKelvin}K",
                selected = activeTab == "WB",
                onClick = { activeTab = "WB" }
            )
        }
    }
}

@Composable
private fun ProParamPill(label: String, value: String, selected: Boolean, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(value, color = if (selected) AccentYellow else Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Text(label, color = if (selected) AccentYellow else Color.Gray, fontSize = 9.sp)
    }
}

@Composable
fun MoreModesSheet(
    availableModes: List<CameraMode>,
    currentMode: CameraMode,
    onSelectMode: (CameraMode) -> Unit,
    onDismiss: () -> Unit
) {
    val extraModes = availableModes.filter { !it.inMainCarousel }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xF50B0B0D))
            .padding(20.dp)
    ) {
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("MORE MODES", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            IconButton(onClick = onDismiss) {
                Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
            }
        }
        Spacer(Modifier.height(10.dp))
        val reducedMore = rememberReducedMotion()
        extraModes.chunked(3).forEachIndexed { rowIdx, rowModes ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp)
            ) {
                rowModes.forEachIndexed { colIdx, m ->
                    val selected = m == currentMode
                    val idx = rowIdx * 3 + colIdx
                    val tileAlpha = remember { Animatable(if (reducedMore) 1f else 0f) }
                    val tileOffset = remember { Animatable(if (reducedMore) 0f else 18f) }
                    LaunchedEffect(Unit) {
                        if (!reducedMore) {
                            delay(idx * 22L)
                            tileAlpha.animateTo(1f, tween(MotionTokens.FastMs, easing = MotionTokens.FastOutSlowIn))
                        }
                    }
                    LaunchedEffect(Unit) {
                        if (!reducedMore) {
                            delay(idx * 22L)
                            tileOffset.animateTo(0f, MotionTokens.SmoothSettleSpring)
                        }
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .height(64.dp)
                            .graphicsLayer {
                                alpha = tileAlpha.value
                                translationY = tileOffset.value
                            }
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (selected) AccentYellow.copy(alpha = 0.2f) else Color(0xFF1A1A1E))
                            .border(
                                1.dp,
                                if (selected) AccentYellow else Color.White.copy(alpha = 0.1f),
                                RoundedCornerShape(14.dp)
                            )
                            .clickable {
                                onSelectMode(m)
                                onDismiss()
                            }
                    ) {
                        Text(
                            text = m.label,
                            color = if (selected) AccentYellow else Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                repeat(3 - rowModes.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
fun BottomCaptureBar(
    currentMode: CameraMode,
    isRecording: Boolean,
    isRecordingPaused: Boolean,
    lastSavedUri: Uri?,
    quickShareEnabled: Boolean,
    motionStateFlow: StateFlow<MotionState>,
    showingMore: Boolean,
    onSelectMode: (CameraMode) -> Unit,
    onToggleMore: () -> Unit,
    onShutter: () -> Unit,
    onShutterLongPressStart: () -> Unit,
    onShutterLongPressEnd: () -> Unit,
    onPauseResume: () -> Unit,
    onStillDuringVideo: () -> Unit,
    onFlipCamera: () -> Unit,
    onOpenGallery: () -> Unit,
    onShareLastMedia: () -> Unit
) {
    val isVideoFamily = currentMode == CameraMode.VIDEO ||
        currentMode == CameraMode.SLOMO ||
        currentMode == CameraMode.TIMELAPSE

    val motion by motionStateFlow.collectAsStateWithLifecycle()
    val smoothRotation by rememberMotionRotation(motion.iconRotationDegrees)
    val reducedMotion = rememberReducedMotion()
    val mainTabs = listOf(CameraMode.NIGHT, CameraMode.VIDEO, CameraMode.PHOTO, CameraMode.PORTRAIT)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.Black)
            .padding(bottom = 22.dp, top = 8.dp)
    ) {
        // Main OxygenOS mode row: NIGHT | VIDEO | PHOTO | PORTRAIT | MORE
        Row(
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
        ) {
            mainTabs.forEach { mode ->
                val selected = mode == currentMode && !showingMore
                ModeTabItem(
                    label = mode.label,
                    selected = selected,
                    enabled = !isRecording,
                    onClick = { onSelectMode(mode) }
                )
            }
            val moreSelected = showingMore || !currentMode.inMainCarousel
            ModeTabItem(
                label = if (!currentMode.inMainCarousel) currentMode.label else "MORE",
                selected = moreSelected,
                enabled = !isRecording,
                onClick = onToggleMore
            )
        }

        Spacer(Modifier.height(12.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly,
            modifier = Modifier.fillMaxWidth()
        ) {
            // Left: Last photo thumbnail (with pop-in spring & Quick-share swipe up) or Pause/Resume
            if (isRecording) {
                IconButton(onClick = onPauseResume) {
                    Icon(
                        imageVector = if (isRecordingPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                        contentDescription = "Pause/Resume",
                        tint = Color.White,
                        modifier = Modifier.size(30.dp)
                    )
                }
            } else {
                val thumbScale = remember { Animatable(1f) }
                LaunchedEffect(lastSavedUri) {
                    if (lastSavedUri != null && !reducedMotion) {
                        thumbScale.snapTo(0.76f)
                        thumbScale.animateTo(1f, MotionTokens.TactileBounceSpring)
                    }
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(48.dp)
                        .graphicsLayer {
                            scaleX = thumbScale.value
                            scaleY = thumbScale.value
                        }
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF1E1E22))
                        .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
                        .clickable(enabled = lastSavedUri != null, onClick = onOpenGallery)
                        .pointerInput(quickShareEnabled, lastSavedUri) {
                            if (quickShareEnabled && lastSavedUri != null) {
                                detectVerticalDragGestures { _, dragAmount ->
                                    if (dragAmount < -24f) onShareLastMedia()
                                }
                            }
                        }
                ) {
                    Icon(
                        imageVector = Icons.Default.PhotoCamera,
                        contentDescription = "Gallery",
                        tint = Color.White,
                        modifier = Modifier
                            .size(22.dp)
                            .graphicsLayer { rotationZ = smoothRotation }
                    )
                }
            }

            // Center: Large Shutter Button with tactile squash-and-bounce & smooth record morph
            val shutterInteraction = remember { MutableInteractionSource() }
            val isPressed by shutterInteraction.collectIsPressedAsState()
            val pressScale by animateFloatAsState(
                targetValue = if (isPressed) 0.90f else 1f,
                animationSpec = if (reducedMotion) tween(0) else MotionTokens.TactileBounceSpring,
                label = "shutterPressScale"
            )
            val innerSize by animateDpAsState(
                targetValue = if (isRecording) 30.dp else 62.dp,
                animationSpec = tween(MotionTokens.StandardMs, easing = MotionTokens.FastOutSlowIn),
                label = "shutterInnerSize"
            )
            val innerRadius by animateDpAsState(
                targetValue = if (isRecording) 8.dp else 31.dp,
                animationSpec = tween(MotionTokens.StandardMs, easing = MotionTokens.FastOutSlowIn),
                label = "shutterInnerRadius"
            )
            val innerColor by animateColorAsState(
                targetValue = when {
                    isRecording -> Color(0xFFFF3B30)
                    isVideoFamily -> Color(0xFFFF3B30)
                    else -> Color.White
                },
                animationSpec = tween(MotionTokens.FastMs),
                label = "shutterColor"
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(76.dp)
                    .graphicsLayer {
                        scaleX = pressScale
                        scaleY = pressScale
                    }
                    .clip(CircleShape)
                    .border(3.5.dp, Color.White, CircleShape)
                    .clickable(
                        interactionSource = shutterInteraction,
                        indication = null,
                        onClick = onShutter
                    )
                    .pointerInput(Unit) {
                        detectVerticalDragGestures(
                            onDragEnd = onShutterLongPressEnd,
                            onDragCancel = onShutterLongPressEnd,
                            onVerticalDrag = { _, _ -> }
                        )
                    }
            ) {
                Box(
                    modifier = Modifier
                        .size(innerSize)
                        .clip(RoundedCornerShape(innerRadius))
                        .background(innerColor)
                )
            }

            // Right: Camera Flip (with 180-deg spin) or Still-During-Video
            if (isRecording) {
                IconButton(onClick = onStillDuringVideo) {
                    Icon(
                        imageVector = Icons.Default.ShutterSpeed,
                        contentDescription = "Capture Still",
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                }
            } else {
                var flipSpinCount by remember { mutableStateOf(0) }
                val flipSpinDeg by animateFloatAsState(
                    targetValue = flipSpinCount * 180f,
                    animationSpec = if (reducedMotion) tween(0) else MotionTokens.SmoothSettleSpring,
                    label = "flipSpin"
                )
                IconButton(
                    onClick = {
                        flipSpinCount++
                        onFlipCamera()
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF1E1E22))
                ) {
                    Icon(
                        imageVector = Icons.Default.Cameraswitch,
                        contentDescription = "Flip Camera",
                        tint = Color.White,
                        modifier = Modifier
                            .size(24.dp)
                            .graphicsLayer { rotationZ = smoothRotation + flipSpinDeg }
                    )
                }
            }
        }
    }
}

@Composable
private fun ModeTabItem(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val textColor by animateColorAsState(
        targetValue = if (selected) AccentYellow else Color.White.copy(alpha = 0.72f),
        animationSpec = tween(MotionTokens.FastMs),
        label = "modeTabColor"
    )
    val scale by animateFloatAsState(
        targetValue = if (selected) 1.06f else 1f,
        animationSpec = MotionTokens.SnappySpring,
        label = "modeTabScale"
    )
    val dotAlpha by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = tween(MotionTokens.FastMs),
        label = "modeTabDot"
    )
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 4.dp, horizontal = 6.dp)
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold
        )
        Spacer(Modifier.height(3.dp))
        Box(
            modifier = Modifier
                .width(14.dp)
                .height(2.5.dp)
                .graphicsLayer { alpha = dotAlpha }
                .clip(CircleShape)
                .background(AccentYellow)
        )
    }
}

private fun formatSeconds(sec: Long): String {
    val m = sec / 60
    val s = sec % 60
    return "%02d:%02d".format(m, s)
}
