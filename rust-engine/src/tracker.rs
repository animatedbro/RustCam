//! Lightweight template-matching subject tracker for Focus Lock.
//! Operates on downscaled luma frames with zero per-frame heap allocation.

pub struct SubjectTracker {
    template: Vec<u8>,
    tpl_w: usize,
    tpl_h: usize,
    cx: f32,
    cy: f32,
    box_w: f32,
    box_h: f32,
    active: bool,
}

impl SubjectTracker {
    pub fn new() -> Self {
        Self {
            template: vec![0u8; 32 * 32],
            tpl_w: 24,
            tpl_h: 24,
            cx: 0.5,
            cy: 0.5,
            box_w: 0.15,
            box_h: 0.15,
            active: false,
        }
    }

    /// Initializes the tracker template around normalized `(norm_cx, norm_cy)` in `[0, 1]`.
    pub fn lock(&mut self, luma: &[u8], width: usize, height: usize, norm_cx: f32, norm_cy: f32) {
        if luma.len() < width * height || width < 32 || height < 32 {
            return;
        }
        self.tpl_w = (width / 10).clamp(16, 32);
        self.tpl_h = (height / 10).clamp(16, 32);
        self.cx = norm_cx.clamp(0.05, 0.95);
        self.cy = norm_cy.clamp(0.05, 0.95);
        self.box_w = self.tpl_w as f32 / width as f32;
        self.box_h = self.tpl_h as f32 / height as f32;

        let start_x = ((self.cx * width as f32) as isize - (self.tpl_w as isize / 2))
            .clamp(0, (width - self.tpl_w) as isize) as usize;
        let start_y = ((self.cy * height as f32) as isize - (self.tpl_h as isize / 2))
            .clamp(0, (height - self.tpl_h) as isize) as usize;

        for ty in 0..self.tpl_h {
            let src_off = (start_y + ty) * width + start_x;
            let dst_off = ty * self.tpl_w;
            self.template[dst_off..dst_off + self.tpl_w]
                .copy_from_slice(&luma[src_off..src_off + self.tpl_w]);
        }
        self.active = true;
    }

    pub fn clear(&mut self) {
        self.active = false;
    }

    /// Tracks the locked subject in a new frame, writing `[cx, cy, w, h, confidence]` into `out`.
    pub fn update(&mut self, luma: &[u8], width: usize, height: usize, out: &mut [f32; 5]) -> bool {
        if !self.active || luma.len() < width * height || width <= self.tpl_w || height <= self.tpl_h {
            out[4] = 0.0;
            return false;
        }

        let pred_x = ((self.cx * width as f32) as isize - (self.tpl_w as isize / 2))
            .clamp(0, (width - self.tpl_w) as isize);
        let pred_y = ((self.cy * height as f32) as isize - (self.tpl_h as isize / 2))
            .clamp(0, (height - self.tpl_h) as isize);

        // Search window: +/- 24 pixels around predicted top-left, coarse step 2 then refine step 1
        let search_r: isize = 24;
        let min_x = (pred_x - search_r).max(0) as usize;
        let max_x = (pred_x + search_r).min((width - self.tpl_w) as isize) as usize;
        let min_y = (pred_y - search_r).max(0) as usize;
        let max_y = (pred_y + search_r).min((height - self.tpl_h) as isize) as usize;

        let mut best_sad = u64::MAX;
        let mut best_x = pred_x as usize;
        let mut best_y = pred_y as usize;

        // Coarse search (step 2)
        for y in (min_y..=max_y).step_by(2) {
            for x in (min_x..=max_x).step_by(2) {
                let sad = self.compute_sad(luma, width, x, y, 2);
                if sad < best_sad {
                    best_sad = sad;
                    best_x = x;
                    best_y = y;
                }
            }
        }

        // Fine search (+/- 2 pixels, step 1)
        let f_min_x = best_x.saturating_sub(2).max(min_x);
        let f_max_x = (best_x + 2).min(max_x);
        let f_min_y = best_y.saturating_sub(2).max(min_y);
        let f_max_y = (best_y + 2).min(max_y);
        best_sad = u64::MAX;

        for y in f_min_y..=f_max_y {
            for x in f_min_x..=f_max_x {
                let sad = self.compute_sad(luma, width, x, y, 1);
                if sad < best_sad {
                    best_sad = sad;
                    best_x = x;
                    best_y = y;
                }
            }
        }

        let avg_err = best_sad as f32 / (self.tpl_w * self.tpl_h) as f32;
        let confidence = (1.0 - (avg_err / 48.0)).clamp(0.0, 1.0);

        if confidence > 0.35 {
            self.cx = (best_x as f32 + self.tpl_w as f32 * 0.5) / width as f32;
            self.cy = (best_y as f32 + self.tpl_h as f32 * 0.5) / height as f32;

            // Gentle exponential template adaptation (alpha = 0.12) to handle lighting/scale drift
            if confidence > 0.65 {
                for ty in 0..self.tpl_h {
                    let src_off = (best_y + ty) * width + best_x;
                    let dst_off = ty * self.tpl_w;
                    for tx in 0..self.tpl_w {
                        let old = self.template[dst_off + tx] as u32;
                        let cur = luma[src_off + tx] as u32;
                        self.template[dst_off + tx] = ((old * 7 + cur) >> 3) as u8;
                    }
                }
            }
        }

        out[0] = self.cx;
        out[1] = self.cy;
        out[2] = self.box_w;
        out[3] = self.box_h;
        out[4] = confidence;
        confidence > 0.35
    }

    #[inline(always)]
    fn compute_sad(&self, luma: &[u8], width: usize, ox: usize, oy: usize, step: usize) -> u64 {
        let mut sad = 0u64;
        for ty in (0..self.tpl_h).step_by(step) {
            let src_row = (oy + ty) * width + ox;
            let tpl_row = ty * self.tpl_w;
            for tx in (0..self.tpl_w).step_by(step) {
                let diff = (luma[src_row + tx] as i32 - self.template[tpl_row + tx] as i32).abs();
                sad += diff as u64;
            }
        }
        sad
    }
}
