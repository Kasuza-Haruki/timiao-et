package app.timiao.et.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import app.timiao.et.R
import app.timiao.et.core.LinkState
import app.timiao.et.ui.theme.LocalReducedMotion
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private object CatPalette {
    val face = Color(0xFFF7EADB)
    val outline = Color(0xFF3E2A1E)
    val earOuter = Color(0xFF6B4A33)
    val earInner = Color(0xFFC99C7B)
    val muzzle = Color(0xFFA97F60)
    val pupil = Color(0xFF1D1822)
    val eyeBlue = Color(0xFFBFE3EF)
    val tearBlue = Color(0xFF9FD3FF)
    val blush = Color(0xFFFF9E8A)
    val tongue = Color(0xFFF28B82)
    val sleepBlue = Color(0xFF9AA7D6)
    val sparkleGold = Color(0xFFFFD166)
}

/**
 * 缇喵 mascot, drawn from scratch in Compose Canvas.
 *
 * Siamese palette: cream face, dark-brown ears and muzzle mask, big glass-bead
 * eyes (black pupil, pale-blue lower crescent, white highlights). No details
 * borrowed from any existing IP; the antenna is our own connection metaphor.
 *
 * Within each [LinkState], the mascot randomly cycles between expressive
 * animated [CatVariant] forms (and switches immediately when tapped if
 * [interactive] is true). Respects [LocalReducedMotion].
 */
@Composable
fun CatMascot(
    state: LinkState,
    modifier: Modifier = Modifier,
    interactive: Boolean = false,
    variantOverride: CatVariant? = null,
) {
    val reduced = LocalReducedMotion.current
    val accent = MaterialTheme.colorScheme.primary

    var currentVariant by remember(state) {
        mutableStateOf(
            if (reduced) defaultVariant(state)
            else nextRandomVariant(state, null),
        )
    }
    var tapNonce by remember(state) { mutableIntStateOf(0) }
    val activeVariant = variantOverride ?: if (reduced) defaultVariant(state) else currentVariant

    val popScale = remember { Animatable(1f) }
    LaunchedEffect(activeVariant, tapNonce, reduced) {
        if (reduced) {
            popScale.snapTo(1f)
            return@LaunchedEffect
        }
        popScale.animateTo(
            targetValue = 0.94f,
            animationSpec = tween(durationMillis = 85, easing = FastOutSlowInEasing),
        )
        popScale.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMedium,
            ),
        )
    }

    LaunchedEffect(state, reduced, variantOverride, tapNonce) {
        if (reduced || variantOverride != null) return@LaunchedEffect
        val range = variantHoldRangeMillis(state)
        while (true) {
            val dwell = Random.nextLong(range.first, range.last + 1L)
            delay(dwell)
            currentVariant = nextRandomVariant(state, currentVariant)
        }
    }

    val phase: Float
    val subPhase: Float
    if (reduced) {
        phase = 0f
        subPhase = 0f
    } else {
        val transition = rememberInfiniteTransition(label = "cat-motion")
        phase = transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 4_200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "cat-phase",
        ).value
        subPhase = transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1_400, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "cat-subphase",
        ).value
    }

    val antennaTarget = when (state) {
        LinkState.Connecting, LinkState.Connected -> 1f
        LinkState.Idle, LinkState.Error -> 0.14f
    }
    val antennaExt by animateFloatAsState(
        targetValue = antennaTarget,
        animationSpec = tween(durationMillis = if (reduced) 0 else 420, easing = FastOutSlowInEasing),
        label = "antenna",
    )

    val baseTiltTarget = when (activeVariant) {
        CatVariant.IdleDaydream -> -6f
        CatVariant.ConnectingListen -> 7f
        CatVariant.ConnectedWink -> 6f
        CatVariant.ConnectedPlayful -> -7f
        CatVariant.ConnectedCool -> -2.5f
        CatVariant.ErrorPout -> -4f
        else -> 0f
    }
    val baseTilt by animateFloatAsState(
        targetValue = baseTiltTarget,
        animationSpec = tween(durationMillis = if (reduced) 0 else 360, easing = FastOutSlowInEasing),
        label = "head-tilt",
    )

    val earDroopTarget = when (activeVariant) {
        CatVariant.IdleSleep, CatVariant.IdleLoaf -> 0.22f
        CatVariant.IdleYawn -> 0.35f
        CatVariant.ConnectingListen, CatVariant.ConnectedStarry, CatVariant.ConnectedPeek -> -0.22f
        CatVariant.ErrorPout -> 1.3f
        CatVariant.ErrorSqueeze -> 0.45f
        else -> 0f
    }
    val earDroop by animateFloatAsState(
        targetValue = earDroopTarget,
        animationSpec = tween(durationMillis = if (reduced) 0 else 320, easing = FastOutSlowInEasing),
        label = "ear-droop",
    )

    val tau = 2f * PI.toFloat()
    val slowWave = if (reduced) 0f else sin(phase * tau)
    val fastWave = if (reduced) 0f else sin(subPhase * tau)
    val pulse = if (reduced) 0.6f else (slowWave * 0.5f + 0.5f)
    val breath = if (reduced) 1f else 1f + slowWave * 0.014f
    val blinking = !reduced &&
        (activeVariant == CatVariant.ConnectedHappy ||
            activeVariant == CatVariant.ConnectedStarry ||
            activeVariant == CatVariant.ConnectedPlayful ||
            activeVariant == CatVariant.ConnectedPeek) &&
        phase in 0.70f..0.73f

    // Variant-specific continuous motion offsets
    val dynamicTilt = when {
        reduced -> 0f
        activeVariant == CatVariant.IdleLoaf -> slowWave * 2.5f
        activeVariant == CatVariant.IdleDaydream -> slowWave * 3.5f
        activeVariant == CatVariant.ConnectedWave -> fastWave * 3f
        activeVariant == CatVariant.ConnectedPurr -> slowWave * 2.2f
        activeVariant == CatVariant.ConnectedVibe -> fastWave * 5.2f
        activeVariant == CatVariant.ConnectedCool -> slowWave * 2.0f
        activeVariant == CatVariant.ConnectedPlayful -> slowWave * 3.2f
        activeVariant == CatVariant.ErrorDizzy -> slowWave * 7.5f
        else -> 0f
    }
    val dynamicBobY = when {
        reduced -> 0f
        activeVariant == CatVariant.ConnectingBounce -> -abs(fastWave) * 7.5f
        activeVariant == CatVariant.ConnectedVibe -> -abs(fastWave) * 3.2f
        activeVariant == CatVariant.ConnectedHappy ||
            activeVariant == CatVariant.ConnectedStarry -> slowWave * 2.0f
        activeVariant == CatVariant.ConnectedCool -> -abs(slowWave) * 1.6f
        activeVariant == CatVariant.ConnectedPurr -> fastWave * 0.7f
        activeVariant == CatVariant.ConnectedPeek -> slowWave * 1.4f
        else -> 0f
    }
    val dynamicShakeX = when {
        reduced -> 0f
        activeVariant == CatVariant.ErrorSqueeze -> sin(subPhase * tau * 2f) * 1.2f
        activeVariant == CatVariant.ConnectedPurr -> sin(subPhase * tau * 3f) * 0.45f
        else -> 0f
    }
    val bounceStretchY = if (!reduced && activeVariant == CatVariant.ConnectingBounce) {
        1f + (abs(fastWave) - 0.5f) * 0.05f
    } else {
        1f
    }
    val bounceStretchX = 1f / bounceStretchY

    // Yawn curve (0 = relaxed, 1 = peak yawn)
    val yawnAmount = if (activeVariant == CatVariant.IdleYawn && !reduced) {
        val t = ((phase - 0.18f) / 0.44f).coerceIn(0f, 1f)
        if (phase in 0.18f..0.62f) sin(t * PI.toFloat()) else 0f
    } else if (activeVariant == CatVariant.IdleYawn) {
        0.75f
    } else {
        0f
    }

    // Ear twitch angles (degrees)
    val leftEarTwitch = when {
        reduced -> 0f
        activeVariant == CatVariant.IdleDaydream && subPhase in 0.15f..0.35f ->
            -sin(((subPhase - 0.15f) / 0.20f) * PI.toFloat()) * 14f
        activeVariant == CatVariant.ConnectedPlayful && subPhase in 0.2f..0.42f ->
            -sin(((subPhase - 0.2f) / 0.22f) * PI.toFloat()) * 12f
        activeVariant == CatVariant.ConnectingListen ->
            sin(subPhase * tau) * 6f
        else -> 0f
    }
    val rightEarTwitch = when {
        reduced -> 0f
        activeVariant == CatVariant.ConnectingListen ->
            -sin(subPhase * tau) * 6f
        activeVariant == CatVariant.ConnectedWave && subPhase in 0.5f..0.75f ->
            sin(((subPhase - 0.5f) / 0.25f) * PI.toFloat()) * 9f
        activeVariant == CatVariant.ConnectedPeek && subPhase in 0.35f..0.55f ->
            sin(((subPhase - 0.35f) / 0.20f) * PI.toFloat()) * 8f
        else -> 0f
    }

    val description = stringResource(
        when (state) {
            LinkState.Idle -> R.string.cat_idle_desc
            LinkState.Connecting -> R.string.cat_connecting_desc
            LinkState.Connected -> R.string.cat_connected_desc
            LinkState.Error -> R.string.cat_error_desc
        },
    )

    val interactionModifier = if (interactive && variantOverride == null) {
        Modifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
        ) {
            currentVariant = nextRandomVariant(state, currentVariant)
            tapNonce++
        }
    } else {
        Modifier
    }

    Canvas(
        modifier = modifier
            .then(interactionModifier)
            .semantics { contentDescription = description },
    ) {
        val vw = 136f
        val vh = 122f
        val s = min(size.width / vw, size.height / vh)
        val ox = (size.width - vw * s) / 2f
        val oy = (size.height - vh * s) / 2f

        withTransform({
            translate(ox, oy)
            scale(s, s, Offset.Zero)
        }) {
            // Connection glow behind the cat.
            if (state == LinkState.Connected) {
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(accent.copy(alpha = 0.18f + 0.08f * pulse), Color.Transparent),
                    ),
                    radius = 60f,
                    center = Offset(68f, 68f),
                )
            }

            // Optional peeking tail behind the head.
            if (activeVariant == CatVariant.IdleLoaf || activeVariant == CatVariant.ConnectedPurr) {
                drawTail(slowWave, activeVariant == CatVariant.ConnectedPurr)
            }

            withTransform({
                translate(dynamicShakeX, dynamicBobY)
                scale(
                    scaleX = popScale.value * bounceStretchX,
                    scaleY = popScale.value * bounceStretchY,
                    pivot = Offset(68f, 76f),
                )
                rotate(baseTilt + dynamicTilt, pivot = Offset(68f, 76f))
            }) {
                drawAntenna(
                    state = state,
                    variant = activeVariant,
                    extension = antennaExt,
                    accent = accent,
                    pulse = pulse,
                    subPhase = subPhase,
                    reduced = reduced,
                )
                drawCatBody(
                    breath = breath,
                    earDroop = earDroop,
                    leftEarTwitch = leftEarTwitch,
                    rightEarTwitch = rightEarTwitch,
                    puffedCheeks = activeVariant == CatVariant.ErrorPout,
                )
                drawFace(
                    variant = activeVariant,
                    accent = accent,
                    blinking = blinking,
                    phase = phase,
                    subPhase = subPhase,
                    yawnAmount = yawnAmount,
                    reduced = reduced,
                )
                drawWhiskers(
                    perk = activeVariant == CatVariant.ConnectingBounce ||
                        activeVariant == CatVariant.ConnectedStarry,
                    fastWave = fastWave,
                    reduced = reduced,
                )

                // Head accessories & foreground paws
                when (activeVariant) {
                    CatVariant.IdleLoaf -> drawTuckedPaws()
                    CatVariant.IdleYawn -> drawYawnPaws(yawnAmount)
                    CatVariant.ConnectingListen -> drawListenPaw(fastWave)
                    CatVariant.ConnectedWave -> drawWavingPaw(fastWave, accent)
                    CatVariant.ConnectedVibe -> drawHeadphones(accent)
                    CatVariant.ConnectedPeek -> drawPeekPaws(slowWave)
                    else -> Unit
                }
            }

            // Floating / state-specific overlay decorations (in world space so they drift cleanly)
            drawVariantDecorations(
                variant = activeVariant,
                accent = accent,
                pulse = pulse,
                phase = phase,
                subPhase = subPhase,
                reduced = reduced,
            )
        }
    }
}

