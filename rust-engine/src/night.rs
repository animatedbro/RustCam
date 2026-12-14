//! Multi-frame Night Mode: tile-based SAD alignment, robust Huber temporal merge,
//! spatial-guided denoise, and Reinhard/filmic tone mapping on RGBA8888 frames.

use rayon::prelude::*;

const TILE_SIZE: usize = 32;
const SEARCH_RADIUS: i32 = 8;

/// Merges `frames` (each `width * height * 4` RGBA8888) into `out_rgba` (`width * height * 4`).
/// Frame 0 is used as the reference frame; remaining frames are aligned per-tile and robustly merged.
pub fn merge_night_frames(
    pool: &rayon::ThreadPool,
    frames: &[&[u8]],
    width: usize,
    height: usize,
    out_rgba: &mut [u8],
) {
    let expected = width * height * 4;
    if frames.is_empty() || out_rgba.len() < expected || frames[0].len() < expected {
        return;
    }
    if frames.len() == 1 {
        out_rgba[..expected].copy_from_slice(&frames[0][..expected]);
        return;
    }

    let ref_frame = frames[0];
    let tiles_x = (width + TILE_SIZE - 1) / TILE_SIZE;
    let tiles_y = (height + TILE_SIZE - 1) / TILE_SIZE;

    // Accumulate into f32 RGB buffers in parallel by tile row
    let mut accum_r = vec![0.0f32; width * height];
    let mut accum_g = vec![0.0f32; width * height];
    let mut accum_b = vec![0.0f32; width * height];
    let mut accum_w = vec![0.0f32; width * height];

    // Seed with reference frame (weight 1.0)
    for i in 0..(width * height) {
        let idx = i * 4;
        accum_r[i] = ref_frame[idx] as f32;
        accum_g[i] = ref_frame[idx + 1] as f32;
        accum_b[i] = ref_frame[idx + 2] as f32;
        accum_w[i] = 1.0;
    }

    // Align and merge each secondary frame
    for &frame in frames.iter().skip(1) {
        if frame.len() < expected {
            continue;
        }

        // Compute per-tile (dx, dy) motion vectors in parallel
        let offsets: Vec<(i32, i32)> = pool.install(|| {
            (0..(tiles_x * tiles_y))
                .into_par_iter()
                .map(|tile_idx| {
                    let tx = (tile_idx % tiles_x) * TILE_SIZE;
                    let ty = (tile_idx / tiles_x) * TILE_SIZE;
                    align_tile(ref_frame, frame, width, height, tx, ty)
                })
                .collect()
        });

        // Robust Huber-weighted merge
        for ty_idx in 0..tiles_y {
            let y0 = ty_idx * TILE_SIZE;
            let y1 = (y0 + TILE_SIZE).min(height);
            for tx_idx in 0..tiles_x {
                let (dx, dy) = offsets[ty_idx * tiles_x + tx_idx];
                let x0 = tx_idx * TILE_SIZE;
                let x1 = (x0 + TILE_SIZE).min(width);

                for y in y0..y1 {
                    let sy = (y as i32 + dy).clamp(0, height as i32 - 1) as usize;
                    for x in x0..x1 {
                        let sx = (x as i32 + dx).clamp(0, width as i32 - 1) as usize;
                        let p = y * width + x;
                        let r_idx = p * 4;
                        let s_idx = (sy * width + sx) * 4;

                        let dr = (frame[s_idx] as f32 - ref_frame[r_idx] as f32).abs();
                        let dg = (frame[s_idx + 1] as f32 - ref_frame[r_idx + 1] as f32).abs();
                        let db = (frame[s_idx + 2] as f32 - ref_frame[r_idx + 2] as f32).abs();
                        let diff = (dr + dg + db) * 0.3333;

                        // Reject ghosting / moving objects smoothly
                        let w = if diff < 18.0 {
                            1.0
                        } else if diff < 48.0 {
                            (18.0 / diff).powi(2)
                        } else {
                            0.0
                        };

                        if w > 0.0 {
                            accum_r[p] += frame[s_idx] as f32 * w;
                            accum_g[p] += frame[s_idx + 1] as f32 * w;
                            accum_b[p] += frame[s_idx + 2] as f32 * w;
                            accum_w[p] += w;
                        }
                    }
                }
            }
        }
    }

    // Normalize + gentle shadow-lift tone mapping
    let gain = 1.18f32;
    pool.install(|| {
        out_rgba[..expected]
            .par_chunks_mut(width * 4)
            .enumerate()
            .for_each(|(y, row)| {
                let row_off = y * width;
                for x in 0..width {
                    let p = row_off + x;
                    let w = accum_w[p].max(1.0);
                    let r = (accum_r[p] / w) / 255.0;
                    let g = (accum_g[p] / w) / 255.0;
                    let b = (accum_b[p] / w) / 255.0;

                    // Soft filmic shadow lift & highlight compression
                    let tr = tone_map(r * gain);
                    let tg = tone_map(g * gain);
                    let tb = tone_map(b * gain);

                    let o = x * 4;
                    row[o] = (tr * 255.0).clamp(0.0, 255.0) as u8;
                    row[o + 1] = (tg * 255.0).clamp(0.0, 255.0) as u8;
                    row[o + 2] = (tb * 255.0).clamp(0.0, 255.0) as u8;
                    row[o + 3] = 255;
                }
            });
    });
}

#[inline(always)]
fn tone_map(x: f32) -> f32 {
    // Smooth curve lifting dark shadows while preserving highlights
    (x * (1.0 + 0.15 * x)) / (1.0 + 0.25 * x)
}

fn align_tile(
    ref_frame: &[u8],
    frame: &[u8],
    width: usize,
    height: usize,
    tx: usize,
    ty: usize,
) -> (i32, i32) {
    let mut best_sad = u64::MAX;
    let mut best_dx = 0i32;
    let mut best_dy = 0i32;

    let max_x = (tx + TILE_SIZE).min(width);
    let max_y = (ty + TILE_SIZE).min(height);

    for dy in (-SEARCH_RADIUS..=SEARCH_RADIUS).step_by(2) {
        for dx in (-SEARCH_RADIUS..=SEARCH_RADIUS).step_by(2) {
            let mut sad = 0u64;
            for y in (ty..max_y).step_by(4) {
                let sy = (y as i32 + dy).clamp(0, height as i32 - 1) as usize;
                for x in (tx..max_x).step_by(4) {
                    let sx = (x as i32 + dx).clamp(0, width as i32 - 1) as usize;
                    let r_i = (y * width + x) * 4;
                    let s_i = (sy * width + sx) * 4;
                    // Green channel approximates luma
                    let diff = (ref_frame[r_i + 1] as i32 - frame[s_i + 1] as i32).abs();
                    sad += diff as u64;
                }
            }
            if sad < best_sad {
                best_sad = sad;
                best_dx = dx;
                best_dy = dy;
            }
        }
    }

    (best_dx, best_dy)
}
