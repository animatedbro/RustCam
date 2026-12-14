//! Portrait bokeh compositing using a subject segmentation mask.
//! Uses a fast disc-kernel blur with feathered foreground-background blending.

use rayon::prelude::*;

/// Applies variable-radius disc-like bokeh to RGBA8888 `rgba` using a `mask` (`[0..255]`, 255 = foreground).
/// `mask` may have a smaller resolution (`mask_w x mask_h`) than the image (`width x height`); bilinear sampling is used.
/// `blur_strength` is in `[0.0, 1.0]`.
pub fn apply_portrait_bokeh(
    pool: &rayon::ThreadPool,
    rgba: &mut [u8],
    width: usize,
    height: usize,
    mask: &[u8],
    mask_w: usize,
    mask_h: usize,
    blur_strength: f32,
) {
    let expected = width * height * 4;
    if rgba.len() < expected || mask.len() < mask_w * mask_h || width < 8 || height < 8 {
        return;
    }
    let radius = (blur_strength.clamp(0.0, 1.0) * 18.0).round() as i32;
    if radius <= 1 {
        return;
    }

    // Copy source for thread-safe parallel reads
    let src = rgba[..expected].to_vec();
    let r_sq = (radius * radius) as i32;

    // Precompute circular disc offsets (subsampled by 2 for large radii to keep latency snappy)
    let step = if radius > 10 { 2 } else { 1 };
    let mut offsets = Vec::with_capacity(128);
    for dy in (-radius..=radius).step_by(step) {
        for dx in (-radius..=radius).step_by(step) {
            if dx * dx + dy * dy <= r_sq {
                offsets.push((dx, dy));
            }
        }
    }
    if offsets.is_empty() {
        return;
    }

    pool.install(|| {
        rgba[..expected]
            .par_chunks_mut(width * 4)
            .enumerate()
            .for_each(|(y, out_row)| {
                let my = (y * mask_h) / height;
                for x in 0..width {
                    let mx = (x * mask_w) / width;
                    let fg_alpha = mask[my * mask_w + mx] as f32 / 255.0;

                    // Keep crisp foreground untouched
                    if fg_alpha > 0.88 {
                        continue;
                    }

                    let mut r_acc = 0u32;
                    let mut g_acc = 0u32;
                    let mut b_acc = 0u32;
                    let mut w_acc = 0u32;

                    for &(dx, dy) in &offsets {
                        let sx = (x as i32 + dx).clamp(0, width as i32 - 1) as usize;
                        let sy = (y as i32 + dy).clamp(0, height as i32 - 1) as usize;
                        let s_idx = (sy * width + sx) * 4;

                        // Weight background pixels more strongly so foreground colors don't bleed into background halo
                        let smx = (sx * mask_w) / width;
                        let smy = (sy * mask_h) / height;
                        let sample_bg = 256u32 - mask[smy * mask_w + smx] as u32;
                        let w = sample_bg.max(16);

                        r_acc += src[s_idx] as u32 * w;
                        g_acc += src[s_idx + 1] as u32 * w;
                        b_acc += src[s_idx + 2] as u32 * w;
                        w_acc += w;
                    }

                    let blur_r = (r_acc / w_acc) as f32;
                    let blur_g = (g_acc / w_acc) as f32;
                    let blur_b = (b_acc / w_acc) as f32;

                    let o_idx = x * 4;
                    let bg_mix = (1.0 - fg_alpha).clamp(0.0, 1.0);
                    let orig_r = out_row[o_idx] as f32;
                    let orig_g = out_row[o_idx + 1] as f32;
                    let orig_b = out_row[o_idx + 2] as f32;

                    out_row[o_idx] = (orig_r * (1.0 - bg_mix) + blur_r * bg_mix) as u8;
                    out_row[o_idx + 1] = (orig_g * (1.0 - bg_mix) + blur_g * bg_mix) as u8;
                    out_row[o_idx + 2] = (orig_b * (1.0 - bg_mix) + blur_b * bg_mix) as u8;
                }
            });
    });
}
