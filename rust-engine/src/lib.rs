mod analysis;
mod bokeh;
mod hdr;
mod night;
mod qr;
mod timelapse;
mod tracker;

use std::sync::{Mutex, OnceLock};
use jni::JNIEnv;
use jni::objects::{JByteBuffer, JClass, JFloatArray, JIntArray, JObjectArray, JString};
use jni::sys::{jboolean, jfloat, jint, JNI_FALSE, JNI_TRUE};
use rayon::ThreadPool;
use tracker::SubjectTracker;

static THREAD_POOL: OnceLock<ThreadPool> = OnceLock::new();
static TRACKER: OnceLock<Mutex<SubjectTracker>> = OnceLock::new();

fn pool() -> &'static ThreadPool {
    THREAD_POOL.get_or_init(|| {
        // Bound worker threads to 4 so we use performance cores without thermal thrashing
        rayon::ThreadPoolBuilder::new()
            .num_threads(4)
            .build()
            .expect("failed to build rayon thread pool")
    })
}

fn tracker() -> &'static Mutex<SubjectTracker> {
    TRACKER.get_or_init(|| Mutex::new(SubjectTracker::new()))
}

unsafe fn buffer_slice<'a>(env: &JNIEnv<'a>, buf: &JByteBuffer<'a>) -> Option<&'a [u8]> {
    let ptr = env.get_direct_buffer_address(buf).ok()?;
    let cap = env.get_direct_buffer_capacity(buf).ok()?;
    if ptr.is_null() || cap == 0 {
        return None;
    }
    Some(std::slice::from_raw_parts(ptr, cap))
}

unsafe fn buffer_slice_mut<'a>(env: &JNIEnv<'a>, buf: &JByteBuffer<'a>) -> Option<&'a mut [u8]> {
    let ptr = env.get_direct_buffer_address(buf).ok()?;
    let cap = env.get_direct_buffer_capacity(buf).ok()?;
    if ptr.is_null() || cap == 0 {
        return None;
    }
    Some(std::slice::from_raw_parts_mut(ptr, cap))
}

#[no_mangle]
pub extern "system" fn Java_com_example_rustcam_engine_NativeEngine_nativeInit<'local>(
    _env: JNIEnv<'local>,
    _class: JClass<'local>,
) {
    let _ = pool();
    let _ = tracker();
}

#[no_mangle]
pub extern "system" fn Java_com_example_rustcam_engine_NativeEngine_nativeComputeHistogram<'local>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
    luma_buf: JByteBuffer<'local>,
    length: jint,
    out_hist: JIntArray<'local>,
) {
    let Some(luma) = (unsafe { buffer_slice(&env, &luma_buf) }) else {
        return;
    };
    let len = (length as usize).min(luma.len());
    let mut bins = [0i32; 256];
    analysis::compute_histogram(&luma[..len], &mut bins);
    let _ = env.set_int_array_region(&out_hist, 0, &bins);
}

#[no_mangle]
pub extern "system" fn Java_com_example_rustcam_engine_NativeEngine_nativeComputeOverlays<'local>(
    env: JNIEnv<'local>,
    _class: JClass<'local>,
    luma_buf: JByteBuffer<'local>,
    width: jint,
    height: jint,
    enable_peaking: jboolean,
    peaking_threshold: jint,
    enable_zebra: jboolean,
    zebra_threshold: jint,
    out_rgba_buf: JByteBuffer<'local>,
) {
    let Some(luma) = (unsafe { buffer_slice(&env, &luma_buf) }) else {
        return;
    };
    let Some(out_rgba) = (unsafe { buffer_slice_mut(&env, &out_rgba_buf) }) else {
        return;
    };
    analysis::compute_peaking_and_zebra(
        luma,
        width.max(0) as usize,
        height.max(0) as usize,
        enable_peaking == JNI_TRUE,
        peaking_threshold,
        enable_zebra == JNI_TRUE,
        zebra_threshold.clamp(0, 255) as u8,
        out_rgba,
    );
}

#[no_mangle]
pub extern "system" fn Java_com_example_rustcam_engine_NativeEngine_nativeCheckDirtyLens<'local>(
    env: JNIEnv<'local>,
    _class: JClass<'local>,
    luma_buf: JByteBuffer<'local>,
    width: jint,
    height: jint,
) -> jfloat {
    let Some(luma) = (unsafe { buffer_slice(&env, &luma_buf) }) else {
        return 0.0;
    };
    analysis::check_dirty_lens(luma, width.max(0) as usize, height.max(0) as usize)
}

#[no_mangle]
pub extern "system" fn Java_com_example_rustcam_engine_NativeEngine_nativeDecodeQr<'local>(
    env: JNIEnv<'local>,
    _class: JClass<'local>,
    luma_buf: JByteBuffer<'local>,
    width: jint,
    height: jint,
) -> JString<'local> {
    let Some(luma) = (unsafe { buffer_slice(&env, &luma_buf) }) else {
        return JString::default();
    };
    match qr::decode_qr_from_luma(luma, width.max(0) as usize, height.max(0) as usize) {
        Some(text) => env.new_string(text).unwrap_or_default(),
        None => JString::default(),
    }
}

