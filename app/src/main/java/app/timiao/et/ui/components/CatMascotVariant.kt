package app.timiao.et.ui.components

import app.timiao.et.core.LinkState
import kotlin.random.Random

/**
 * Expressive animated forms for the 缇喵 mascot, grouped by [LinkState].
 *
 * Each state exposes multiple variants so the mascot can randomly cycle
 * through poses and micro-animations while keeping the Siamese palette and
 * antenna connection metaphor consistent.
 */
enum class CatVariant(val state: LinkState) {
    // Idle (not connected)
    IdleSleep(LinkState.Idle),
    IdleLoaf(LinkState.Idle),
    IdleYawn(LinkState.Idle),
    IdleDaydream(LinkState.Idle),

    // Connecting
    ConnectingRadar(LinkState.Connecting),
    ConnectingListen(LinkState.Connecting),
    ConnectingBounce(LinkState.Connecting),

    // Connected
    ConnectedHappy(LinkState.Connected),
    ConnectedWave(LinkState.Connected),
    ConnectedWink(LinkState.Connected),
    ConnectedPurr(LinkState.Connected),
    ConnectedStarry(LinkState.Connected),
    ConnectedVibe(LinkState.Connected),
    ConnectedCool(LinkState.Connected),
    ConnectedPlayful(LinkState.Connected),
    ConnectedPeek(LinkState.Connected),

    // Error
    ErrorSqueeze(LinkState.Error),
    ErrorDizzy(LinkState.Error),
    ErrorPout(LinkState.Error),
}

fun variantsFor(state: LinkState): List<CatVariant> = when (state) {
    LinkState.Idle -> listOf(
        CatVariant.IdleSleep,
        CatVariant.IdleLoaf,
        CatVariant.IdleYawn,
        CatVariant.IdleDaydream,
    )
    LinkState.Connecting -> listOf(
        CatVariant.ConnectingRadar,
        CatVariant.ConnectingListen,
        CatVariant.ConnectingBounce,
    )
    LinkState.Connected -> listOf(
        CatVariant.ConnectedHappy,
        CatVariant.ConnectedWave,
        CatVariant.ConnectedWink,
        CatVariant.ConnectedPurr,
        CatVariant.ConnectedStarry,
        CatVariant.ConnectedVibe,
        CatVariant.ConnectedCool,
        CatVariant.ConnectedPlayful,
        CatVariant.ConnectedPeek,
    )
    LinkState.Error -> listOf(
        CatVariant.ErrorSqueeze,
        CatVariant.ErrorDizzy,
        CatVariant.ErrorPout,
    )
}

fun defaultVariant(state: LinkState): CatVariant = when (state) {
    LinkState.Idle -> CatVariant.IdleSleep
    LinkState.Connecting -> CatVariant.ConnectingRadar
    LinkState.Connected -> CatVariant.ConnectedHappy
    LinkState.Error -> CatVariant.ErrorSqueeze
}

/**
 * Picks a random [CatVariant] for [state], avoiding [current] when more than
 * one variant exists for that state.
 */
fun nextRandomVariant(
    state: LinkState,
    current: CatVariant?,
    random: Random = Random.Default,
): CatVariant {
    val pool = variantsFor(state)
    if (pool.size <= 1) return pool.first()
    val candidates = if (current != null && current.state == state) {
        pool.filter { it != current }
    } else {
        pool
    }
    return candidates[random.nextInt(candidates.size)]
}

/**
 * Randomized dwell duration range (in milliseconds) before switching to
 * another form within [state].
 */
fun variantHoldRangeMillis(state: LinkState): LongRange = when (state) {
    LinkState.Connecting -> 3_200L..5_200L
    LinkState.Idle -> 5_800L..9_200L
    LinkState.Connected -> 5_500L..8_800L
    LinkState.Error -> 4_800L..7_600L
}
