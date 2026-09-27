package dev.kriscarta.vibe.tinyphone.shell.apps.busyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import kotlin.random.Random

class ShuffleTest {

    @Test
    fun everyItemComesUpOncePerRound() {
        val items = (1..12).toList()
        val s = Shuffle(items, Random(7))
        repeat(5) {
            assertEquals(items.toSet(), List(12) { s.next() }.toSet())
        }
    }

    @Test
    fun neverTheSameTwiceInARowAcrossRounds() {
        for (seed in 0 until 200) {
            val s = Shuffle(listOf("a", "b", "c"), Random(seed))
            var last = s.next()
            repeat(30) {
                val n = s.next()
                assertNotEquals("seed $seed", last, n)
                last = n
            }
        }
    }
}
