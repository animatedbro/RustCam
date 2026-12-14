package com.example.rustcam.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.FilterVintage
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.rustcam.model.FlashMode
import com.example.rustcam.model.FocusReticleState
import com.example.rustcam.model.GridType
import com.example.rustcam.model.QrKind
import com.example.rustcam.model.QrScanResult
import com.example.rustcam.sensors.MotionState
import com.example.rustcam.ui.theme.MotionTokens
import com.example.rustcam.ui.theme.rememberReducedMotion
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun ViewfinderOverlays(
    gridType: GridType,
    showLevel: Boolean,
    useFrontCamera: Boolean,
    flashMode: FlashMode,
    motionStateFlow: StateFlow<MotionState>,
    focusReticle: FocusReticleState,
    evSteps: Int,
    onEvDelta: (Int) -> Unit,
    overlayFrameFlow: StateFlow<Pair<Bitmap?, Long>>,
    showHistogram: Boolean,
    histogramFlow: StateFlow<IntArray>,
    showTelescopeMap: Boolean,
    zoomRatio: Float,
    nightProgress: Pair<Int, Int>?,
    timerRemainingSec: Int,
    qrResult: QrScanResult?,
    onDismissQr: () -> Unit,
    showDirtyLensBanner: Boolean,
    onDismissDirtyLens: () -> Unit,
    thermalWarning: String?,
    capturePulseTick: Long,
    switchingCamera: Boolean,
    onToggleFilters: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val reducedMotion = rememberReducedMotion()

    // Crisp shutter-blink flash on photo capture
    val shutterFlashAlpha = remember { Animatable(0f) }
    LaunchedEffect(capturePulseTick) {
        if (capturePulseTick > 0L && !reducedMotion) {
            shutterFlashAlpha.snapTo(0.45f)
            shutterFlashAlpha.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 120, easing = MotionTokens.CrispExit)
            )
        }
    }

    // Smooth dark veil during camera flip / lens switch to mask hardware session rebuild
    val switchVeilAlpha by animateFloatAsState(
        targetValue = if (switchingCamera) 0.55f else 0f,
        animationSpec = tween(
            durationMillis = if (switchingCamera) MotionTokens.InstantMs else MotionTokens.FastMs,
            easing = MotionTokens.FastOutSlowIn
        ),
        label = "switchVeil"
    )

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val widthPx = constraints.maxWidth.toFloat()
        val heightPx = constraints.maxHeight.toFloat()

        // Front camera screen fill-light ring when Flash is ON / Always on
        if (useFrontCamera && (flashMode == FlashMode.ON || flashMode == FlashMode.TORCH)) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(Color.Transparent, Color(0xCCFFF8E1)),
                            radius = widthPx * 0.72f
                        )
                    )
            )
        }

        // 1. Isolated Rust Focus Peaking / Zebra RGBA overlay
        PeakingZebraOverlay(overlayFrameFlow = overlayFrameFlow)

        // 2. Composition Grid (3x3, Diagonal, Golden Ratio)
        if (gridType != GridType.OFF) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val gridColor = Color.White.copy(alpha = 0.25f)
                when (gridType) {
                    GridType.GRID_3X3 -> {
                        val thirdW = size.width / 3f
                        val thirdH = size.height / 3f
                        drawLine(gridColor, Offset(thirdW, 0f), Offset(thirdW, size.height), 1.5f)
                        drawLine(gridColor, Offset(thirdW * 2f, 0f), Offset(thirdW * 2f, size.height), 1.5f)
                        drawLine(gridColor, Offset(0f, thirdH), Offset(size.width, thirdH), 1.5f)
                        drawLine(gridColor, Offset(0f, thirdH * 2f), Offset(size.width, thirdH * 2f), 1.5f)
                    }
                    GridType.DIAGONAL -> {
                        drawLine(gridColor, Offset(0f, 0f), Offset(size.width, size.height), 1.5f)
                        drawLine(gridColor, Offset(size.width, 0f), Offset(0f, size.height), 1.5f)
                    }
                    GridType.GOLDEN -> {
                        val x1 = size.width * 0.382f
                        val x2 = size.width * 0.618f
                        val y1 = size.height * 0.382f
                        val y2 = size.height * 0.618f
                        drawLine(gridColor, Offset(x1, 0f), Offset(x1, size.height), 1.5f)
                        drawLine(gridColor, Offset(x2, 0f), Offset(x2, size.height), 1.5f)
                        drawLine(gridColor, Offset(0f, y1), Offset(size.width, y1), 1.5f)
                        drawLine(gridColor, Offset(0f, y2), Offset(size.width, y2), 1.5f)
                    }
                    GridType.OFF -> Unit
                }
            }
        }

        // 2b. Isolated Gyro Horizon Level (never recomposes parent on sensor ticks)
        if (showLevel) {
            HorizonLevelOverlay(motionStateFlow = motionStateFlow)
        }

        // 3. Tap-to-focus / Focus Lock reticle + Sun EV vertical slider
        AnimatedVisibility(
            visible = focusReticle.visible,
            enter = MotionTokens.reticleEnter(reducedMotion),
            exit = MotionTokens.reticleExit(reducedMotion)
        ) {
            val rx = (focusReticle.normX * widthPx).roundToInt()
            val ry = (focusReticle.normY * heightPx).roundToInt()
            val boxSizePx = with(LocalDensity.current) { 72.dp.roundToPx() }
            val ringColor by animateColorAsState(
                targetValue = when {
                    focusReticle.trackingActive -> Color(0xFF00E5FF)
                    focusReticle.locked -> Color(0xFFFFC107)
                    else -> Color.White
                },
                animationSpec = tween(MotionTokens.FastMs),
                label = "reticleColor"
            )
            val lockScale by animateFloatAsState(
                targetValue = if (focusReticle.locked) 0.94f else 1f,
                animationSpec = if (reducedMotion) tween(0) else MotionTokens.TactileBounceSpring,
                label = "reticleLockScale"
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.offset {
                    IntOffset(
                        (rx - boxSizePx / 2).coerceIn(8, (widthPx - boxSizePx - 48).roundToInt().coerceAtLeast(8)),
                        (ry - boxSizePx / 2).coerceIn(8, (heightPx - boxSizePx).roundToInt().coerceAtLeast(8))
                    )
                }
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(72.dp)
                        .graphicsLayer {
                            scaleX = lockScale
                            scaleY = lockScale
                        }
                        .border(1.8.dp, ringColor, RoundedCornerShape(4.dp))
                ) {
                    if (focusReticle.locked) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = "AE/AF Locked",
                            tint = ringColor,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(4.dp)
                                .size(14.dp)
                        )
                    }
                    if (focusReticle.trackingActive) {
                        Text(
                            text = "LOCK",
                            color = ringColor,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 2.dp)
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                // OxygenOS-style vertical brightness (EV) slider track
                val evNorm = ((evSteps.coerceIn(-12, 12) + 12) / 24f)
                val trackHeightDp = 96.dp
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .width(28.dp)
                        .height(trackHeightDp)
                        .pointerInput(evSteps) {
                            var accum = 0f
                            detectVerticalDragGestures { _, dragAmount ->
                                accum -= dragAmount
                                if (abs(accum) > 10f) {
                                    val stepDelta = (accum / 10f).toInt()
                                    if (stepDelta != 0) {
                                        accum -= stepDelta * 10f
                                        onEvDelta(stepDelta)
                                    }
                                }
                            }
                        }
                ) {
                    // Thin vertical track line
                    Box(
                        modifier = Modifier
                            .width(2.dp)
                            .height(trackHeightDp - 16.dp)
                            .background(Color.White.copy(alpha = 0.45f), RoundedCornerShape(1.dp))
                    )
                    // Moving Sun icon along track
                    val offsetYDp = ((0.5f - evNorm) * 76f).dp
                    Icon(
                        imageVector = Icons.Default.WbSunny,
                        contentDescription = "Brightness",
                        tint = Color(0xFFFFC107),
                        modifier = Modifier
                            .offset(y = offsetYDp)
                            .size(18.dp)
                            .background(Color.Black.copy(alpha = 0.45f), CircleShape)
                            .padding(2.dp)
                    )
                }
            }
        }

        // 4. Isolated Live Histogram (Pro mode)
        AnimatedVisibility(
            visible = showHistogram,
            enter = fadeIn(tween(MotionTokens.FastMs)) + scaleIn(initialScale = 0.92f),
            exit = fadeOut(tween(MotionTokens.FastMs)),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 12.dp, end = 12.dp)
        ) {
            LiveHistogramOverlay(histogramFlow = histogramFlow)
        }

        // 5. Telescope PiP Zoom Map
        AnimatedVisibility(
            visible = showTelescopeMap && zoomRatio > 1.5f,
            enter = fadeIn(tween(MotionTokens.FastMs)) + scaleIn(initialScale = 0.9f),
            exit = fadeOut(tween(MotionTokens.FastMs)),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 12.dp, end = 12.dp)
        ) {
            TelescopeZoomMap(zoomRatio = zoomRatio)
        }

        // 6. Floating Right-Side Filter Button (OxygenOS style)
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 14.dp, bottom = 52.dp)
                .size(36.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.48f))
                .border(1.dp, Color.White.copy(alpha = 0.3f), CircleShape)
                .clickable(onClick = onToggleFilters)
        ) {
            Icon(
                imageVector = Icons.Default.FilterVintage,
                contentDescription = "Filters",
                tint = Color.White,
                modifier = Modifier.size(18.dp)
            )
        }

        // 7. Night Mode Countdown Ring
        AnimatedVisibility(
            visible = nightProgress != null,
            enter = fadeIn(tween(MotionTokens.FastMs)) + scaleIn(initialScale = 0.92f),
            exit = fadeOut(tween(MotionTokens.FastMs)) + scaleOut(targetScale = 0.92f),
            modifier = Modifier.align(Alignment.Center)
        ) {
            nightProgress?.let { (cur, total) ->
                Surface(
                    color = Color.Black.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(24.dp)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp)
                    ) {
                        CircularProgressIndicator(
                            progress = { cur.toFloat() / total.coerceAtLeast(1) },
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Hold still ($cur/$total)",
                            color = Color.White,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }

        // 8. Shutter Countdown Timer
        AnimatedVisibility(
            visible = timerRemainingSec > 0,
            enter = fadeIn(tween(MotionTokens.InstantMs)) + scaleIn(initialScale = 1.2f),
            exit = fadeOut(tween(MotionTokens.InstantMs)),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Text(
                text = "$timerRemainingSec",
                color = Color.White,
                fontSize = 72.sp,
                fontWeight = FontWeight.Bold
            )
        }

        // 9. Top Banners: Compact Thermal warning, Dirty lens, QR chip
        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 10.dp, start = 16.dp, end = 16.dp)
        ) {
            AnimatedVisibility(
                visible = thermalWarning != null,
                enter = MotionTokens.drawerEnter(reducedMotion),
                exit = MotionTokens.drawerExit(reducedMotion)
            ) {
                thermalWarning?.let { msg ->
                    Surface(
                        color = Color(0xCC261A00),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        ) {
                            Icon(Icons.Default.Warning, contentDescription = null, tint = Color(0xFFFFC107), modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(msg, color = Color(0xFFFFC107), fontSize = 11.sp)
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = showDirtyLensBanner,
                enter = MotionTokens.drawerEnter(reducedMotion),
                exit = MotionTokens.drawerExit(reducedMotion)
            ) {
                Surface(
                    color = Color(0xCC1E1E22),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
                    ) {
                        Text(
                            text = "Lens may be dirty. Wipe it for sharper photos.",
                            color = Color(0xFFFFC107),
                            fontSize = 12.sp,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        IconButton(onClick = onDismissDirtyLens, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Dismiss", tint = Color.White, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = qrResult != null,
                enter = MotionTokens.drawerEnter(reducedMotion),
                exit = MotionTokens.drawerExit(reducedMotion)
            ) {
                qrResult?.let { qr ->
                    Surface(
                        color = Color(0xE6141418),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.clickable {
                            if (qr.kind == QrKind.URL) {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(qr.rawText)))
                                }
                            } else {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("QR", qr.rawText))
                                Toast.makeText(context, "Copied QR text", Toast.LENGTH_SHORT).show()
                            }
                        }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp)
                        ) {
                            Icon(Icons.Default.QrCode2, contentDescription = null, tint = Color(0xFF00E5FF), modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = qr.rawText,
                                color = Color.White,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.width(190.dp)
                            )
                            Icon(Icons.Default.ContentCopy, contentDescription = "Action", tint = Color(0xFFFFC107), modifier = Modifier.size(16.dp))
                            IconButton(onClick = onDismissQr, modifier = Modifier.size(26.dp)) {
                                Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }
            }
        }

        // 10. Camera switch veil & Shutter-blink feedback (GPU alpha only)
        if (switchVeilAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = switchVeilAlpha }
                    .background(Color.Black)
            )
        }
        if (shutterFlashAlpha.value > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = shutterFlashAlpha.value }
                    .background(Color.Black)
            )
        }
    }
}

