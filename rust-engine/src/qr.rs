//! QR code detection and decoding using rqrr on downscaled luma frames.

use rqrr::PreparedImage;

/// Scans a grayscale (Y-plane) buffer for a QR code and returns the first decoded payload, if any.
pub fn decode_qr_from_luma(luma: &[u8], width: usize, height: usize) -> Option<String> {
    if luma.len() < width * height || width < 32 || height < 32 {
        return None;
    }

    let mut prepared = PreparedImage::prepare_from_greyscale(width, height, |x, y| {
        luma[y * width + x]
    });

    let grids = prepared.detect_grids();
    for grid in grids {
        if let Ok((_meta, content)) = grid.decode() {
            if !content.is_empty() {
                return Some(content);
            }
        }
    }
    None
}
