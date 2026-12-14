package com.example.rustcam.engine

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Zero-copy JNI bridge to the Rust native processing engine (`librustcam_engine.so`).
 * All buffers passed across JNI MUST be direct ByteBuffers (`ByteBuffer.allocateDirect`).
 */
object NativeEngine {
    init {
        System.loadLibrary("rustcam_engine")
        nativeInit()
    }

    external fun nativeInit()

    external fun nativeComputeHistogram(
        lumaBuf: ByteBuffer,
        length: Int,
        outHist: IntArray
    )

    external fun nativeComputeOverlays(
        lumaBuf: ByteBuffer,
        width: Int,
        height: Int,
        enablePeaking: Boolean,
        peakingThreshold: Int,
        enableZebra: Boolean,
        zebraThreshold: Int,
        outRgbaBuf: ByteBuffer
    )

    external fun nativeCheckDirtyLens(
        lumaBuf: ByteBuffer,
        width: Int,
        height: Int
    ): Float

    external fun nativeDecodeQr(
        lumaBuf: ByteBuffer,
        width: Int,
        height: Int
    ): String?

    external fun nativeLockSubject(
        lumaBuf: ByteBuffer,
        width: Int,
        height: Int,
        normCx: Float,
        normCy: Float
    )

    external fun nativeClearSubject()

    external fun nativeTrackSubject(
        lumaBuf: ByteBuffer,
        width: Int,
        height: Int,
        outRegion: FloatArray
    ): Boolean

    external fun nativeApplyPortraitBokeh(
        rgbaBuf: ByteBuffer,
        width: Int,
        height: Int,
        maskBuf: ByteBuffer,
        maskW: Int,
        maskH: Int,
        blurStrength: Float
    )

    external fun nativeMergeNightFrames(
        frameBufs: Array<ByteBuffer>,
        width: Int,
        height: Int,
        outRgbaBuf: ByteBuffer
    )

    external fun nativeFuseHdrFrames(
        frameBufs: Array<ByteBuffer>,
        width: Int,
        height: Int,
        outRgbaBuf: ByteBuffer
    )

    external fun nativeScoreTimelapseFrame(
        currLumaBuf: ByteBuffer,
        prevLumaBuf: ByteBuffer,
        width: Int,
        height: Int
    ): Float
}

/**
 * Preallocated direct ByteBuffer pool for zero-allocation per-frame analysis.
 */
class FrameBufferPool(width: Int, height: Int) {
    val lumaSize: Int = width * height
    val rgbaSize: Int = width * height * 4

    val lumaBuffer: ByteBuffer = ByteBuffer.allocateDirect(lumaSize).order(ByteOrder.nativeOrder())
    val prevLumaBuffer: ByteBuffer = ByteBuffer.allocateDirect(lumaSize).order(ByteOrder.nativeOrder())
    val overlayRgbaBuffer: ByteBuffer = ByteBuffer.allocateDirect(rgbaSize).order(ByteOrder.nativeOrder())

    val histogramBins = IntArray(256)
    val trackingRegion = FloatArray(5)
}
