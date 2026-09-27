package dev.kriscarta.vibe.tinyphone.shell.apps.keyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Hygiene of the generated roster (SPEC §1). The exclude list is read straight from
 * `tools/gen-emoji-roster`, so the script stays its only home.
 */
class EmojiRosterTest {

    private val all = EmojiRoster.CATEGORIES.flatMap { it.emoji }

    @Test
    fun isWide() {
        assertEquals(8, EmojiRoster.CATEGORIES.size)
        assertTrue("only ${all.size} emoji", all.size >= 900)
    }

    @Test
    fun hasTheFavourites() {
        for (e in listOf("🌙", "🌛", "🌜", "🌝", "🌚", "⭐", "🌈", "🐟", "🌊", "🤖", "🌳", "☔", "🌰")) {
            assertTrue(e, e in all)
        }
    }

    @Test
    fun hasNoDuplicates() {
        assertEquals(all.size, all.toSet().size)
    }

    @Test
    fun eachEntryIsOneCodePointPlusAnOptionalVs16() {
        for (e in all + EmojiRoster.CATEGORIES.map { it.icon }) {
            val cps = e.codePoints().toArray()
            assertTrue(e, cps.size == 1 || (cps.size == 2 && cps[1] == 0xFE0F))
        }
    }

    @Test
    fun hasNoZwjSkinTonesOrFlags() {
        for (e in all) {
            for (cp in e.codePoints().toArray()) {
                assertFalse("ZWJ in $e", cp == 0x200D)
                assertFalse("skin tone in $e", cp in 0x1F3FB..0x1F3FF)
                assertFalse("regional indicator in $e", cp in 0x1F1E6..0x1F1FF)
            }
        }
    }

    @Test
    fun hasNothingOnTheExcludeList() {
        val script = File("../tools/gen-emoji-roster").readText()
        val block = script.substringAfter("EXCLUDE = {").substringBefore("\n}")
        val excluded = Regex("\"([^\"]+)\"").findAll(block).map { it.groupValues[1] }.toList()
        assertTrue("exclude list not found", excluded.size >= 10)
        for (e in excluded) assertFalse(e, e in all)
    }
}
