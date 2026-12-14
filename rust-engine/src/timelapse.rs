//! Time-lapse frame selection & slo-mo motion-stability helpers.

/// Computes a frame quality & stability score in `[0.0, 1.0]` comparing `curr_luma` to `prev_luma`.
/// Higher score = sharper frame with minimal sudden motion blur/shake.
pub fn score_timelapse_frame(
    curr_luma: &[u8],
    prev_luma: &[u8],
    width: usize,
    height: usize,
) -> f32 {
    let n = width * height;
    if curr_luma.len() < n || width < 8 || height < 8 {
        return 0.0;
    }

    // Edge sharpness via horizontal gradient
    let mut grad_sum: u64 = 0;
    let mut count: u64 = 0;
    for y in (1..(height - 1)).step_by(2) {
        let row = y * width;
        for x in (1..(width - 1)).step_by(2) {
            let gx = (curr_luma[row + x + 1] as i32 - curr_luma[row + x - 1] as i32).abs();
            grad_sum += gx as u64;
            count += 1;
        }
    }
    let sharpness = ((grad_sum as f32 / count.max(1) as f32) / 24.0).clamp(0.0, 1.0);

    // Motion stability vs previous frame (if provided)
    let stability = if prev_luma.len() >= n {
        let mut sad: u64 = 0;
        let mut scount: u64 = 0;
        for i in (0..n).step_by(8) {
            sad += (curr_luma[i] as i32 - prev_luma[i] as i32).abs() as u64;
            scount += 1;
        }
        let mean_diff = sad as f32 / scount.max(1) as f32;
        (1.0 - (mean_diff / 40.0)).clamp(0.0, 1.0)
    } else {
        1.0
    };

    (sharpness * 0.65 + stability * 0.35).clamp(0.0, 1.0)
}
