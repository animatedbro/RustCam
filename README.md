# RustCam

Flagship-grade Android Camera2 + Jetpack Compose + Rust JNI camera app tailored for **OnePlus 11R (Android 16 / API 36)** and modern `arm64-v8a` Android devices.

## Repository Layout
```
RustCam/
├── .github/workflows/build.yml   # GitHub Actions CI (Rust + Gradle)
├── rust-toolchain.toml           # Pinned stable Rust + aarch64-linux-android
├── build.gradle.kts              # AGP 8.13.2 + Kotlin 2.2.10
├── settings.gradle.kts
├── PERFORMANCE.md
├── rust-engine/                  # Rust cdylib (librustcam_engine.so)
│   ├── Cargo.toml
│   └── src/
│       ├── lib.rs                # JNI entry points + bounded Rayon pool
│       ├── analysis.rs           # Histogram, peaking, zebra, dirty-lens check
│       ├── qr.rs                 # rqrr QR code decoder
│       ├── tracker.rs            # Focus Lock template tracker
│       ├── bokeh.rs              # Portrait disc-kernel bokeh
│       ├── night.rs              # Multi-frame tile alignment & merge
│       ├── hdr.rs                # Multi-exposure HDR fusion
│       └── timelapse.rs          # Frame sharpness & stability scoring
└── app/                          # Kotlin + Jetpack Compose frontend
    ├── build.gradle.kts
    ├── proguard-rules.pro
    └── src/main/
        ├── AndroidManifest.xml
        └── java/com/example/rustcam/
            ├── MainActivity.kt
            ├── engine/NativeEngine.kt
            ├── model/CameraModels.kt
            ├── data/SettingsRepository.kt
            ├── sensors/SensorMonitor.kt
            ├── camera/
            │   ├── CameraCapabilityDiscovery.kt
            │   ├── Camera2Controller.kt
            │   ├── AudioController.kt
            │   ├── ThermalMonitor.kt
            │   └── MediaSaver.kt
            └── ui/
                ├── CameraViewModel.kt
                ├── theme/Theme.kt
                ├── components/
                │   ├── ViewfinderOverlays.kt
                │   └── ModeControls.kt
                └── screens/
                    ├── CameraScreen.kt
                    └── SettingsScreen.kt
```

## How to Build on GitHub (No Android Studio Needed)
1. Create a new GitHub repository and push the contents of `RustCam/` to `main`.
2. Open the **Actions** tab in your GitHub repository.
3. The **Build RustCam APK** workflow runs automatically on push (or click **Run workflow**).
4. Once finished, download the **`camera-app-debug-apk`** artifact from the workflow run summary.
5. Unzip it on your OnePlus 11R, tap `app-debug.apk`, and allow installation from your browser/file manager.

## Known Device & OEM Limitations
- **Concurrent Dual Camera**: Hidden automatically if the device HAL does not expose concurrent camera IDs.
- **4K120 / High-Speed**: Only unlocked if the device's `StreamConfigurationMap.highSpeedVideoSizes` exposes 120fps at that resolution.
- **10-bit HLG10**: Enabled only when both `DynamicRangeProfiles.HLG10` and an HEVC Main10 encoder are reported.
- **Background Music**: RustCam never requests `AudioFocus`; however, on some OxygenOS builds, selecting **Voice Focus** (`AudioSource.MIC` + top mic) may still trigger system audio ducking depending on OEM audio policy. **Standard** and **Stereo** (`CAMCORDER`) preserve playback.
