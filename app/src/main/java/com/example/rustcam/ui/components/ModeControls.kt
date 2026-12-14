package com.example.rustcam.ui.components

import android.net.Uri
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.FlashAuto
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Highlight
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShutterSpeed
import androidx.compose.material.icons.filled.VideoStable
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.rustcam.model.CameraMode
import com.example.rustcam.model.CameraSettings
import com.example.rustcam.model.DualViewLayout
import com.example.rustcam.model.FlashMode
import com.example.rustcam.model.LensInfo
import com.example.rustcam.model.LensRole
import com.example.rustcam.model.ProManualState
import com.example.rustcam.model.VideoProfileOption

@Composable
fun TopControlBar(
    mode: CameraMode,
    settings: CameraSettings,
    iconRotation: Float,
    isRecording: Boolean,
    recordingElapsedSec: Long,
    estimatedMinutes: Long,
    onCycleFlash: () -> Unit,
    onToggleUltraSteady: () -> Unit,
    onOpenVideoQualitySheet: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isVideoFamily = mode == CameraMode.VIDEO || mode == CameraMode.SLOMO || mode == CameraMode.TIMELAPSE

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = modifier
            .fillMaxWidth()
            .background(Color.Black.copy(alpha = 0.45f))
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        // TOP-LEFT: Flash / Torch control (always visible & usable)
        IconButton(onClick = onCycleFlash) {
            val icon = when (settings.lastFlashMode) {
                FlashMode.OFF -> Icons.Default.FlashOff
                FlashMode.AUTO -> Icons.Default.FlashAuto
                FlashMode.ON -> Icons.Default.FlashOn
                FlashMode.TORCH -> Icons.Default.Highlight
            }
            val tint = if (settings.lastFlashMode == FlashMode.OFF) Color.White else Color(0xFFFFC107)
            Icon(
                imageVector = icon,
                contentDescription = "Flash ${settings.lastFlashMode.label}",
                tint = tint,
                modifier = Modifier.rotate(iconRotation)
            )
        }

        if (isRecording) {
            Surface(color = Color(0xCCFF3B30), shape = RoundedCornerShape(16.dp)) {
                Text(
                    text = "${formatSeconds(recordingElapsedSec)}  •  ~${estimatedMinutes}m left",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                )
            }
        } else if (isVideoFamily) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // ULTRA STEADY toggle in top bar for all video modes
                Surface(
                    color = if (settings.ultraSteady) Color(0xFFFFC107) else Color.White.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.clickable(onClick = onToggleUltraSteady)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.VideoStable,
                            contentDescription = "Ultra Steady",
                            tint = if (settings.ultraSteady) Color.Black else Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (settings.ultraSteady) "Steady ON" else "Steady",
                            color = if (settings.ultraSteady) Color.Black else Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                // Video resolution / FPS pill
                Surface(
                    color = Color.White.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.clickable(onClick = onOpenVideoQualitySheet)
                ) {
                    val label = when (mode) {
                        CameraMode.SLOMO -> "${settings.slomoFps}fps"
                        CameraMode.TIMELAPSE -> "${settings.lastVideoResolution.label} • ${settings.timelapseIntervalSec}s"
                        else -> "${settings.lastVideoResolution.label} ${settings.lastVideoFps.fps}"
                    }
                    Text(
                        text = label,
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        } else {
            Text(
                text = mode.label.uppercase(),
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.2.sp
            )
        }

        IconButton(onClick = onOpenSettings, enabled = !isRecording) {
            Icon(
                imageVector = Icons.Default.Settings,
                contentDescription = "Settings",
                tint = Color.White,
                modifier = Modifier.rotate(iconRotation)
            )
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

    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        if (uw != null) {
            ZoomChip(
                text = "0.6x",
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
                text = "2x",
                selected = activeLens?.cameraId == main.cameraId && zoomRatio >= 1.95f,
                onClick = {
                    if (activeLens?.cameraId != main.cameraId) onSelectLens(main)
                    onSetZoomRatio(2.0f)
                }
            )
        }
        if (tele != null) {
            ZoomChip(
                text = "3x",
                selected = activeLens?.cameraId == tele.cameraId,
                onClick = { onSelectLens(tele) }
            )
        }
    }
}

@Composable
private fun ZoomChip(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .clip(CircleShape)
            .background(if (selected) Color(0xFFFFC107) else Color.White.copy(alpha = 0.14f))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
        Text(
            text = text,
            color = if (selected) Color.Black else Color.White,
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
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.5f))
                    .padding(horizontal = 20.dp, vertical = 6.dp)
            ) {
                val fStop = 1.4f + (1f - settings.portraitBlurStrength) * 6.6f
                Text("Aperture f/${"%.1f".format(fStop)}", color = Color(0xFFFFC107), fontSize = 11.sp)
                Slider(
                    value = settings.portraitBlurStrength,
                    onValueChange = { v -> onUpdateSettings { it.copy(portraitBlurStrength = v) } }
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
                Text(
                    text = "Macro Focus Distance (Peaking ON)",
                    color = Color(0xFF00E5FF),
                    fontSize = 11.sp
                )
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
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.Black.copy(alpha = 0.65f))
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        if (proAssistance) {
            Text(
                text = "Hint: Keep ISO low (100-400) for clean shadows; enable Zebra to guard highlights.",
                color = Color(0xFF00E5FF),
                fontSize = 10.sp,
                modifier = Modifier.padding(bottom = 4.dp)
            )
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(rearLenses) { lens ->
                FilterChip(
                    selected = activeLens?.cameraId == lens.cameraId,
                    onClick = { onSelectLens(lens) },
                    label = { Text("${lens.role.label} (${lens.cameraId})") }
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

        // ISO & WB quick sliders
        val minIso = activeLens?.isoRange?.lower ?: 100
        val maxIso = (activeLens?.isoRange?.upper ?: 3200).coerceAtMost(6400)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = if (proState.isoAuto) "ISO AUTO" else "ISO ${proState.iso}",
                color = Color.White,
                fontSize = 11.sp,
                modifier = Modifier
                    .width(74.dp)
                    .clickable { onUpdatePro { it.copy(isoAuto = !it.isoAuto) } }
            )
            Slider(
                value = proState.iso.toFloat().coerceIn(minIso.toFloat(), maxIso.toFloat()),
                valueRange = minIso.toFloat()..maxIso.toFloat(),
                onValueChange = { v -> onUpdatePro { it.copy(isoAuto = false, iso = v.toInt()) } },
                modifier = Modifier.weight(1f)
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = if (proState.wbAuto) "WB AUTO" else "${proState.wbKelvin}K",
                color = Color.White,
                fontSize = 11.sp,
                modifier = Modifier
                    .width(74.dp)
                    .clickable { onUpdatePro { it.copy(wbAuto = !it.wbAuto) } }
            )
            Slider(
                value = proState.wbKelvin.toFloat(),
                valueRange = 2500f..8000f,
                onValueChange = { v -> onUpdatePro { it.copy(wbAuto = false, wbKelvin = v.toInt()) } },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
fun BottomCaptureBar(
    modes: List<CameraMode>,
    currentMode: CameraMode,
    isRecording: Boolean,
    isRecordingPaused: Boolean,
    lastSavedUri: Uri?,
    iconRotation: Float,
    onSelectMode: (CameraMode) -> Unit,
    onShutter: () -> Unit,
    onPauseResume: () -> Unit,
    onStillDuringVideo: () -> Unit,
    onFlipCamera: () -> Unit,
    onOpenGallery: () -> Unit
) {
    val isVideoFamily = currentMode == CameraMode.VIDEO ||
        currentMode == CameraMode.SLOMO ||
        currentMode == CameraMode.TIMELAPSE

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.Black.copy(alpha = 0.72f))
            .padding(bottom = 16.dp, top = 8.dp)
    ) {
        // Swipeable mode carousel
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = PaddingValues(horizontal = 24.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(modes) { mode ->
                val selected = mode == currentMode
                Text(
                    text = mode.label,
                    color = if (selected) Color(0xFFFFC107) else Color.White.copy(alpha = 0.7f),
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                    modifier = Modifier
                        .clickable(enabled = !isRecording) { onSelectMode(mode) }
                        .padding(vertical = 6.dp)
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly,
            modifier = Modifier.fillMaxWidth()
        ) {
            // Left: Last photo thumbnail or Pause/Resume during video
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
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.14f))
                        .border(1.dp, Color.White.copy(alpha = 0.4f), CircleShape)
                        .clickable(enabled = lastSavedUri != null, onClick = onOpenGallery)
                ) {
                    Icon(
                        imageVector = Icons.Default.PhotoCamera,
                        contentDescription = "Gallery",
                        tint = Color.White,
                        modifier = Modifier
                            .size(22.dp)
                            .rotate(iconRotation)
                    )
                }
            }

            // Center: Large Shutter Button
            val innerColor by animateColorAsState(
                targetValue = when {
                    isRecording -> Color(0xFFFF3B30)
                    isVideoFamily -> Color(0xFFFF453A)
                    else -> Color.White
                },
                label = "shutterColor"
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(76.dp)
                    .clip(CircleShape)
                    .border(4.dp, Color.White, CircleShape)
                    .clickable(onClick = onShutter)
            ) {
                Box(
                    modifier = Modifier
                        .size(if (isRecording) 32.dp else 60.dp)
                        .clip(if (isRecording) RoundedCornerShape(8.dp) else CircleShape)
                        .background(innerColor)
                )
            }

            // Right: Camera Flip or Still-During-Video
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
                IconButton(onClick = onFlipCamera) {
                    Icon(
                        imageVector = Icons.Default.Cameraswitch,
                        contentDescription = "Flip Camera",
                        tint = Color.White,
                        modifier = Modifier
                            .size(30.dp)
                            .rotate(iconRotation)
                    )
                }
            }
        }
    }
}

private fun formatSeconds(sec: Long): String {
    val m = sec / 60
    val s = sec % 60
    return "%02d:%02d".format(m, s)
}
