package com.example.rustcam.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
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
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
        containerColor = Color.Black,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Black,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White
                ),
                title = {
                    Text(
                        text = if (showCameraInfo) "Camera Info" else "Settings",
                        fontWeight = FontWeight.SemiBold
                    )
                },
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
                    Text(line, fontSize = 13.sp, color = Color.White)
                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                }
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp)
        ) {
            SectionHeader("General")

            SettingsGroupCard {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Text("Watermark", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        WatermarkMode.entries.forEach { wm ->
                            FilterChip(
                                selected = settings.watermarkMode == wm,
                                onClick = { onUpdateSettings { it.copy(watermarkMode = wm) } },
                                label = { Text(wm.label, fontSize = 12.sp) }
                            )
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    Text("Grid & guides", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        GridType.entries.forEach { g ->
                            FilterChip(
                                selected = settings.gridType == g,
                                onClick = { onUpdateSettings { it.copy(gridType = g) } },
                                label = { Text(g.label, fontSize = 11.sp) }
                            )
                        }
                    }
                }
                SettingsDivider()
                ToggleRow("Level", null, settings.showLevel) { v ->
                    onUpdateSettings { it.copy(showLevel = v) }
                }
                SettingsDivider()
                ToggleRow("Shutter sound", null, settings.shutterSound) { v ->
                    onUpdateSettings { it.copy(shutterSound = v) }
                }
                SettingsDivider()
                ToggleRow("Mirror selfie", null, settings.mirrorSelfie) { v ->
                    onUpdateSettings { it.copy(mirrorSelfie = v) }
                }
                SettingsDivider()
                ToggleRow("Location tags", null, settings.geotagEnabled) { v ->
                    onUpdateSettings { it.copy(geotagEnabled = v) }
                }
            }

            SectionHeader("Formats")

            val hlgSupported = capabilities?.hasAnyHlg10 == true
            SettingsGroupCard {
                ToggleRow(
                    title = "10-bit colour",
                    subtitle = if (hlgSupported) "HDR10 / HLG video" else "Unsupported on this lens",
                    checked = settings.tenBitHlg && hlgSupported,
                    enabled = hlgSupported
                ) { v -> onUpdateSettings { it.copy(tenBitHlg = v) } }
                SettingsDivider()
                ToggleRow("High-efficiency image", "HEIF format", settings.heifEnabled) { v ->
                    onUpdateSettings { it.copy(heifEnabled = v) }
                }
                SettingsDivider()
                ToggleRow("High-efficiency video", "HEVC (H.265)", settings.hevcEnabled) { v ->
                    onUpdateSettings { it.copy(hevcEnabled = v) }
                }
                SettingsDivider()
                ToggleRow("Hi-res photo", "Full sensor resolution", settings.highResPhoto) { v ->
                    onUpdateSettings { it.copy(highResPhoto = v) }
                }
            }

            SectionHeader("Preserve settings")

            SettingsGroupCard {
                ToggleRow("Shooting mode", "Keep last mode & ratio", settings.preserveMode) { v ->
                    onUpdateSettings { it.copy(preserveMode = v) }
                }
                SettingsDivider()
                ToggleRow("Filters", null, settings.preserveFilters) { v ->
                    onUpdateSettings { it.copy(preserveFilters = v) }
                }
                SettingsDivider()
                ToggleRow("Creative effects", "Keep portrait blur", settings.preserveCreativeEffects) { v ->
                    onUpdateSettings { it.copy(preserveCreativeEffects = v) }
                }
            }

            SectionHeader("Photo & Video")

            SettingsGroupCard {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Text("Touch & hold shutter", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ShutterHoldAction.entries.forEach { act ->
                            FilterChip(
                                selected = settings.shutterHoldAction == act,
                                onClick = { onUpdateSettings { it.copy(shutterHoldAction = act) } },
                                label = { Text(act.label, fontSize = 12.sp) }
                            )
                        }
                    }
                }
                SettingsDivider()
                ToggleRow("Tap to capture", null, settings.tapToCapture) { v ->
                    onUpdateSettings { it.copy(tapToCapture = v) }
                }
                SettingsDivider()
                ToggleRow("QR code scanning", null, settings.qrScanningEnabled) { v ->
                    onUpdateSettings { it.copy(qrScanningEnabled = v) }
                }
                SettingsDivider()
                ToggleRow("Portrait distortion correction", null, settings.portraitDistortionCorrection) { v ->
                    onUpdateSettings { it.copy(portraitDistortionCorrection = v) }
                }
                SettingsDivider()
                ToggleRow("Focus lock tracking", null, settings.focusLockEnabled) { v ->
                    onUpdateSettings { it.copy(focusLockEnabled = v) }
                }
                SettingsDivider()
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Text("Audio recording", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Text("Keeps background music playing", color = Color.White.copy(alpha = 0.55f), fontSize = 11.sp)
                    Spacer(Modifier.height(4.dp))
                    AudioMode.entries.forEach { am ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onUpdateSettings { it.copy(audioMode = am) } }
                                .padding(vertical = 2.dp)
                        ) {
                            RadioButton(
                                selected = settings.audioMode == am,
                                onClick = { onUpdateSettings { it.copy(audioMode = am) } }
                            )
                            Text(am.label, color = Color.White, fontSize = 13.sp)
                        }
                    }
                }
            }

            SectionHeader("Handy features")

            SettingsGroupCard {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Text("Volume button action", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        VolumeButtonAction.entries.forEach { vb ->
                            FilterChip(
                                selected = settings.volumeButtonAction == vb,
                                onClick = { onUpdateSettings { it.copy(volumeButtonAction = vb) } },
                                label = { Text(vb.label, fontSize = 12.sp) }
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Photo orientation", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PhotoOrientationMode.entries.forEach { po ->
                            FilterChip(
                                selected = settings.photoOrientation == po,
                                onClick = { onUpdateSettings { it.copy(photoOrientation = po) } },
                                label = { Text(po.label, fontSize = 12.sp) }
                            )
                        }
                    }
                }
                SettingsDivider()
                ToggleRow("Quick share & edit", null, settings.quickShareAndEdit) { v ->
                    onUpdateSettings { it.copy(quickShareAndEdit = v) }
                }
                SettingsDivider()
                ToggleRow("Dirty lens warning", null, settings.dirtyLensWarningEnabled) { v ->
                    onUpdateSettings { it.copy(dirtyLensWarningEnabled = v) }
                }
                SettingsDivider()
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showCameraInfo = true }
                        .padding(horizontal = 14.dp, vertical = 14.dp)
                ) {
                    Text("About camera", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.6f)
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            TextButton(
                onClick = onResetDefaults,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) {
                Text("Restore defaults", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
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
        modifier = Modifier.padding(top = 16.dp, bottom = 8.dp, start = 4.dp)
    )
}

@Composable
private fun SettingsGroupCard(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF141417))
    ) {
        content()
    }
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(
        color = Color.White.copy(alpha = 0.06f),
        modifier = Modifier.padding(horizontal = 14.dp)
    )
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String?,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = if (enabled) Color.White else Color.White.copy(alpha = 0.4f)
            )
            if (!subtitle.isNullOrEmpty()) {
                Text(
                    text = subtitle,
                    fontSize = 11.sp,
                    color = Color.White.copy(alpha = 0.55f)
                )
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}
