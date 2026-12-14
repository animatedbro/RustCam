package com.example.rustcam.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.rustcam.model.FocusReticleState
import com.example.rustcam.model.QrKind
import com.example.rustcam.model.QrScanResult
import com.example.rustcam.model.ThermalPolicy
import com.example.rustcam.sensors.MotionState
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun ViewfinderOverlays(
    showGrid: Boolean,
    showLevel: Boolean,
    motionState: MotionState,
    focusReticle: FocusReticleState,
    evSteps: Int,
    onEvDelta: (Int) -> Unit,
    overlayBitmap: Bitmap?,
    showHistogram: Boolean,
    histogram: IntArray,
    showTelescopeMap: Boolean,
    zoomRatio: Float,
    nightProgress: Pair<Int, Int>?,
    timerRemainingSec: Int,
    qrResult: QrScanResult?,
    onDismissQr: () -> Unit,
    showDirtyLensBanner: Boolean,
    onDismissDirtyLens: () -> Unit,
    thermalPolicy: ThermalPolicy,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val widthPx = constraints.maxWidth.toFloat()
        val heightPx = constraints.maxHeight.toFloat()

        // 1. Rust Focus Peaking / Zebra RGBA overlay
        if (overlayBitmap != null) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawImage(
                    image = overlayBitmap.asImageBitmap(),
                    dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt())
                )
            }
        }

        // 2. Rule-of-thirds grid + Gyro Horizon Level
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (showGrid) {
                val thirdW = size.width / 3f
                val thirdH = size.height / 3f
                val gridColor = Color.White.copy(alpha = 0.25f)
                drawLine(gridColor, Offset(thirdW, 0f), Offset(thirdW, size.height), 1.5f)
                drawLine(gridColor, Offset(thirdW * 2f, 0f), Offset(thirdW * 2f, size.height), 1.5f)
                drawLine(gridColor, Offset(0f, thirdH), Offset(size.width, thirdH), 1.5f)
                drawLine(gridColor, Offset(0f, thirdH * 2f), Offset(size.width, thirdH * 2f), 1.5f)
            }

            if (showLevel) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val isFlat = abs(motionState.rollDegrees) < 1.5f
                val levelColor = if (isFlat) Color(0xFF30D158) else Color.White.copy(alpha = 0.7f)
                rotate(degrees = -motionState.rollDegrees, pivot = Offset(cx, cy)) {
                    drawLine(levelColor, Offset(cx - 80f, cy), Offset(cx - 24f, cy), 3f)
                    drawLine(levelColor, Offset(cx + 24f, cy), Offset(cx + 80f, cy), 3f)
                }
                drawCircle(levelColor, radius = 4f, center = Offset(cx, cy), style = Stroke(2f))
            }
        }

        // 3. Tap-to-focus / Focus Lock reticle + Sun EV vertical drag
        AnimatedVisibility(
            visible = focusReticle.visible,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            val rx = (focusReticle.normX * widthPx).roundToInt()
            val ry = (focusReticle.normY * heightPx).roundToInt()
            val boxSizePx = with(LocalDensity.current) { 72.dp.roundToPx() }
            val ringColor = when {
                focusReticle.trackingActive -> Color(0xFF00E5FF)
                focusReticle.locked -> Color(0xFFFFC107)
                else -> Color.White
            }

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
                        .border(2.dp, ringColor, RoundedCornerShape(8.dp))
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
                Spacer(Modifier.width(8.dp))
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 4.dp, vertical = 6.dp)
                        .pointerInput(evSteps) {
                            var accum = 0f
                            detectVerticalDragGestures { _, dragAmount ->
                                accum -= dragAmount
                                if (abs(accum) > 22f) {
                                    val stepDelta = if (accum > 0) 1 else -1
                                    accum = 0f
                                    onEvDelta(stepDelta)
                                }
                            }
                        }
                ) {
                    Icon(
                        imageVector = Icons.Default.WbSunny,
                        contentDescription = "Exposure",
                        tint = Color(0xFFFFC107),
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (evSteps >= 0) "+$evSteps" else "$evSteps",
                        color = Color.White,
                        fontSize = 10.sp
                    )
                }
            }
        }

        // 4. Live Histogram (Pro mode)
        if (showHistogram) {
            LiveHistogramCard(
                bins = histogram,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 72.dp, end = 12.dp)
            )
        }

        // 5. Telescope PiP Zoom Map
        if (showTelescopeMap && zoomRatio > 1.5f) {
            TelescopeZoomMap(
                zoomRatio = zoomRatio,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 72.dp, end = 12.dp)
            )
        }

        // 6. Night Mode Countdown Ring
        if (nightProgress != null) {
            val (cur, total) = nightProgress
            Surface(
                color = Color.Black.copy(alpha = 0.7f),
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.align(Alignment.Center)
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

        // 7. Shutter Countdown Timer
        if (timerRemainingSec > 0) {
            Text(
                text = "$timerRemainingSec",
                color = Color.White,
                fontSize = 72.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        // 8. Top Banners: Thermal warning, Dirty lens, QR chip
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 64.dp, start = 16.dp, end = 16.dp)
        ) {
            thermalPolicy.warningMessage?.let { msg ->
                Surface(
                    color = Color(0xCCFF453A),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(msg, color = Color.White, fontSize = 12.sp)
                    }
                }
            }

            if (showDirtyLensBanner) {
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

            if (qrResult != null) {
                Surface(
                    color = Color(0xE6141418),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.clickable {
                        if (qrResult.kind == QrKind.URL) {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(qrResult.rawText)))
                            }
                        } else {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("QR", qrResult.rawText))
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
                            text = qrResult.rawText,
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