private fun DrawScope.drawCatBody(
    breath: Float,
    earDroop: Float,
    leftEarTwitch: Float,
    rightEarTwitch: Float,
    puffedCheeks: Boolean,
) {
    val droopDeg = earDroop * 18f

    // Left ear
    withTransform({
        rotate(degrees = -droopDeg + leftEarTwitch, pivot = Offset(46f, 44f))
    }) {
        val leftEar = Path().apply {
            moveTo(27f, 57f)
            lineTo(31f, 16f)
            quadraticTo(32f, 10f, 38f, 14f)
            lineTo(65f, 37f)
            close()
        }
        drawPath(leftEar, CatPalette.earOuter)
        drawPath(leftEar, CatPalette.outline, style = Stroke(width = 2.2f, join = StrokeJoin.Round))

        val leftInner = Path().apply {
            moveTo(37f, 46f)
            lineTo(38f, 26f)
            lineTo(54f, 37f)
            close()
        }
        drawPath(leftInner, CatPalette.earInner)
    }

    // Right ear
    withTransform({
        rotate(degrees = droopDeg + rightEarTwitch, pivot = Offset(90f, 44f))
    }) {
        val rightEar = Path().apply {
            moveTo(109f, 57f)
            lineTo(105f, 16f)
            quadraticTo(104f, 10f, 98f, 14f)
            lineTo(71f, 37f)
            close()
        }
        drawPath(rightEar, CatPalette.earOuter)
        drawPath(rightEar, CatPalette.outline, style = Stroke(width = 2.2f, join = StrokeJoin.Round))

        val rightInner = Path().apply {
            moveTo(99f, 46f)
            lineTo(98f, 26f)
            lineTo(82f, 37f)
            close()
        }
        drawPath(rightInner, CatPalette.earInner)
    }

    // Head oval + Siamese muzzle mask
    withTransform({
        scale(
            scaleX = if (puffedCheeks) breath * 1.035f else breath,
            scaleY = breath,
            pivot = Offset(68f, 88f),
        )
    }) {
        drawOval(
            color = CatPalette.face,
            topLeft = Offset(22f, 31f),
            size = Size(92f, 74f),
        )
        drawOval(
            color = CatPalette.outline,
            topLeft = Offset(22f, 31f),
            size = Size(92f, 74f),
            style = Stroke(width = 2.4f),
        )
        drawOval(
            color = CatPalette.muzzle,
            topLeft = Offset(52f, 64f),
            size = Size(32f, 26f),
        )
    }

    // Nose
    val nose = Path().apply {
        moveTo(65f, 73.5f)
        lineTo(71f, 73.5f)
        lineTo(68f, 77f)
        close()
    }
    drawPath(nose, CatPalette.outline)
}