@Composable
private fun PeakingZebraOverlay(overlayFrameFlow: StateFlow<Pair<Bitmap?, Long>>) {
    val frame by overlayFrameFlow.collectAsStateWithLifecycle()
    val bmp = frame.first ?: return
    val tick = frame.second
    Canvas(modifier = Modifier.fillMaxSize()) {
        // Reference tick so Compose invalidates the draw pass when the pooled bitmap pixels update
        if (tick >= 0L) {
            drawImage(
                image = bmp.asImageBitmap(),
                dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt())
            )
        }
    }
}

@Composable
private fun HorizonLevelOverlay(motionStateFlow: StateFlow<MotionState>) {
    val motion by motionStateFlow.collectAsStateWithLifecycle()
    val smoothRoll by animateFloatAsState(
        targetValue = motion.rollDegrees,
        animationSpec = MotionTokens.SmoothSettleSpring,
        label = "horizonRoll"
    )
    Canvas(modifier = Modifier.fillMaxSize()) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val isFlat = abs(smoothRoll) < 1.5f
        val levelColor = if (isFlat) Color(0xFF30D158) else Color.White.copy(alpha = 0.7f)
        rotate(degrees = -smoothRoll, pivot = Offset(cx, cy)) {
            drawLine(levelColor, Offset(cx - 80f, cy), Offset(cx - 24f, cy), 3f)
            drawLine(levelColor, Offset(cx + 24f, cy), Offset(cx + 80f, cy), 3f)
        }
        drawCircle(levelColor, radius = 4f, center = Offset(cx, cy), style = Stroke(2f))
    }
}

