package com.example.rustcam.ui.theme

import android.provider.Settings
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext

/**
 * Centralized motion tokens for RustCam.
 * Designed around GPU-composited transforms (translation, scale, alpha, rotationZ)
 * with tactile spring physics, asymmetric enter/exit timing, and reduced-motion support.
 */
object MotionTokens {
    const val InstantMs = 90
    const val FastMs = 160
    const val StandardMs = 240
    const val EmphasisMs = 340

    val FastOutSlowIn = CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f)
    val CrispExit = CubicBezierEasing(0.4f, 0.0f, 1.0f, 1.0f)

    val SnappySpring = spring<Float>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = 620f
    )

    val TactileBounceSpring = spring<Float>(
        dampingRatio = 0.62f,
        stiffness = 520f
    )

    val SmoothSettleSpring = spring<Float>(
        dampingRatio = 0.85f,
        stiffness = 380f
    )

    fun drawerEnter(reducedMotion: Boolean = false): EnterTransition {
        if (reducedMotion) return fadeIn(tween(InstantMs))
        return fadeIn(tween(FastMs, easing = FastOutSlowIn)) +
            expandVertically(
                expandFrom = Alignment.Top,
                animationSpec = tween(StandardMs, easing = FastOutSlowIn)
            ) +
            slideInVertically(
                initialOffsetY = { -it / 5 },
                animationSpec = tween(StandardMs, easing = FastOutSlowIn)
            )
    }

    fun drawerExit(reducedMotion: Boolean = false): ExitTransition {
        if (reducedMotion) return fadeOut(tween(InstantMs))
        return fadeOut(tween(FastMs, easing = CrispExit)) +
            shrinkVertically(
                shrinkTowards = Alignment.Top,
                animationSpec = tween(FastMs, easing = CrispExit)
            )
    }

    fun bottomPanelEnter(reducedMotion: Boolean = false): EnterTransition {
        if (reducedMotion) return fadeIn(tween(InstantMs))
        return fadeIn(tween(FastMs, easing = FastOutSlowIn)) +
            slideInVertically(
                initialOffsetY = { it / 3 },
                animationSpec = tween(StandardMs, easing = FastOutSlowIn)
            )
    }

    fun bottomPanelExit(reducedMotion: Boolean = false): ExitTransition {
        if (reducedMotion) return fadeOut(tween(InstantMs))
        return fadeOut(tween(FastMs, easing = CrispExit)) +
            slideOutVertically(
                targetOffsetY = { it / 3 },
                animationSpec = tween(FastMs, easing = CrispExit)
            )
    }

    fun reticleEnter(reducedMotion: Boolean = false): EnterTransition {
        if (reducedMotion) return fadeIn(tween(InstantMs))
        return fadeIn(tween(InstantMs)) +
            scaleIn(
                initialScale = 1.28f,
                animationSpec = TactileBounceSpring
            )
    }

    fun reticleExit(reducedMotion: Boolean = false): ExitTransition {
        if (reducedMotion) return fadeOut(tween(InstantMs))
        return fadeOut(tween(FastMs, easing = CrispExit)) +
            scaleOut(
                targetScale = 0.90f,
                animationSpec = tween(FastMs, easing = CrispExit)
            )
    }
}

@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        val scale = runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1.0f
            )
        }.getOrDefault(1.0f)
        scale == 0f
    }
}

@Composable
fun rememberMotionRotation(targetDegrees: Float): State<Float> {
    val reduced = rememberReducedMotion()
    return animateFloatAsState(
        targetValue = targetDegrees,
        animationSpec = if (reduced) tween(0) else MotionTokens.SmoothSettleSpring,
        label = "gpuIconRotation"
    )
}
