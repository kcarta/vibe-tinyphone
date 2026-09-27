package dev.kriscarta.vibe.tinyphone.shell.apps.camera

import dev.kriscarta.vibe.tinyphone.shell.apps.camera.PreviewSizing.Dims
import org.junit.Assert.assertEquals
import org.junit.Test

/** Preview sizing (SPEC §3) for the reference phone: a 1080×1920 portrait view. */
class PreviewSizingTest {

    private val sizes = listOf(
        Dims(4032, 3024), Dims(1920, 1080), Dims(1440, 1080), Dims(1280, 720),
        Dims(960, 720), Dims(640, 480), Dims(320, 240),
    )

    @Test
    fun aSidewaysSensorShowsUpright() {
        assertEquals(Dims(1080, 1920), PreviewSizing.upright(Dims(1920, 1080), 90))
        assertEquals(Dims(1080, 1920), PreviewSizing.upright(Dims(1920, 1080), 270))
        assertEquals(Dims(1920, 1080), PreviewSizing.upright(Dims(1920, 1080), 0))
    }

    @Test
    fun picksTheMatchingShapeThatCoversTheView() {
        assertEquals(Dims(1920, 1080), PreviewSizing.choose(sizes, 1080, 1920, 90))
    }

    @Test
    fun skipsSizesTooBigForOldHardware() {
        val big = listOf(Dims(4032, 3024), Dims(3840, 2160), Dims(1920, 1080))
        assertEquals(Dims(1920, 1080), PreviewSizing.choose(big, 1080, 1920, 90))
    }

    @Test
    fun prefersTheSmallestOfEqualShapes() {
        // A small view doesn't need 1080p: 1280×720 covers it with the same shape.
        assertEquals(Dims(1280, 720), PreviewSizing.choose(sizes, 540, 960, 90))
    }

    @Test
    fun fallsBackWhenNothingCovers() {
        val tiny = listOf(Dims(320, 240), Dims(640, 480), Dims(176, 144))
        assertEquals(Dims(640, 480), PreviewSizing.choose(tiny, 1080, 1920, 90))
    }

    @Test
    fun onlyOversizeOffered() {
        assertEquals(Dims(4032, 3024), PreviewSizing.choose(listOf(Dims(4032, 3024)), 1080, 1920, 90))
    }

    @Test
    fun cropScaleFillsWithoutSquashing() {
        // A 3:4 picture in a 9:16 view: widen it until the height fills.
        val s = PreviewSizing.cropScale(1080, 1920, Dims(1080, 1440))
        assertEquals(1f, s.y, 1e-4f)
        assertEquals((1080f / 1440f) / (1080f / 1920f), s.x, 1e-4f)
        // The on-screen shape then matches the picture's.
        assertEquals(1080f / 1440f, 1080f * s.x / (1920f * s.y), 1e-4f)
    }

    @Test
    fun aTallerPictureStretchesVertically() {
        val s = PreviewSizing.cropScale(1080, 1920, Dims(900, 1920))
        assertEquals(1f, s.x, 1e-4f)
        assertEquals((1080f / 1920f) / (900f / 1920f), s.y, 1e-4f)
    }

    @Test
    fun aMatchingPictureIsUntouched() {
        val s = PreviewSizing.cropScale(1080, 1920, Dims(1080, 1920))
        assertEquals(1f, s.x, 1e-4f)
        assertEquals(1f, s.y, 1e-4f)
    }
}
