# RustCam Performance Architecture

## Division of Responsibilities

### Kotlin / Android Layer
- **Camera2 Hardware Pipeline**: Runs on dedicated `RustCam-Camera` and `RustCam-Analysis` `HandlerThread`s so neither the UI main thread nor camera callbacks ever block.
- **Direct Preview**: `SurfaceView` receives frames directly from the camera HAL (`OutputConfiguration(surface)`), avoiding extra GPU/CPU texture copies.
- **Warm Session Switching**: Switching between Photo, Portrait, Night, and Pro on the same physical sensor reconfigures the capture session without closing and reopening `CameraDevice`.
- **Zero-Allocation Frame Path**: `FrameBufferPool` preallocates direct `ByteBuffer`s (`lumaBuffer`, `overlayRgbaBuffer`) and `IntArray`/`FloatArray` outputs once at startup.

### Rust Native Layer (`librustcam_engine.so`)
- **Zero-Copy JNI**: Direct `ByteBuffer` pointers (`get_direct_buffer_address`) let Rust read Y-planes and write RGBA overlays in place with zero heap allocation per frame.
- **Bounded Thread Pool**: A global `OnceLock<rayon::ThreadPool>` capped at 4 threads parallelizes Night merging, HDR fusion, and Portrait bokeh across big cores without starving the camera HAL or causing thermal spikes.
- **Release Optimization**: Built with `opt-level = 3`, `lto = "fat"`, `codegen-units = 1`, `panic = "abort"`, and `strip = true`.
- **Throttled Analysis Cadence**:
  - Histogram: up to 20 fps (Pro mode only)
  - Focus Peaking & Zebra: up to 15 fps (Pro/Macro only)
  - Focus Lock Tracker: up to 20 fps (only when locked)
  - QR Decoder (`rqrr`): up to 8 fps (0 CPU when toggled off)
  - Dirty Lens Check: once every 3.5 seconds

## Thermal Management Ladder
`ThermalMonitor` listens to `PowerManager.OnThermalStatusChangedListener` and polls `getThermalHeadroom(10)`:
1. **NOMINAL / LIGHT**: Full analysis cadence.
2. **MODERATE**: Pauses focus peaking, zebra stripes, and dirty-lens checks; reduces histogram/QR rates.
3. **SEVERE / CRITICAL**: Caps analysis further and surfaces a banner recommending stepping down from 4K60/120 to 1080p.
4. **Background Pause**: `onPause()` immediately stops sensors, thermal polling, and closes the camera session.
