package com.example.rustcam.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.rustcam.model.AudioMode
import com.example.rustcam.model.CameraSettings
import com.example.rustcam.model.DeviceCameraCapabilities
import com.example.rustcam.model.GridType
import com.example.rustcam.model.PhotoOrientationMode
import com.example.rustcam.model.ShutterHoldAction
import com.example.rustcam.model.VolumeButtonAction
import com.example.rustcam.model.WatermarkMode

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: CameraSettings,
    capabilities: DeviceCameraCapabilities?,
    onUpdateSettings: ((CameraSettings) -> CameraSettings) -> Unit,
    onResetDefaults: () -> Unit,
    onBack: () -> Unit
) {
    var showCameraInfo by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (showCameraInfo) "Camera Hardware Info" else "Settings") },
                navigationIcon = {
                    IconButton(onClick = {
                        if (showCameraInfo) showCameraInfo = false else onBack()
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        if (showCameraInfo) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                capabilities?.hardwareSummaryLines.orEmpty().forEach { line ->
                    Text(line, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
                    HorizontalDivider()
                }
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            SectionHeader("General")

            Text("Watermark", fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WatermarkMode.entries.forEach { wm ->
                    FilterChip(
                        selected = settings.watermarkMode == wm,
                        onClick = { onUpdateSettings { it.copy(watermarkMode = wm) } },
                        label = { Text(wm.label) }
                    )
                }
            }

            Spacer(Modifier.height(6.dp))
            Text("Grid and guides", fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GridType.entries.forEach { g ->
                    FilterChip(
                        selected = settings.gridType == g,
                        onClick = { onUpdateSettings { it.copy(gridType = g) } },
                        label = { Text(g.label) }
                    )
                }
            }

            SettingSwitchRow(
                title = "Level",
                subtitle = "Gyroscope horizon alignment indicator",
                checked = settings.showLevel,
                onCheckedChange = { v -> onUpdateSettings { it.copy(showLevel = v) } }
            )
            SettingSwitchRow(
                title = "Shutter sound",
                subtitle = "Play shutter click on capture",
                checked = settings.shutterSound,
                onCheckedChange = { v -> onUpdateSettings { it.copy(shutterSound = v) } }
            )
            SettingSwitchRow(
                title = "Mirror selfie",
                subtitle = "Flip front-camera photos horizontally",
                checked = settings.mirrorSelfie,
                onCheckedChange = { v -> onUpdateSettings { it.copy(mirrorSelfie = v) } }
            )
            SettingSwitchRow(
                title = "Add location tags",
                subtitle = "Embed GPS coordinates in EXIF",
                checked = settings.geotagEnabled,
                onCheckedChange = { v -> onUpdateSettings { it.copy(geotagEnabled = v) } }
            )

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            SectionHeader("Formats")
            SettingSwitchRow(
                title = "10-bit colour (HLG10)",
                subtitle = if (capabilities?.hasAnyHlg10 == true) {
                    "HDR10/HLG10 video when supported"
                } else {
                    "Unavailable on this hardware/encoder"
                },
                checked = settings.tenBitHlg,
                enabled = capabilities?.hasAnyHlg10 == true,
                onCheckedChange = { v -> onUpdateSettings { it.copy(tenBitHlg = v) } }
            )
            SettingSwitchRow(
                title = "High-efficiency image (HEIF)",
                subtitle = "Save compact HEIC photos (JPEG fallback)",
                checked = settings.heifEnabled,
                onCheckedChange = { v -> onUpdateSettings { it.copy(heifEnabled = v) } }
            )
            SettingSwitchRow(
                title = "High-efficiency video (HEVC)",
                subtitle = "H.265 encoding (H.264 fallback)",
                checked = settings.hevcEnabled,
                enabled = capabilities?.supportsHevcEncoder != false,
                onCheckedChange = { v -> onUpdateSettings { it.copy(hevcEnabled = v) } }
            )
            SettingSwitchRow(
                title = "High-res photo output",
                subtitle = "Use full 50MP sensor instead of 12MP binned",
                checked = settings.highResPhoto,
                onCheckedChange = { v -> onUpdateSettings { it.copy(highResPhoto = v) } }
            )

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            SectionHeader("Preserve settings")
            SettingSwitchRow(
                title = "Shooting mode & settings",
                subtitle = "Remember mode, lens, flash, EV, grid & resolution",
                checked = settings.preserveSettings,
                onCheckedChange = { v -> onUpdateSettings { it.copy(preserveSettings = v) } }
            )
            SettingSwitchRow(
                title = "Filters & effects",
                subtitle = "Keep last used color filter",
                checked = settings.preserveFilters,
                onCheckedChange = { v -> onUpdateSettings { it.copy(preserveFilters = v) } }
            )
            SettingSwitchRow(
                title = "Creative effects",
                subtitle = "Keep Portrait aperture blur strength",
                checked = settings.preserveCreativeEffects,
                onCheckedChange = { v -> onUpdateSettings { it.copy(preserveCreativeEffects = v) } }
            )
            SettingSwitchRow(
                title = "Pro assistance",
                subtitle = "Show ISO/shutter hints and histogram explanations",
                checked = settings.proAssistanceEnabled,
                onCheckedChange = { v -> onUpdateSettings { it.copy(proAssistanceEnabled = v) } }
            )

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            SectionHeader("Photo")
            Text("Touch and hold shutter button", fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ShutterHoldAction.entries.forEach { act ->
                    FilterChip(
                        selected = settings.shutterHoldAction == act,
                        onClick = { onUpdateSettings { it.copy(shutterHoldAction = act) } },
                        label = { Text(act.label) }
                    )
                }
            }
            SettingSwitchRow(
                title = "Tap to capture",
                subtitle = "Tap anywhere in the viewfinder to take a photo",
                checked = settings.tapToCapture,
                onCheckedChange = { v -> onUpdateSettings { it.copy(tapToCapture = v) } }
            )
            SettingSwitchRow(
                title = "QR code scanning",
                subtitle = "Throttled Rust rqrr decoder (0 CPU when off)",
                checked = settings.qrScanningEnabled,
                onCheckedChange = { v -> onUpdateSettings { it.copy(qrScanningEnabled = v) } }
            )
            SettingSwitchRow(
                title = "Portrait distortion correction",
                subtitle = "Remove edge distortion when taking portraits",
                checked = settings.portraitDistortionCorrection,
                onCheckedChange = { v -> onUpdateSettings { it.copy(portraitDistortionCorrection = v) } }
            )

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            SectionHeader("Video & Audio (Record without interrupting music)")
            Text(
                text = "RustCam never requests AudioFocus or enters communication mode, so Spotify/YouTube Music keep playing while you record.",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.padding(bottom = 6.dp)
            )
            AudioMode.entries.forEach { mode ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onUpdateSettings { it.copy(audioMode = mode) } }
                        .padding(vertical = 4.dp)
                ) {
                    RadioButton(
                        selected = settings.audioMode == mode,
                        onClick = { onUpdateSettings { it.copy(audioMode = mode) } }
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(mode.label, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        Text(
                            text = mode.description,
                            fontSize = 11.sp,
                            color = if (mode.mayInterruptMusicOnSomeOems) Color(0xFFFFC107) else Color.Gray
                        )
                    }
                }
            }
            SettingSwitchRow(
                title = "Focus lock",
                subtitle = "Tap to lock focus on a subject and track as it moves",
                checked = settings.focusLockEnabled,
                onCheckedChange = { v -> onUpdateSettings { it.copy(focusLockEnabled = v) } }
            )

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            SectionHeader("Handy features")
            Text("Volume button action", fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                VolumeButtonAction.entries.forEach { act ->
                    FilterChip(
                        selected = settings.volumeButtonAction == act,
                        onClick = { onUpdateSettings { it.copy(volumeButtonAction = act) } },
                        label = { Text(act.label) }
                    )
                }
            }

            Spacer(Modifier.height(6.dp))
            Text("Photo orientation", fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PhotoOrientationMode.entries.forEach { ori ->
                    FilterChip(
                        selected = settings.photoOrientationMode == ori,
                        onClick = { onUpdateSettings { it.copy(photoOrientationMode = ori) } },
                        label = { Text(ori.label) }
                    )
                }
            }

            SettingSwitchRow(
                title = "Quick-share & edit",
                subtitle = "Swipe up on the thumbnail to share immediately",
                checked = settings.quickShareAndEdit,
                onCheckedChange = { v -> onUpdateSettings { it.copy(quickShareAndEdit = v) } }
            )
            SettingSwitchRow(
                title = "Show dirty lens warning",
                subtitle = "Alert when lens haze or smudges are detected",
                checked = settings.dirtyLensWarningEnabled,
                onCheckedChange = { v -> onUpdateSettings { it.copy(dirtyLensWarningEnabled = v) } }
            )

            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showCameraInfo = true }
                    .padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("About Camera / Hardware info", fontWeight = FontWeight.Medium)
                Text("Inspect >", color = MaterialTheme.colorScheme.primary)
            }

            TextButton(
                onClick = onResetDefaults,
                colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFFFF453A)),
                modifier = Modifier.padding(vertical = 8.dp)
            ) {
                Text("Restore defaults", fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        color = MaterialTheme.colorScheme.primary,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(vertical = 4.dp)
    )
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, fontSize = 11.sp, color = Color.Gray)
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange
        )
    }
}
