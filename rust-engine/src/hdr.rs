//! Multi-exposure HDR fusion (Mertens-style well-exposedness + local contrast weighting).

use rayon::prelude::*;

/// Fuses 2 or more bracketed RGBA8888 frames (e.g. under, normal, over) into `out_rgba`.
pub fn fuse_hdr_frames(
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

    pool.install(|| {
        out_rgba[..expected]
            .par_chunks_mut(width * 4)
            .enumerate()
            .for_each(|(y, out_row)| {
                for x in 0..width {
                    let idx = (y * width + x) * 4;
                    let mut r_sum = 0.0f32;
                    let mut g_sum = 0.0f32;
                    let mut b_sum = 0.0f32;
                    let mut w_sum = 0.0f32;

                    for &frame in frames {
                        if frame.len() < expected {
                            continue;
                        }
                        let r = frame[idx] as f32 / 255.0;
                        let g = frame[idx + 1] as f32 / 255.0;
                        let b = frame[idx + 2] as f32 / 255.0;

                        // Well-exposedness Gaussian centered at 0.5 (sigma = 0.22)
                        let er = (-(r - 0.5).powi(2) / (2.0 * 0.22 * 0.22)).exp();
                        let eg = (-(g - 0.5).powi(2) / (2.0 * 0.22 * 0.22)).exp();
                        let eb = (-(b - 0.5).powi(2) / (2.0 * 0.22 * 0.22)).exp();
                        let exp_w = er * eg * eb;

                        // Saturation weight
                        let mean = (r + g + b) * 0.3333;
                        let sat = (((r - mean).powi(2) + (g - mean).powi(2) + (b - mean).powi(2))
                            * 0.3333)
                            .sqrt();

                        let w = (exp_w + 0.05) * (0.5 + sat);
                        r_sum += r * w;
                        g_sum += g * w;
                        b_sum += b * w;
                        w_sum += w;
                    }

                    let inv_w = if w_sum > 1e-6 { 1.0 / w_sum } else { 1.0 };
                    let o = x * 4;
                    out_row[o] = (r_sum * inv_w * 255.0).clamp(0.0, 255.0) as u8;
                    out_row[o + 1] = (g_sum * inv_w * 255.0).clamp(0.0, 255.0) as u8;
                    out_row[o + 2] = (b_sum * inv_w * 255.0).clamp(0.0, 255.0) as u8;
                    out_row[o + 3] = 255;
                }
            });
    });
}
