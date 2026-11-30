package app.timiao.et.ui.components

import app.timiao.et.core.LinkState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class CatMascotVariantTest {

    @Test
    fun everyLinkStateHasMultipleVariants() {
        LinkState.entries.forEach { state ->
            val variants = variantsFor(state)
            assertTrue(
                "Expected at least 3 variants for $state, found ${variants.size}",
                variants.size >= 3,
            )
            assertTrue(variants.all { it.state == state })
        }
    }

    @Test
    fun allDeclaredVariantsAreReachable() {
        val grouped = LinkState.entries.flatMap { variantsFor(it) }.toSet()
        assertEquals(CatVariant.entries.toSet(), grouped)
    }

    @Test
    fun defaultVariantBelongsToState() {
        LinkState.entries.forEach { state ->
            val fallback = defaultVariant(state)
            assertEquals(state, fallback.state)
            assertTrue(fallback in variantsFor(state))
        }
    }

    @Test
    fun nextRandomVariantAvoidsImmediateRepeatAndStaysInState() {
        val random = Random(42)
        LinkState.entries.forEach { state ->
            var current: CatVariant? = null
            val seen = mutableSetOf<CatVariant>()
            repeat(60) {
                val next = nextRandomVariant(state, current, random)
                assertEquals(state, next.state)
                if (current != null) {
                    assertNotEquals("Variant should not repeat consecutively for $state", current, next)
                }
                seen += next
                current = next
            }
            assertEquals(
                "All variants for $state should be reachable over random draws",
                variantsFor(state).toSet(),
                seen,
            )
        }
    }

    @Test
    fun nextRandomVariantHandlesCrossStateCurrentSafely() {
        val random = Random(7)
        val next = nextRandomVariant(LinkState.Connected, CatVariant.IdleSleep, random)
        assertEquals(LinkState.Connected, next.state)
    }

    @Test
    fun holdDurationRangesArePositiveAndValid() {
        LinkState.entries.forEach { state ->
            val range = variantHoldRangeMillis(state)
            assertTrue(range.first >= 1_000L)
            assertTrue(range.last > range.first)
        }
    }
}