#[no_mangle]
pub extern "system" fn Java_com_example_rustcam_engine_NativeEngine_nativeLockSubject<'local>(
    env: JNIEnv<'local>,
    _class: JClass<'local>,
    luma_buf: JByteBuffer<'local>,
    width: jint,
    height: jint,
    norm_cx: jfloat,
    norm_cy: jfloat,
) {
    let Some(luma) = (unsafe { buffer_slice(&env, &luma_buf) }) else {
        return;
    };
    if let Ok(mut guard) = tracker().lock() {
        guard.lock(
            luma,
            width.max(0) as usize,
            height.max(0) as usize,
            norm_cx,
            norm_cy,
        );
    }
}

#[no_mangle]
pub extern "system" fn Java_com_example_rustcam_engine_NativeEngine_nativeClearSubject<'local>(
    _env: JNIEnv<'local>,
    _class: JClass<'local>,
) {
    if let Ok(mut guard) = tracker().lock() {
        guard.clear();
    }
}

#[no_mangle]
pub extern "system" fn Java_com_example_rustcam_engine_NativeEngine_nativeTrackSubject<'local>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
    luma_buf: JByteBuffer<'local>,
    width: jint,
    height: jint,
    out_region: JFloatArray<'local>,
) -> jboolean {
    let Some(luma) = (unsafe { buffer_slice(&env, &luma_buf) }) else {
        return JNI_FALSE;
    };
    let mut region = [0.0f32; 5];
    let ok = if let Ok(mut guard) = tracker().lock() {
        guard.update(luma, width.max(0) as usize, height.max(0) as usize, &mut region)
    } else {
        false
    };
    let _ = env.set_float_array_region(&out_region, 0, &region);
    if ok { JNI_TRUE } else { JNI_FALSE }
}

#[no_mangle]
pub extern "system" fn Java_com_example_rustcam_engine_NativeEngine_nativeApplyPortraitBokeh<'local>(
    env: JNIEnv<'local>,
    _class: JClass<'local>,
    rgba_buf: JByteBuffer<'local>,
    width: jint,
    height: jint,
    mask_buf: JByteBuffer<'local>,
    mask_w: jint,
    mask_h: jint,
    blur_strength: jfloat,
) {
    let Some(rgba) = (unsafe { buffer_slice_mut(&env, &rgba_buf) }) else {
        return;
    };
    let Some(mask) = (unsafe { buffer_slice(&env, &mask_buf) }) else {
        return;
    };
    bokeh::apply_portrait_bokeh(
        pool(),
        rgba,
        width.max(0) as usize,
        height.max(0) as usize,
        mask,
        mask_w.max(0) as usize,
        mask_h.max(0) as usize,
        blur_strength,
    );
}

#[no_mangle]
pub extern "system" fn Java_com_example_rustcam_engine_NativeEngine_nativeMergeNightFrames<'local>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
    frame_bufs: JObjectArray<'local>,
    width: jint,
    height: jint,
    out_rgba_buf: JByteBuffer<'local>,
) {
    let Ok(len) = env.get_array_length(&frame_bufs) else {
        return;
    };
    let Some(out_rgba) = (unsafe { buffer_slice_mut(&env, &out_rgba_buf) }) else {
        return;
    };

    let mut slices: Vec<&[u8]> = Vec::with_capacity(len as usize);
    for i in 0..len {
        if let Ok(obj) = env.get_object_array_element(&frame_bufs, i) {
            let buf = JByteBuffer::from(obj);
            if let Some(s) = unsafe { buffer_slice(&env, &buf) } {
                slices.push(s);
            }
        }
    }

    night::merge_night_frames(
        pool(),
        &slices,
        width.max(0) as usize,
        height.max(0) as usize,
        out_rgba,
    );
}

#[no_mangle]
pub extern "system" fn Java_com_example_rustcam_engine_NativeEngine_nativeFuseHdrFrames<'local>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
    frame_bufs: JObjectArray<'local>,
    width: jint,
    height: jint,
    out_rgba_buf: JByteBuffer<'local>,
) {
    let Ok(len) = env.get_array_length(&frame_bufs) else {
        return;
    };
    let Some(out_rgba) = (unsafe { buffer_slice_mut(&env, &out_rgba_buf) }) else {
        return;
    };

    let mut slices: Vec<&[u8]> = Vec::with_capacity(len as usize);
    for i in 0..len {
        if let Ok(obj) = env.get_object_array_element(&frame_bufs, i) {
            let buf = JByteBuffer::from(obj);
            if let Some(s) = unsafe { buffer_slice(&env, &buf) } {
                slices.push(s);
            }
        }
    }

    hdr::fuse_hdr_frames(
        pool(),
        &slices,
        width.max(0) as usize,
        height.max(0) as usize,
        out_rgba,
    );
}

#[no_mangle]
pub extern "system" fn Java_com_example_rustcam_engine_NativeEngine_nativeScoreTimelapseFrame<'local>(
    env: JNIEnv<'local>,
    _class: JClass<'local>,
    curr_luma_buf: JByteBuffer<'local>,
    prev_luma_buf: JByteBuffer<'local>,
    width: jint,
    height: jint,
) -> jfloat {
    let Some(curr) = (unsafe { buffer_slice(&env, &curr_luma_buf) }) else {
        return 0.0;
    };
    let prev = unsafe { buffer_slice(&env, &prev_luma_buf) }.unwrap_or(&[]);
    timelapse::score_timelapse_frame(
        curr,
        prev,
        width.max(0) as usize,
        height.max(0) as usize,
    )
}
