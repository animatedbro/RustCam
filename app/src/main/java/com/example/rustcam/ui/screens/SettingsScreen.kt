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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: CameraSettings,
    capabilities: DeviceCameraCapabilities?,
    onUpdateSettings: ((CameraSettings) -> CameraSettings) -> Unit,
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
            SectionHeader("Capture & Sound")
            SettingSwitchRow(
                title = "Shutter sound",
                subtitle = "Play shutter click on capture",
                checked = settings.shutterSound,
                onCheckedChange = { v -> onUpdateSettings { it.copy(shutterSound = v) } }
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

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            SectionHeader("Rust Intelligence")
            SettingSwitchRow(
                title = "QR code scanning",
                subtitle = "Throttled Rust rqrr decoder (0 CPU when off)",
                checked = settings.qrScanningEnabled,
                onCheckedChange = { v -> onUpdateSettings { it.copy(qrScanningEnabled = v) } }
            )
            SettingSwitchRow(
                title = "Focus Lock (subject tracking)",
                subtitle = "Track tapped subject and update AF/AE regions",
                checked = settings.focusLockEnabled,
                onCheckedChange = { v -> onUpdateSettings { it.copy(focusLockEnabled = v) } }
            )
            SettingSwitchRow(
                title = "Dirty lens warning",
                subtitle = "Alert when lens haze or smudges are detected",
                checked = settings.dirtyLensWarningEnabled,
                onCheckedChange = { v -> onUpdateSettings { it.copy(dirtyLensWarningEnabled = v) } }
            )
            SettingSwitchRow(
                title = "Pro mode assistance",
                subtitle = "Show ISO/shutter hints and histogram explanations",
                checked = settings.proAssistanceEnabled,
                onCheckedChange = { v -> onUpdateSettings { it.copy(proAssistanceEnabled = v) } }
            )

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            SectionHeader("Audio Modes (Record without interrupting music)")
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

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            SectionHeader("Extras & Persistence")
            SettingSwitchRow(
                title = "Preserve settings",
                subtitle = "Remember mode, lens, flash, EV, grid & resolution",
                checked = settings.preserveSettings,
                onCheckedChange = { v -> onUpdateSettings { it.copy(preserveSettings = v) } }
            )
            SettingSwitchRow(
                title = "Rule-of-thirds grid",
                subtitle = "Show composition grid lines",
                checked = settings.showGrid,
                onCheckedChange = { v -> onUpdateSettings { it.copy(showGrid = v) } }
            )
            SettingSwitchRow(
                title = "Horizon level",
                subtitle = "Gyroscope roll indicator",
                checked = settings.showLevel,
                onCheckedChange = { v -> onUpdateSettings { it.copy(showLevel = v) } }
            )
            SettingSwitchRow(
                title = "Geotag photos",
                subtitle = "Embed GPS coordinates in EXIF",
                checked = settings.geotagEnabled,
                onCheckedChange = { v -> onUpdateSettings { it.copy(geotagEnabled = v) } }
            )
            SettingSwitchRow(
                title = "High-res photo output",
                subtitle = "Use full sensor resolution (50MP) instead of 12MP binned",
                checked = settings.highResPhoto,
                onCheckedChange = { v -> onUpdateSettings { it.copy(highResPhoto = v) } }
            )

            Text("Self-timer", fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0, 3, 5, 10).forEach { sec ->
                    FilterChip(
                        selected = settings.timerSeconds == sec,
                        onClick = { onUpdateSettings { it.copy(timerSeconds = sec) } },
                        label = { Text(if (sec == 0) "Off" else "${sec}s") }
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showCameraInfo = true }
                    .padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Camera info (hardware capabilities)", fontWeight = FontWeight.Medium)
                Text("Inspect >", color = MaterialTheme.colorScheme.primary)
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
