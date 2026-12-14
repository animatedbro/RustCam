//! Zero-copy per-frame analysis: histogram, focus peaking, zebra stripes, and dirty-lens detection.

/// Computes a 256-bin luma histogram from a downscaled Y plane.
/// Writes directly into `out_hist` (length 256) with zero heap allocations.
pub fn compute_histogram(luma: &[u8], out_hist: &mut [i32; 256]) {
    out_hist.fill(0);
    // Unrolled 4x loop to help LLVM auto-vectorize / pipeline on Cortex-A710/A510.
    let chunks = luma.chunks_exact(4);
    let rem = chunks.remainder();
    for c in chunks {
        out_hist[c[0] as usize] += 1;
        out_hist[c[1] as usize] += 1;
        out_hist[c[2] as usize] += 1;
        out_hist[c[3] as usize] += 1;
    }
    for &b in rem {
        out_hist[b as usize] += 1;
    }
}

/// Generates an RGBA8888 overlay buffer for focus peaking (cyan/green) and zebra stripes (red/white).
/// `luma` is `width * height` bytes; `out_rgba` must be `width * height * 4` bytes.
/// Runs in-place into a preallocated direct ByteBuffer.
pub fn compute_peaking_and_zebra(
    luma: &[u8],
    width: usize,
    height: usize,
    enable_peaking: bool,
    peaking_threshold: i32,
    enable_zebra: bool,
    zebra_threshold: u8,
    out_rgba: &mut [u8],
) {
    let expected_luma = width * height;
    let expected_rgba = expected_luma * 4;
    if luma.len() < expected_luma || out_rgba.len() < expected_rgba || width < 3 || height < 3 {
        return;
    }

    // Clear borders
    out_rgba[..expected_rgba].fill(0);

    let thresh_sq = peaking_threshold * peaking_threshold;

    for y in 1..(height - 1) {
        let row_prev = (y - 1) * width;
        let row_curr = y * width;
        let row_next = (y + 1) * width;

        for x in 1..(width - 1) {
            let idx = row_curr + x;
            let val = luma[idx];
            let out_idx = idx * 4;

            // Zebra stripes: diagonal 45-degree hatch on overexposed highlights
            if enable_zebra && val >= zebra_threshold {
                if ((x + y) & 7) < 3 {
                    out_rgba[out_idx] = 255;     // R
                    out_rgba[out_idx + 1] = 59;  // G
                    out_rgba[out_idx + 2] = 48;  // B
                    out_rgba[out_idx + 3] = 200; // A
                    continue;
                }
            }

            // Focus peaking: 3x3 Sobel gradient magnitude squared
            if enable_peaking {
                let p00 = luma[row_prev + x - 1] as i32;
                let p01 = luma[row_prev + x] as i32;
                let p02 = luma[row_prev + x + 1] as i32;
                let p10 = luma[row_curr + x - 1] as i32;
                let p12 = luma[row_curr + x + 1] as i32;
                let p20 = luma[row_next + x - 1] as i32;
                let p21 = luma[row_next + x] as i32;
                let p22 = luma[row_next + x + 1] as i32;

                let gx = -p00 + p02 - 2 * p10 + 2 * p12 - p20 + p22;
                let gy = -p00 - 2 * p01 - p02 + p20 + 2 * p21 + p22;
                let mag_sq = gx * gx + gy * gy;

                if mag_sq > thresh_sq {
                    out_rgba[out_idx] = 0;       // R
                    out_rgba[out_idx + 1] = 229; // G
                    out_rgba[out_idx + 2] = 255; // B (Crisp cyan)
                    out_rgba[out_idx + 3] = 210; // A
                }
            }
        }
    }
}

/// Evaluates whether the lens is likely smudged/dirty.
/// Uses Laplacian variance (edge sharpness), local contrast (block std-dev), and low-frequency haze
/// (elevated minimum luma floor across the frame).
/// Returns a smudge confidence score in [0.0, 1.0], where > 0.65 indicates likely smudged lens.
pub fn check_dirty_lens(luma: &[u8], width: usize, height: usize) -> f32 {
    if luma.len() < width * height || width < 16 || height < 16 {
        return 0.0;
    }

    let mut lap_sum: f64 = 0.0;
    let mut lap_sq_sum: f64 = 0.0;
    let mut count: u64 = 0;

    // Sample every 2nd pixel in interior to keep CPU cost negligible
    for y in (2..(height - 2)).step_by(2) {
        let row_prev = (y - 1) * width;
        let row_curr = y * width;
        let row_next = (y + 1) * width;
        for x in (2..(width - 2)).step_by(2) {
            let c = luma[row_curr + x] as i32;
            let lap = luma[row_prev + x] as i32
                + luma[row_next + x] as i32
                + luma[row_curr + x - 1] as i32
                + luma[row_curr + x + 1] as i32
                - 4 * c;
            let lf = lap as f64;
            lap_sum += lf;
            lap_sq_sum += lf * lf;
            count += 1;
        }
    }

    if count == 0 {
        return 0.0;
    }

    let mean_lap = lap_sum / (count as f64);
    let lap_var = (lap_sq_sum / (count as f64)) - mean_lap * mean_lap;

    // Measure global contrast & haze floor (5th percentile vs 95th percentile approximation via 16-bin coarse hist)
    let mut bins = [0u32; 16];
    let mut total = 0u32;
    for &p in luma.iter().step_by(4) {
        bins[(p >> 4) as usize] += 1;
        total += 1;
    }
    let p05_target = (total as f32 * 0.05) as u32;
    let p95_target = (total as f32 * 0.95) as u32;
    let mut acc = 0u32;
    let mut p05 = 0u32;
    let mut p95 = 255u32;
    let mut found_05 = false;
    for (i, &c) in bins.iter().enumerate() {
        acc += c;
        if !found_05 && acc >= p05_target {
            p05 = (i as u32) * 16;
            found_05 = true;
        }
        if acc >= p95_target {
            p95 = (i as u32) * 16 + 15;
            break;
        }
    }

    let dynamic_span = p95.saturating_sub(p05) as f32;
    let haze_floor = p05 as f32;

    // Smudged lens signature: very low Laplacian variance + compressed contrast + raised black floor
    let blur_score = (1.0 - (lap_var as f32 / 140.0).min(1.0)).max(0.0);
    let contrast_score = (1.0 - (dynamic_span / 130.0).min(1.0)).max(0.0);
    let haze_score = ((haze_floor - 28.0) / 50.0).clamp(0.0, 1.0);

    // Weighted combination: require both low sharpness and reduced contrast/haze
    let combined = blur_score * 0.50 + contrast_score * 0.30 + haze_score * 0.20;
    combined.clamp(0.0, 1.0)
}