private fun DrawScope.drawFace(
    variant: CatVariant,
    accent: Color,
    blinking: Boolean,
    phase: Float,
    subPhase: Float,
    yawnAmount: Float,
    reduced: Boolean,
) {
    val eyeStroke = Stroke(width = 2.4f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val tau = 2f * PI.toFloat()

    when (variant) {
        CatVariant.IdleSleep -> {
            drawSleepingArcs(eyeStroke)
            drawGentleSmile(eyeStroke)
        }

        CatVariant.IdleLoaf -> {
            drawSleepingArcs(eyeStroke, yOffset = 1f)
            drawCheekBlush(alpha = 0.25f)
            drawOmegaMouth(eyeStroke, yOffset = 0.5f)
        }

        CatVariant.IdleYawn -> {
            if (yawnAmount > 0.35f) {
                // Tightly squinted eyes during yawn
                drawSquintArc(47f, 65f, eyeStroke, leftSide = true)
                drawSquintArc(89f, 65f, eyeStroke, leftSide = false)
            } else {
                drawSleepingArcs(eyeStroke)
            }
            if (yawnAmount > 0.1f) {
                val rX = 3.2f + yawnAmount * 4.0f
                val rY = 2.2f + yawnAmount * 5.8f
                drawOval(
                    color = CatPalette.outline,
                    topLeft = Offset(68f - rX, 82f - rY * 0.5f),
                    size = Size(rX * 2f, rY * 2f),
                )
                drawOval(
                    color = CatPalette.tongue,
                    topLeft = Offset(68f - rX * 0.65f, 82f + rY * 0.35f),
                    size = Size(rX * 1.3f, rY * 0.9f),
                )
            } else {
                drawGentleSmile(eyeStroke)
            }
        }

        CatVariant.IdleDaydream -> {
            // Dreamy half-lidded eyes looking lazily to the upper right
            val gazeX = if (reduced) 1.5f else 1.8f + sin(phase * tau) * 1.4f
            drawHalfLiddedEye(47f, 65f, gazeX, -1.2f, eyeStroke)
            drawHalfLiddedEye(89f, 65f, gazeX, -1.2f, eyeStroke)
            drawGentleSmile(eyeStroke)
        }

        CatVariant.ConnectingRadar -> {
            // Wide searching eyes glancing left <-> right
            val lookX = if (reduced) 0f else sin(phase * tau) * 3.8f
            drawSearchingEye(47f, 65f, lookX, 0f)
            drawSearchingEye(89f, 65f, lookX, 0f)
            drawCircle(
                color = CatPalette.outline,
                radius = 2.5f,
                center = Offset(68f, 82f),
                style = Stroke(width = 1.9f),
            )
        }

        CatVariant.ConnectingListen -> {
            // Sparkling curious eyes slightly looking right
            drawGlassEye(47f, 65f, gazeX = 1.6f, gazeY = -0.8f)
            drawGlassEye(89f, 65f, gazeX = 1.6f, gazeY = -0.8f)
            drawCheekBlush(alpha = 0.28f)
            val mouth = Path().apply {
                moveTo(64f, 81.5f)
                quadraticTo(68f, 84.5f, 72f, 81.5f)
            }
            drawPath(mouth, CatPalette.outline, style = eyeStroke)
        }

        CatVariant.ConnectingBounce -> {
            // Focused eyes looking up toward the blinking antenna
            drawSearchingEye(47f, 65f, 0f, -2.2f)
            drawSearchingEye(89f, 65f, 0f, -2.2f)
            drawCheekBlush(alpha = 0.32f)
            drawOmegaMouth(eyeStroke)
        }

        CatVariant.ConnectedHappy -> {
            drawCheekBlush(alpha = 0.32f)
            if (blinking) {
                drawBlinkArcs(eyeStroke)
            } else {
                drawGlassEye(47f, 65f)
                drawGlassEye(89f, 65f)
            }
            drawOmegaMouth(eyeStroke)
        }

        CatVariant.ConnectedWave -> {
            drawCheekBlush(alpha = 0.42f)
            drawHappyCrescentEyes(eyeStroke)
            drawOpenHappyMouth(eyeStroke)
        }

        CatVariant.ConnectedWink -> {
            drawCheekBlush(alpha = 0.42f)
            drawGlassEye(47f, 65f)
            // Right eye playful wink (centered cleanly at x=89)
            val wink = Path().apply {
                moveTo(95f, 60.5f)
                lineTo(83.5f, 65.5f)
                lineTo(95f, 70.5f)
            }
            drawPath(wink, CatPalette.outline, style = eyeStroke)
            drawOpenHappyMouth(eyeStroke)
        }

        CatVariant.ConnectedPurr -> {
            drawCheekBlush(alpha = 0.48f)
            drawHappyCrescentEyes(eyeStroke, lift = 1.5f)
            drawOmegaMouth(eyeStroke)
            // Soft purr vibration waves beside cheeks
            val purrAlpha = if (reduced) 0.55f else 0.35f + 0.4f * abs(sin(subPhase * tau))
            val purrStroke = Stroke(width = 1.5f, cap = StrokeCap.Round)
            val leftPurr = Path().apply {
                moveTo(26f, 84f)
                quadraticTo(23f, 86.5f, 26f, 89f)
            }
            val rightPurr = Path().apply {
                moveTo(110f, 84f)
                quadraticTo(113f, 86.5f, 110f, 89f)
            }
            drawPath(leftPurr, accent.copy(alpha = purrAlpha), style = purrStroke)
            drawPath(rightPurr, accent.copy(alpha = purrAlpha), style = purrStroke)
        }

        CatVariant.ConnectedStarry -> {
            drawCheekBlush(alpha = 0.38f)
            if (blinking) {
                drawBlinkArcs(eyeStroke)
            } else {
                val starSpin = if (reduced) 0f else subPhase * 360f
                drawStarryGlassEye(47f, 65f, starSpin, accent)
                drawStarryGlassEye(89f, 65f, -starSpin, accent)
            }
            drawOpenHappyMouth(eyeStroke)
        }

        CatVariant.ConnectedVibe -> {
            drawCheekBlush(alpha = 0.38f)
            drawHappyCrescentEyes(eyeStroke, lift = 1.0f)
            drawOmegaMouth(eyeStroke)
        }

        CatVariant.ConnectedCool -> {
            drawSunglasses(subPhase, reduced)
            // Confident smirk
            val smirk = Path().apply {
                moveTo(62f, 81.5f)
                quadraticTo(68f, 85.2f, 75.5f, 79.8f)
            }
            drawPath(smirk, CatPalette.outline, style = eyeStroke)
        }

        CatVariant.ConnectedPlayful -> {
            drawCheekBlush(alpha = 0.44f)
            if (blinking) {
                drawBlinkArcs(eyeStroke)
            } else {
                drawGlassEye(47f, 65f, gazeX = -1.6f, gazeY = -1.2f)
                drawGlassEye(89f, 65f, gazeX = -1.6f, gazeY = -1.2f)
            }
            // Cute pink blep tongue peeking out below the omega mouth
            val blep = Path().apply {
                moveTo(64.5f, 81.2f)
                cubicTo(64.5f, 89.2f, 71.5f, 89.2f, 71.5f, 81.2f)
                close()
            }
            drawPath(blep, CatPalette.tongue)
            drawPath(blep, CatPalette.outline, style = Stroke(width = 1.7f, join = StrokeJoin.Round))
            drawLine(
                color = CatPalette.outline.copy(alpha = 0.45f),
                start = Offset(68f, 82.5f),
                end = Offset(68f, 85.8f),
                strokeWidth = 1.1f,
                cap = StrokeCap.Round,
            )
            drawOmegaMouth(eyeStroke, yOffset = -0.5f)
        }

        CatVariant.ConnectedPeek -> {
            drawCheekBlush(alpha = 0.34f)
            if (blinking) {
                drawBlinkArcs(eyeStroke)
            } else {
                val peekX = if (reduced) 0f else sin(phase * tau) * 2.0f
                drawGlassEye(47f, 64.5f, gazeX = peekX, gazeY = -0.5f)
                drawGlassEye(89f, 64.5f, gazeX = peekX, gazeY = -0.5f)
            }
            drawOmegaMouth(eyeStroke, yOffset = -0.5f)
        }

        CatVariant.ErrorSqueeze -> {
            val leftEye = Path().apply {
                moveTo(37f, 59f)
                lineTo(49f, 65f)
                lineTo(37f, 71f)
            }
            val rightEye = Path().apply {
                moveTo(99f, 59f)
                lineTo(87f, 65f)
                lineTo(99f, 71f)
            }
            drawPath(leftEye, CatPalette.outline, style = eyeStroke)
            drawPath(rightEye, CatPalette.outline, style = eyeStroke)
            drawFrown(eyeStroke)
        }

        CatVariant.ErrorDizzy -> {
            val spin = if (reduced) 0f else subPhase * 360f
            drawSpiralEye(47f, 65f, spin, eyeStroke)
            drawSpiralEye(89f, 65f, -spin, eyeStroke)
            // Wavy dizzy mouth
            val wavy = Path().apply {
                moveTo(61f, 82.5f)
                quadraticTo(64.5f, 79.5f, 68f, 82.5f)
                quadraticTo(71.5f, 85.5f, 75f, 82.5f)
            }
            drawPath(wavy, CatPalette.outline, style = eyeStroke)
        }

        CatVariant.ErrorPout -> {
            drawCheekBlush(alpha = 0.52f, radiusX = 8.5f, radiusY = 5.5f)
            // Watery big eyes + sad upturned brows
            drawGlassEye(47f, 66f, radius = 11.2f)
            drawGlassEye(89f, 66f, radius = 11.2f)
            // Tiny watery rim
            drawArc(
                color = CatPalette.tearBlue.copy(alpha = 0.85f),
                startAngle = 20f,
                sweepAngle = 140f,
                useCenter = false,
                topLeft = Offset(36.5f, 66f),
                size = Size(21f, 11f),
                style = Stroke(width = 2.2f, cap = StrokeCap.Round),
            )
            drawArc(
                color = CatPalette.tearBlue.copy(alpha = 0.85f),
                startAngle = 20f,
                sweepAngle = 140f,
                useCenter = false,
                topLeft = Offset(78.5f, 66f),
                size = Size(21f, 11f),
                style = Stroke(width = 2.2f, cap = StrokeCap.Round),
            )
            // Sad brows
            drawLine(CatPalette.outline, Offset(36f, 54f), Offset(46f, 50.5f), strokeWidth = 2.1f, cap = StrokeCap.Round)
            drawLine(CatPalette.outline, Offset(100f, 54f), Offset(90f, 50.5f), strokeWidth = 2.1f, cap = StrokeCap.Round)
            drawFrown(eyeStroke)
        }
    }
}

private fun DrawScope.drawSleepingArcs(stroke: Stroke, yOffset: Float = 0f) {
    drawArc(
        color = CatPalette.outline,
        startAngle = 20f,
        sweepAngle = 140f,
        useCenter = false,
        topLeft = Offset(34f, 58f + yOffset),
        size = Size(26f, 18f),
        style = stroke,
    )
    drawArc(
        color = CatPalette.outline,
        startAngle = 20f,
        sweepAngle = 140f,
        useCenter = false,
        topLeft = Offset(76f, 58f + yOffset),
        size = Size(26f, 18f),
        style = stroke,
    )
}

private fun DrawScope.drawBlinkArcs(stroke: Stroke) {
    drawArc(
        color = CatPalette.outline,
        startAngle = 20f,
        sweepAngle = 140f,
        useCenter = false,
        topLeft = Offset(33f, 59f),
        size = Size(28f, 17f),
        style = stroke,
    )
    drawArc(
        color = CatPalette.outline,
        startAngle = 20f,
        sweepAngle = 140f,
        useCenter = false,
        topLeft = Offset(75f, 59f),
        size = Size(28f, 17f),
        style = stroke,
    )
}

private fun DrawScope.drawHappyCrescentEyes(stroke: Stroke, lift: Float = 0f) {
    drawArc(
        color = CatPalette.outline,
        startAngle = 200f,
        sweepAngle = 140f,
        useCenter = false,
        topLeft = Offset(35f, 57f - lift),
        size = Size(24f, 16f),
        style = stroke,
    )
    drawArc(
        color = CatPalette.outline,
        startAngle = 200f,
        sweepAngle = 140f,
        useCenter = false,
        topLeft = Offset(77f, 57f - lift),
        size = Size(24f, 16f),
        style = stroke,
    )
}

private fun DrawScope.drawSquintArc(cx: Float, cy: Float, stroke: Stroke, leftSide: Boolean) {
    val dir = if (leftSide) 1f else -1f
    val path = Path().apply {
        moveTo(cx - 8f * dir, cy - 4f)
        quadraticTo(cx + 2f * dir, cy, cx - 8f * dir, cy + 4f)
    }
    drawPath(path, CatPalette.outline, style = stroke)
}

private fun DrawScope.drawHalfLiddedEye(
    cx: Float,
    cy: Float,
    gazeX: Float,
    gazeY: Float,
    stroke: Stroke,
) {
    val r = 9.5f
    val clip = Path().apply {
        addRect(Rect(Offset(cx - r - 2f, cy - 1.5f), Size((r + 2f) * 2f, r + 4f)))
    }
    clipPath(clip) {
        drawCircle(CatPalette.pupil, radius = r, center = Offset(cx + gazeX * 0.6f, cy + gazeY))
        drawCircle(CatPalette.eyeBlue.copy(alpha = 0.65f), radius = 3.8f, center = Offset(cx + gazeX * 0.6f, cy + 5.6f))
        drawCircle(Color.White, radius = 2.3f, center = Offset(cx - 2.6f + gazeX * 0.5f, cy + 0.8f))
    }
    // Lazy upper eyelid line
    drawLine(
        color = CatPalette.outline,
        start = Offset(cx - r - 1.5f, cy - 1.5f),
        end = Offset(cx + r + 1.5f, cy - 1.5f),
        strokeWidth = stroke.width,
        cap = StrokeCap.Round,
    )
}

private fun DrawScope.drawSearchingEye(cx: Float, cy: Float, lookX: Float, lookY: Float) {
    drawCircle(CatPalette.pupil, radius = 9.2f, center = Offset(cx + lookX * 0.5f, cy + lookY * 0.5f))
    drawCircle(CatPalette.eyeBlue.copy(alpha = 0.45f), radius = 3.5f, center = Offset(cx + lookX * 0.5f, cy + 5.2f + lookY * 0.4f))
    drawCircle(Color.White, radius = 3.0f, center = Offset(cx + 3f + lookX * 0.65f, cy - 3.5f + lookY * 0.65f))
    drawCircle(Color.White.copy(alpha = 0.85f), radius = 1.3f, center = Offset(cx - 3.2f + lookX * 0.5f, cy + 2.2f + lookY * 0.5f))
}

private fun DrawScope.drawGlassEye(
    cx: Float,
    cy: Float,
    radius: Float = 13.2f,
    gazeX: Float = 0f,
    gazeY: Float = 0f,
) {
    val eyePath = Path().apply {
        addOval(Rect(Offset(cx - radius, cy - radius), Size(radius * 2, radius * 2)))
    }
    drawCircle(CatPalette.eyeBlue, radius = radius, center = Offset(cx, cy))
    clipPath(eyePath) {
        drawCircle(CatPalette.pupil, radius = radius, center = Offset(cx + gazeX, cy - 2.6f + gazeY))
    }
    drawCircle(CatPalette.eyeBlue.copy(alpha = 0.55f), radius = radius * 0.39f, center = Offset(cx, cy + radius * 0.56f))
    drawCircle(Color.White, radius = radius * 0.31f, center = Offset(cx - radius * 0.32f + gazeX * 0.4f, cy - radius * 0.41f + gazeY * 0.4f))
    drawCircle(Color.White.copy(alpha = 0.9f), radius = radius * 0.13f, center = Offset(cx - radius * 0.52f + gazeX * 0.3f, cy + radius * 0.11f + gazeY * 0.3f))
}

private fun DrawScope.drawStarryGlassEye(cx: Float, cy: Float, spinDeg: Float, accent: Color) {
    drawGlassEye(cx, cy)
    withTransform({
        rotate(spinDeg, pivot = Offset(cx + 3.2f, cy - 2.2f))
    }) {
        drawFourPointStar(
            center = Offset(cx + 3.2f, cy - 2.2f),
            outerRadius = 4.4f,
            color = CatPalette.sparkleGold,
        )
    }
    drawCircle(accent.copy(alpha = 0.35f), radius = 2.0f, center = Offset(cx + 4.5f, cy + 4.2f))
}

private fun DrawScope.drawSpiralEye(cx: Float, cy: Float, spinDeg: Float, stroke: Stroke) {
    withTransform({
        rotate(spinDeg, pivot = Offset(cx, cy))
    }) {
        val spiral = Path()
        val turns = 2.35f
        val steps = 36
        for (i in 0..steps) {
            val t = i / steps.toFloat()
            val angle = t * turns * 2f * PI.toFloat()
            val r = 1.4f + t * 9.0f
            val x = cx + cos(angle) * r
            val y = cy + sin(angle) * r
            if (i == 0) spiral.moveTo(x, y) else spiral.lineTo(x, y)
        }
        drawPath(spiral, CatPalette.outline, style = Stroke(width = 2.1f, cap = StrokeCap.Round))
    }
}

private fun DrawScope.drawGentleSmile(stroke: Stroke) {
    val mouth = Path().apply {
        moveTo(63f, 82f)
        quadraticTo(68f, 84.5f, 73f, 82f)
    }
    drawPath(mouth, CatPalette.outline, style = stroke)
}

private fun DrawScope.drawOmegaMouth(stroke: Stroke, yOffset: Float = 0f) {
    val mouth = Path().apply {
        moveTo(61.5f, 80.5f + yOffset)
        quadraticTo(64.7f, 84.5f + yOffset, 68f, 80.5f + yOffset)
        quadraticTo(71.3f, 84.5f + yOffset, 74.5f, 80.5f + yOffset)
    }
    drawPath(mouth, CatPalette.outline, style = stroke)
}

private fun DrawScope.drawOpenHappyMouth(stroke: Stroke) {
    val open = Path().apply {
        moveTo(63.2f, 81.2f)
        quadraticTo(68f, 88.2f, 72.8f, 81.2f)
        close()
    }
    drawPath(open, CatPalette.tongue)
    drawPath(open, CatPalette.outline, style = Stroke(width = 1.8f, join = StrokeJoin.Round))
    drawOmegaMouth(stroke, yOffset = -0.3f)
}

private fun DrawScope.drawFrown(stroke: Stroke) {
    val mouth = Path().apply {
        moveTo(63f, 84f)
        quadraticTo(68f, 79.5f, 73f, 84f)
    }
    drawPath(mouth, CatPalette.outline, style = stroke)
}

private fun DrawScope.drawCheekBlush(
    alpha: Float,
    radiusX: Float = 7.0f,
    radiusY: Float = 4.2f,
) {
    drawOval(
        color = CatPalette.blush.copy(alpha = alpha),
        topLeft = Offset(33f - radiusX, 76f - radiusY),
        size = Size(radiusX * 2f, radiusY * 2f),
    )
    drawOval(
        color = CatPalette.blush.copy(alpha = alpha),
        topLeft = Offset(103f - radiusX, 76f - radiusY),
        size = Size(radiusX * 2f, radiusY * 2f),
    )
}

private fun DrawScope.drawAntenna(
    state: LinkState,
    variant: CatVariant,
    extension: Float,
    accent: Color,
    pulse: Float,
    subPhase: Float,
    reduced: Boolean,
) {
    val lit = state == LinkState.Connected
    val swayX = if (reduced || state == LinkState.Error) 0f else sin(subPhase * 2f * PI.toFloat()) * 1.4f
    val tipX: Float
    val tipY: Float
    if (state == LinkState.Error) {
        tipX = 77f
        tipY = 26f
    } else {
        tipX = 68f + swayX
        tipY = 33f - 21f * extension
    }

    val path = Path().apply {
        moveTo(68f, 33f)
        if (state == LinkState.Error) {
            quadraticTo(76f, 30f, tipX, tipY)
        } else {
            quadraticTo(68f + swayX * 0.35f, (33f + tipY) / 2f - 1.5f, tipX, tipY)
        }
    }
    drawPath(
        path,
        if (lit) accent else CatPalette.outline.copy(alpha = 0.85f),
        style = Stroke(width = 2.4f, cap = StrokeCap.Round),
    )

    // Expanding radar rings during ConnectingRadar
    if (variant == CatVariant.ConnectingRadar && !reduced) {
        for (i in 0..1) {
            val t = (subPhase + i * 0.5f) % 1f
            val r = 4.5f + t * 14f
            val alpha = (1f - t) * 0.55f
            drawCircle(
                color = accent.copy(alpha = alpha),
                radius = r,
                center = Offset(tipX, tipY),
                style = Stroke(width = 1.4f),
            )
        }
    }

    if (lit) {
        drawCircle(accent.copy(alpha = 0.16f + 0.16f * pulse), radius = 9.5f, center = Offset(tipX, tipY))
        drawCircle(accent, radius = 3.8f, center = Offset(tipX, tipY))
        drawCircle(Color.White.copy(alpha = 0.85f), radius = 1.3f, center = Offset(tipX - 1f, tipY - 1.2f))
        val ray = 5.2f
        listOf(-0.75f, 0.75f).forEach { dx ->
            drawLine(
                color = accent.copy(alpha = 0.75f),
                start = Offset(tipX + dx * (ray + 1.5f), tipY - 2.4f),
                end = Offset(tipX + dx * (ray + 3.4f), tipY - 4.6f),
                strokeWidth = 1.6f,
                cap = StrokeCap.Round,
            )
        }
        // Extra orbiting signal dots for ConnectedStarry
        if (variant == CatVariant.ConnectedStarry && !reduced) {
            val angle = subPhase * 2f * PI.toFloat()
            listOf(angle, angle + PI.toFloat()).forEach { a ->
                drawCircle(
                    color = CatPalette.sparkleGold.copy(alpha = 0.9f),
                    radius = 1.6f,
                    center = Offset(tipX + cos(a) * 10.5f, tipY + sin(a) * 4.2f),
                )
            }
        }
    } else {
        val tipFill = when {
            state == LinkState.Connecting -> accent.copy(alpha = 0.35f + 0.55f * (if (reduced) 0.6f else abs(sin(subPhase * PI.toFloat()))))
            else -> CatPalette.face
        }
        drawCircle(tipFill, radius = 3.4f, center = Offset(tipX, tipY))
        drawCircle(CatPalette.outline.copy(alpha = 0.8f), radius = 3.4f, center = Offset(tipX, tipY), style = Stroke(width = 1.6f))
    }
}

private fun DrawScope.drawWhiskers(perk: Boolean, fastWave: Float, reduced: Boolean) {
    val c = CatPalette.outline.copy(alpha = 0.8f)
    val lift = if (perk) -1.8f else 0f
    val twitch = if (perk && !reduced) fastWave * 1.1f else 0f
    drawLine(c, Offset(31f, 73f), Offset(14f, 70f + lift + twitch), strokeWidth = 1.4f, cap = StrokeCap.Round)
    drawLine(c, Offset(31f, 79f), Offset(15f, 83f + lift - twitch * 0.5f), strokeWidth = 1.4f, cap = StrokeCap.Round)
    drawLine(c, Offset(105f, 73f), Offset(122f, 70f + lift - twitch), strokeWidth = 1.4f, cap = StrokeCap.Round)
    drawLine(c, Offset(105f, 79f), Offset(121f, 83f + lift + twitch * 0.5f), strokeWidth = 1.4f, cap = StrokeCap.Round)
}

private fun DrawScope.drawTail(slowWave: Float, happy: Boolean) {
    val sway = slowWave * (if (happy) 6.5f else 3.5f)
    val tail = Path().apply {
        moveTo(28f, 94f)
        cubicTo(
            12f, 96f,
            8f + sway * 0.4f, 80f,
            14f + sway, 68f,
        )
    }
    drawPath(tail, CatPalette.outline, style = Stroke(width = 9.2f, cap = StrokeCap.Round))
    drawPath(tail, CatPalette.earOuter, style = Stroke(width = 5.6f, cap = StrokeCap.Round))
}

private fun DrawScope.drawTuckedPaws() {
    listOf(42f, 76f).forEach { leftX ->
        drawRoundRect(
            color = CatPalette.earOuter,
            topLeft = Offset(leftX, 95f),
            size = Size(18f, 12f),
            cornerRadius = CornerRadius(7f, 7f),
        )
        drawRoundRect(
            color = CatPalette.outline,
            topLeft = Offset(leftX, 95f),
            size = Size(18f, 12f),
            cornerRadius = CornerRadius(7f, 7f),
            style = Stroke(width = 2.0f),
        )
        // Little toe divider lines
        drawLine(CatPalette.outline, Offset(leftX + 6f, 102.5f), Offset(leftX + 6f, 106.5f), strokeWidth = 1.3f, cap = StrokeCap.Round)
        drawLine(CatPalette.outline, Offset(leftX + 12f, 102.5f), Offset(leftX + 12f, 106.5f), strokeWidth = 1.3f, cap = StrokeCap.Round)
    }
}

private fun DrawScope.drawYawnPaws(yawnAmount: Float) {
    val lift = yawnAmount * 6.5f
    listOf(34f to -14f, 102f to 14f).forEach { (cx, rot) ->
        withTransform({
            translate(0f, -lift)
            rotate(rot, pivot = Offset(cx, 98f))
        }) {
            drawOval(
                color = CatPalette.earOuter,
                topLeft = Offset(cx - 7.5f, 91f),
                size = Size(15f, 11f),
            )
            drawOval(
                color = CatPalette.outline,
                topLeft = Offset(cx - 7.5f, 91f),
                size = Size(15f, 11f),
                style = Stroke(width = 1.9f),
            )
        }
    }
}

private fun DrawScope.drawListenPaw(fastWave: Float) {
    val bob = fastWave * 1.4f
    withTransform({
        translate(0f, bob)
        rotate(-18f, pivot = Offset(108f, 94f))
    }) {
        drawRoundRect(
            color = CatPalette.earOuter,
            topLeft = Offset(101f, 80f),
            size = Size(14f, 19f),
            cornerRadius = CornerRadius(7f, 7f),
        )
        drawRoundRect(
            color = CatPalette.outline,
            topLeft = Offset(101f, 80f),
            size = Size(14f, 19f),
            cornerRadius = CornerRadius(7f, 7f),
            style = Stroke(width = 2.0f),
        )
        drawOval(CatPalette.blush.copy(alpha = 0.85f), Offset(105.2f, 87.5f), Size(5.6f, 4.4f))
    }
}

private fun DrawScope.drawWavingPaw(fastWave: Float, accent: Color) {
    val waveDeg = fastWave * 18f
    withTransform({
        rotate(16f + waveDeg, pivot = Offset(112f, 96f))
    }) {
        drawRoundRect(
            color = CatPalette.earOuter,
            topLeft = Offset(105f, 71f),
            size = Size(15f, 24f),
            cornerRadius = CornerRadius(7.5f, 7.5f),
        )
        drawRoundRect(
            color = CatPalette.outline,
            topLeft = Offset(105f, 71f),
            size = Size(15f, 24f),
            cornerRadius = CornerRadius(7.5f, 7.5f),
            style = Stroke(width = 2.0f),
        )
        // Cute pink paw pad + 3 toe beans
        drawOval(CatPalette.blush, Offset(109.2f, 81f), Size(6.6f, 5.2f))
        drawCircle(CatPalette.blush, radius = 1.5f, center = Offset(109f, 77.5f))
        drawCircle(CatPalette.blush, radius = 1.5f, center = Offset(112.5f, 76.2f))
        drawCircle(CatPalette.blush, radius = 1.5f, center = Offset(116f, 77.5f))
    }
    // Motion accent arcs beside the waving paw
    drawArc(
        color = accent.copy(alpha = 0.65f),
        startAngle = -55f,
        sweepAngle = 55f,
        useCenter = false,
        topLeft = Offset(116f, 62f),
        size = Size(14f, 16f),
        style = Stroke(width = 1.6f, cap = StrokeCap.Round),
    )
}

private fun DrawScope.drawSunglasses(subPhase: Float, reduced: Boolean) {
    val lensColor = Color(0xFF231D2B)
    val frameColor = CatPalette.outline
    // Bridge
    drawLine(frameColor, Offset(60f, 62.5f), Offset(76f, 62.5f), strokeWidth = 2.4f, cap = StrokeCap.Round)
    // Temples
    drawLine(frameColor, Offset(24f, 60f), Offset(32f, 62f), strokeWidth = 2.2f, cap = StrokeCap.Round)
    drawLine(frameColor, Offset(104f, 62f), Offset(112f, 60f), strokeWidth = 2.2f, cap = StrokeCap.Round)

    val sweep = if (reduced) 0.35f else subPhase
    listOf(31f, 75f).forEach { lx ->
        val lensPath = Path().apply {
            addRoundRect(
                androidx.compose.ui.geometry.RoundRect(
                    left = lx,
                    top = 54.5f,
                    right = lx + 30f,
                    bottom = 75.5f,
                    topLeftCornerRadius = CornerRadius(6f, 6f),
                    topRightCornerRadius = CornerRadius(6f, 6f),
                    bottomLeftCornerRadius = CornerRadius(12f, 12f),
                    bottomRightCornerRadius = CornerRadius(12f, 12f),
                ),
            )
        }
        drawPath(lensPath, lensColor)
        clipPath(lensPath) {
            val sx = lx - 8f + sweep * 46f
            drawLine(
                color = Color.White.copy(alpha = 0.35f),
                start = Offset(sx, 77f),
                end = Offset(sx + 10f, 52f),
                strokeWidth = 4.2f,
            )
            drawLine(
                color = Color.White.copy(alpha = 0.22f),
                start = Offset(sx + 6f, 77f),
                end = Offset(sx + 16f, 52f),
                strokeWidth = 1.8f,
            )
        }
        drawPath(lensPath, frameColor, style = Stroke(width = 2.2f, join = StrokeJoin.Round))
    }
}

private fun DrawScope.drawHeadphones(accent: Color) {
    // Curved headband arching cleanly over the head (antenna stays visible)
    drawArc(
        color = CatPalette.outline,
        startAngle = 192f,
        sweepAngle = 156f,
        useCenter = false,
        topLeft = Offset(17f, 24f),
        size = Size(102f, 88f),
        style = Stroke(width = 5.4f, cap = StrokeCap.Round),
    )
    drawArc(
        color = accent,
        startAngle = 195f,
        sweepAngle = 150f,
        useCenter = false,
        topLeft = Offset(17f, 24f),
        size = Size(102f, 88f),
        style = Stroke(width = 2.6f, cap = StrokeCap.Round),
    )
    // Left and right earcups
    listOf(14f to 20.5f, 111f to 108.5f).forEach { (cupX, cushionX) ->
        drawRoundRect(
            color = CatPalette.outline,
            topLeft = Offset(cushionX, 55f),
            size = Size(7f, 24f),
            cornerRadius = CornerRadius(3.5f, 3.5f),
        )
        drawRoundRect(
            color = accent,
            topLeft = Offset(cupX, 53f),
            size = Size(11f, 28f),
            cornerRadius = CornerRadius(5.5f, 5.5f),
        )
        drawRoundRect(
            color = CatPalette.outline,
            topLeft = Offset(cupX, 53f),
            size = Size(11f, 28f),
            cornerRadius = CornerRadius(5.5f, 5.5f),
            style = Stroke(width = 2.0f),
        )
        // Subtle glossy highlight on earcup
        drawLine(
            color = Color.White.copy(alpha = 0.55f),
            start = Offset(cupX + 3.5f, 58f),
            end = Offset(cupX + 3.5f, 66f),
            strokeWidth = 1.6f,
            cap = StrokeCap.Round,
        )
    }
}

private fun DrawScope.drawPeekPaws(slowWave: Float) {
    val liftL = slowWave * 1.2f
    val liftR = -slowWave * 1.2f
    listOf(Triple(38f, 94f + liftL, -6f), Triple(80f, 94f + liftR, 6f)).forEach { (lx, ty, rot) ->
        withTransform({
            rotate(rot, pivot = Offset(lx + 9f, ty + 8f))
        }) {
            drawRoundRect(
                color = CatPalette.earOuter,
                topLeft = Offset(lx, ty),
                size = Size(18f, 15f),
                cornerRadius = CornerRadius(8f, 8f),
            )
            drawRoundRect(
                color = CatPalette.outline,
                topLeft = Offset(lx, ty),
                size = Size(18f, 15f),
                cornerRadius = CornerRadius(8f, 8f),
                style = Stroke(width = 2.0f),
            )
            // Visible pink toe beans peeking over the edge
            drawOval(CatPalette.blush, Offset(lx + 5.6f, ty + 7.6f), Size(6.8f, 4.6f))
            drawCircle(CatPalette.blush, radius = 1.4f, center = Offset(lx + 5.2f, ty + 5.2f))
            drawCircle(CatPalette.blush, radius = 1.4f, center = Offset(lx + 9.0f, ty + 4.0f))
            drawCircle(CatPalette.blush, radius = 1.4f, center = Offset(lx + 12.8f, ty + 5.2f))
        }
    }
}

private fun DrawScope.drawVariantDecorations(
    variant: CatVariant,
    accent: Color,
    pulse: Float,
    phase: Float,
    subPhase: Float,
    reduced: Boolean,
) {
    when (variant) {
        CatVariant.IdleSleep -> drawSleepZzz(phase, reduced)
        CatVariant.IdleDaydream -> drawDaydreamCloud(pulse, reduced)
        CatVariant.ConnectingListen -> drawSoundWaves(subPhase, accent, reduced)
        CatVariant.ConnectedWink -> drawTwinklingStars(subPhase, accent, reduced)
        CatVariant.ConnectedPurr -> drawFloatingHearts(phase, accent, reduced)
        CatVariant.ConnectedVibe -> drawFloatingMusicNotes(phase, accent, reduced)
        CatVariant.ConnectedPlayful -> drawPlayfulSparkles(subPhase, accent, reduced)
        CatVariant.ErrorSqueeze -> drawSlidingTear(subPhase, reduced)
        CatVariant.ErrorDizzy -> drawDizzyStars(subPhase, reduced)
        CatVariant.ErrorPout -> drawSweatDrop(subPhase, reduced)
        else -> Unit
    }
}

private fun DrawScope.drawSleepZzz(phase: Float, reduced: Boolean) {
    for (i in 0..2) {
        val t = if (reduced) 0.3f + i * 0.28f else (phase + i * 0.33f) % 1f
        val alpha = if (reduced) 0.65f - i * 0.14f else sin(t * PI.toFloat()).coerceIn(0f, 1f) * 0.85f
        val x = 106f + t * 14f + sin(t * 2f * PI.toFloat()) * 2.2f
        val y = 34f - t * 24f
        val size = 4.2f + i * 1.1f
        val z = Path().apply {
            moveTo(x - size * 0.5f, y - size * 0.5f)
            lineTo(x + size * 0.5f, y - size * 0.5f)
            lineTo(x - size * 0.5f, y + size * 0.5f)
            lineTo(x + size * 0.5f, y + size * 0.5f)
        }
        drawPath(
            z,
            CatPalette.sleepBlue.copy(alpha = alpha),
            style = Stroke(width = 1.6f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

private fun DrawScope.drawDaydreamCloud(pulse: Float, reduced: Boolean) {
    val floatY = if (reduced) 0f else (pulse - 0.5f) * 3.2f
    val c = Color.White.copy(alpha = 0.88f)
    val rim = CatPalette.sleepBlue.copy(alpha = 0.65f)

    // Thought dots
    drawCircle(c, radius = 2.0f, center = Offset(106f, 34f + floatY * 0.4f))
    drawCircle(rim, radius = 2.0f, center = Offset(106f, 34f + floatY * 0.4f), style = Stroke(1.0f))
    drawCircle(c, radius = 2.8f, center = Offset(111f, 28f + floatY * 0.7f))
    drawCircle(rim, radius = 2.8f, center = Offset(111f, 28f + floatY * 0.7f), style = Stroke(1.0f))

    // Mini cloud bubble
    val cy = 17f + floatY
    drawOval(rim.copy(alpha = 0.45f), topLeft = Offset(109.5f, cy - 8.5f), size = Size(24f, 15.5f))
    drawCircle(c, radius = 6.2f, center = Offset(116f, cy))
    drawCircle(c, radius = 7.4f, center = Offset(122f, cy - 1.2f))
    drawCircle(c, radius = 5.5f, center = Offset(127f, cy + 0.5f))
    drawOval(c, topLeft = Offset(112f, cy - 3.5f), size = Size(19f, 9f))

    // Tiny fish icon inside thought cloud
    drawOval(CatPalette.earInner, topLeft = Offset(116.5f, cy - 2.2f), size = Size(7.5f, 4.4f))
    val fin = Path().apply {
        moveTo(123.5f, cy)
        lineTo(127f, cy - 2.3f)
        lineTo(127f, cy + 2.3f)
        close()
    }
    drawPath(fin, CatPalette.earInner)
}

private fun DrawScope.drawSoundWaves(subPhase: Float, accent: Color, reduced: Boolean) {
    for (i in 0..1) {
        val t = if (reduced) 0.45f + i * 0.3f else (subPhase + i * 0.5f) % 1f
        val alpha = if (reduced) 0.65f else (1f - t) * 0.85f
        val r = 6f + t * 10f
        drawArc(
            color = accent.copy(alpha = alpha),
            startAngle = 150f,
            sweepAngle = 65f,
            useCenter = false,
            topLeft = Offset(22f - r, 24f - r),
            size = Size(r * 2f, r * 2f),
            style = Stroke(width = 1.8f, cap = StrokeCap.Round),
        )
    }
}

private fun DrawScope.drawTwinklingStars(subPhase: Float, accent: Color, reduced: Boolean) {
    val s1 = if (reduced) 1f else 0.65f + 0.45f * sin(subPhase * 2f * PI.toFloat())
    val s2 = if (reduced) 0.9f else 0.65f + 0.45f * cos(subPhase * 2f * PI.toFloat())
    drawFourPointStar(Offset(18f, 30f), outerRadius = 5.8f * max(0.35f, s1), color = CatPalette.sparkleGold)
    drawFourPointStar(Offset(118f, 32f), outerRadius = 5.2f * max(0.35f, s2), color = accent)
    drawFourPointStar(Offset(122f, 52f), outerRadius = 3.4f * max(0.35f, s1), color = CatPalette.sparkleGold.copy(alpha = 0.85f))
}

private fun DrawScope.drawFloatingHearts(phase: Float, accent: Color, reduced: Boolean) {
    for (i in 0..2) {
        val t = if (reduced) 0.25f + i * 0.25f else (phase + i * 0.33f) % 1f
        val alpha = if (reduced) 0.88f - i * 0.16f else (0.25f + sin(t * PI.toFloat()).coerceIn(0f, 1f) * 0.75f)
        val x = when (i) {
            0 -> 114f + sin(t * 2f * PI.toFloat()) * 3f
            1 -> 22f - sin(t * 2f * PI.toFloat()) * 2.5f
            else -> 121f - sin(t * 2f * PI.toFloat()) * 2f
        }
        val y = 46f - t * 30f
        drawMiniHeart(
            center = Offset(x, y),
            size = when (i) {
                0 -> 8.2f
                1 -> 6.6f
                else -> 5.4f
            },
            color = accent.copy(alpha = alpha),
        )
    }
}

private fun DrawScope.drawFloatingMusicNotes(phase: Float, accent: Color, reduced: Boolean) {
    for (i in 0..1) {
        val t = if (reduced) 0.35f + i * 0.35f else (phase + i * 0.5f) % 1f
        val alpha = if (reduced) 0.85f else sin(t * PI.toFloat()).coerceIn(0.2f, 1f) * 0.92f
        val x = if (i == 0) 117f + sin(t * 2f * PI.toFloat()) * 3f else 18f - sin(t * 2f * PI.toFloat()) * 2.5f
        val y = 40f - t * 24f
        val c = if (i == 0) accent.copy(alpha = alpha) else CatPalette.sparkleGold.copy(alpha = alpha)
        // Eighth note: tilted oval head + stem + flag
        drawOval(c, topLeft = Offset(x - 3.0f, y - 1.5f), size = Size(5.0f, 3.8f))
        drawLine(c, Offset(x + 1.6f, y), Offset(x + 1.6f, y - 9.5f), strokeWidth = 1.6f, cap = StrokeCap.Round)
        val flag = Path().apply {
            moveTo(x + 1.6f, y - 9.5f)
            quadraticTo(x + 6.5f, y - 8.2f, x + 5.6f, y - 4.5f)
        }
        drawPath(flag, c, style = Stroke(width = 1.6f, cap = StrokeCap.Round))
    }
}

private fun DrawScope.drawPlayfulSparkles(subPhase: Float, accent: Color, reduced: Boolean) {
    val s1 = if (reduced) 1f else 0.7f + 0.35f * sin(subPhase * 2f * PI.toFloat())
    drawFourPointStar(Offset(117f, 34f), outerRadius = 5.4f * s1, color = accent)
    drawCircle(CatPalette.sparkleGold.copy(alpha = 0.85f), radius = 2.0f, center = Offset(21f, 38f))
}

private fun DrawScope.drawSlidingTear(subPhase: Float, reduced: Boolean) {
    val slide = if (reduced) 0f else subPhase * 8f
    val alpha = if (reduced) 1f else (1f - subPhase * 0.55f).coerceIn(0.35f, 1f)
    val tear = Path().apply {
        moveTo(104f, 69f + slide)
        quadraticTo(109f, 77f + slide, 104f, 81f + slide)
        quadraticTo(99f, 77f + slide, 104f, 69f + slide)
        close()
    }
    drawPath(tear, CatPalette.tearBlue.copy(alpha = alpha))
}

private fun DrawScope.drawDizzyStars(subPhase: Float, reduced: Boolean) {
    val baseAngle = if (reduced) 0.3f else subPhase * 2f * PI.toFloat()
    for (i in 0..2) {
        val a = baseAngle + i * (2f * PI.toFloat() / 3f)
        val x = 68f + cos(a) * 26f
        val y = 14f + sin(a) * 5.2f
        val scale = 0.72f + 0.28f * (sin(a) * 0.5f + 0.5f)
        drawFourPointStar(
            center = Offset(x, y),
            outerRadius = 4.6f * scale,
            color = CatPalette.sparkleGold.copy(alpha = 0.65f + 0.35f * scale),
        )
    }
}

private fun DrawScope.drawSweatDrop(subPhase: Float, reduced: Boolean) {
    val drop = if (reduced) 0f else subPhase * 5.5f
    val x = 102f
    val y = 44f + drop
    val path = Path().apply {
        moveTo(x, y)
        quadraticTo(x + 4.2f, y + 6.5f, x, y + 9.5f)
        quadraticTo(x - 4.2f, y + 6.5f, x, y)
        close()
    }
    drawPath(path, CatPalette.tearBlue.copy(alpha = 0.9f))
    drawPath(path, CatPalette.outline.copy(alpha = 0.35f), style = Stroke(width = 0.9f))
}

private fun DrawScope.drawFourPointStar(center: Offset, outerRadius: Float, color: Color) {
    val inner = outerRadius * 0.34f
    val path = Path().apply {
        moveTo(center.x, center.y - outerRadius)
        quadraticTo(center.x + inner * 0.4f, center.y - inner * 0.4f, center.x + outerRadius, center.y)
        quadraticTo(center.x + inner * 0.4f, center.y + inner * 0.4f, center.x, center.y + outerRadius)
        quadraticTo(center.x - inner * 0.4f, center.y + inner * 0.4f, center.x - outerRadius, center.y)
        quadraticTo(center.x - inner * 0.4f, center.y - inner * 0.4f, center.x, center.y - outerRadius)
        close()
    }
    drawPath(path, color)
}

private fun DrawScope.drawMiniHeart(center: Offset, size: Float, color: Color) {
    val s = size * 0.5f
    val path = Path().apply {
        moveTo(center.x, center.y + s * 0.9f)
        cubicTo(
            center.x - s * 1.4f, center.y + s * 0.1f,
            center.x - s * 1.1f, center.y - s * 1.1f,
            center.x, center.y - s * 0.3f,
        )
        cubicTo(
            center.x + s * 1.1f, center.y - s * 1.1f,
            center.x + s * 1.4f, center.y + s * 0.1f,
            center.x, center.y + s * 0.9f,
        )
        close()
    }
    drawPath(path, color)
}