@Composable
private fun LiveHistogramOverlay(histogramFlow: StateFlow<IntArray>) {
    val bins by histogramFlow.collectAsStateWithLifecycle()
    LiveHistogramCard(bins = bins)
}

@Composable
private fun LiveHistogramCard(bins: IntArray, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .width(128.dp)
            .height(54.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color.Black.copy(alpha = 0.65f))
            .border(1.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(8.dp))
            .padding(4.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val maxVal = bins.maxOrNull()?.coerceAtLeast(1) ?: 1
            val path = Path()
            path.moveTo(0f, size.height)
            val stepX = size.width / 255f
            for (i in 0 until 256 step 2) {
                val h = (bins[i].toFloat() / maxVal) * size.height
                path.lineTo(i * stepX, size.height - h)
            }
            path.lineTo(size.width, size.height)
            path.close()
            drawPath(path, color = Color.White.copy(alpha = 0.75f))
        }
    }
}

@Composable
private fun TelescopeZoomMap(zoomRatio: Float, modifier: Modifier = Modifier) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(72.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color.Black.copy(alpha = 0.6f))
            .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
    ) {
        val boxFraction = (1f / zoomRatio).coerceIn(0.15f, 0.9f)
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width * boxFraction
            val h = size.height * boxFraction
            drawRect(
                color = Color(0xFFFFC107),
                topLeft = Offset((size.width - w) / 2f, (size.height - h) / 2f),
                size = Size(w, h),
                style = Stroke(2f)
            )
        }
        Text(
            text = "${"%.1f".format(zoomRatio)}x",
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 2.dp)
        )
    }
}
