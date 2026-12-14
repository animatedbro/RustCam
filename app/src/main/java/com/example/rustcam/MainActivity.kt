package com.example.rustcam

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.rustcam.ui.CameraViewModel
import com.example.rustcam.ui.screens.CameraScreen
import com.example.rustcam.ui.screens.SettingsScreen
import com.example.rustcam.ui.theme.MotionTokens
import com.example.rustcam.ui.theme.RustCamTheme
import com.example.rustcam.ui.theme.rememberReducedMotion

class MainActivity : ComponentActivity() {

    private val viewModel: CameraViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        hideSystemBars()

        setContent {
            RustCamTheme {
                val state by viewModel.uiState.collectAsStateWithLifecycle()
                var showSettings by remember { mutableStateOf(false) }

                val requiredPermissions = remember {
                    buildList {
                        add(Manifest.permission.CAMERA)
                        add(Manifest.permission.RECORD_AUDIO)
                        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.Q) {
                            add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                        }
                    }.toTypedArray()
                }

                var hasCameraPerm by remember {
                    mutableStateOf(
                        ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
                            PackageManager.PERMISSION_GRANTED
                    )
                }

                val permLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestMultiplePermissions()
                ) { results ->
                    hasCameraPerm = results[Manifest.permission.CAMERA] == true
                    if (hasCameraPerm) viewModel.onResume()
                }

                LaunchedEffect(Unit) {
                    if (!hasCameraPerm) {
                        permLauncher.launch(requiredPermissions)
                    }
                }

                if (!hasCameraPerm) {
                    PermissionGate(
                        onRequest = { permLauncher.launch(requiredPermissions) },
                        onOpenAppSettings = {
                            startActivity(
                                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                    data = Uri.fromParts("package", packageName, null)
                                }
                            )
                        }
                    )
                } else {
                    val reducedMotion = rememberReducedMotion()
                    BackHandler(enabled = showSettings) { showSettings = false }
                    AnimatedContent(
                        targetState = showSettings,
                        transitionSpec = {
                            if (reducedMotion) {
                                fadeIn(tween(MotionTokens.InstantMs)) togetherWith fadeOut(tween(MotionTokens.InstantMs))
                            } else if (targetState) {
                                (slideInHorizontally(tween(MotionTokens.StandardMs, easing = MotionTokens.FastOutSlowIn)) { it / 3 } +
                                    fadeIn(tween(MotionTokens.FastMs))) togetherWith
                                    (slideOutHorizontally(tween(MotionTokens.StandardMs, easing = MotionTokens.CrispExit)) { -it / 5 } +
                                        fadeOut(tween(MotionTokens.FastMs)))
                            } else {
                                (slideInHorizontally(tween(MotionTokens.StandardMs, easing = MotionTokens.FastOutSlowIn)) { -it / 5 } +
                                    fadeIn(tween(MotionTokens.FastMs))) togetherWith
                                    (slideOutHorizontally(tween(MotionTokens.StandardMs, easing = MotionTokens.CrispExit)) { it / 3 } +
                                        fadeOut(tween(MotionTokens.FastMs)))
                            }
                        },
                        label = "screenTransition"
                    ) { inSettings ->
                        if (inSettings) {
                            SettingsScreen(
                                settings = state.settings,
                                capabilities = state.capabilities,
                                onUpdateSettings = viewModel::updateSettings,
                                onResetDefaults = viewModel::resetSettingsToDefaults,
                                onBack = { showSettings = false }
                            )
                        } else {
                            CameraScreen(
                                state = state,
                                viewModel = viewModel,
                                onOpenSettings = { showSettings = true }
                            )
                        }
                    }
                }
            }
        }
    }

    private fun hideSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.statusBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    override fun onResume() {
        super.onResume()
        hideSystemBars()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        viewModel.onResume()
    }

    override fun onPause() {
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        viewModel.onPause()
        super.onPause()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            if (viewModel.handleVolumeKey(isUp = keyCode == KeyEvent.KEYCODE_VOLUME_UP)) {
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }
}

@Composable
private fun PermissionGate(
    onRequest: () -> Unit,
    onOpenAppSettings: () -> Unit
) {
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp)
        ) {
            Text(
                text = "Camera & Microphone Access Needed",
                style = MaterialTheme.typography.titleLarge
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "RustCam needs Camera permission to preview and capture, and Microphone permission for video audio.",
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(Modifier.height(16.dp))
            Button(onClick = onRequest) {
                Text("Grant Permissions")
            }
            Spacer(Modifier.height(8.dp))
            Button(onClick = onOpenAppSettings) {
                Text("Open App Settings")
            }
        }
    }
}
