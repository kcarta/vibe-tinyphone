package dev.kriscarta.vibe.tinyphone.shell.apps.camera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoAlbumTest {

    @Test
    fun namesSortInTimeOrder() {
        val a = PhotoAlbum.nameFor(999L, emptyList())
        val b = PhotoAlbum.nameFor(1_000L, emptyList())
        val c = PhotoAlbum.nameFor(1_758_000_000_000L, emptyList())
        assertEquals(listOf(a, b, c), listOf(c, a, b).sorted())
        assertTrue(PhotoAlbum.isPhoto(c))
    }

    @Test
    fun sameMillisecondGetsACounter() {
        val first = PhotoAlbum.nameFor(5L, emptyList())
        val second = PhotoAlbum.nameFor(5L, listOf(first))
        val third = PhotoAlbum.nameFor(5L, listOf(first, second))
        assertEquals(3, setOf(first, second, third).size)
        assertEquals(listOf(first, second, third), listOf(third, first, second).sorted())
    }

    @Test
    fun onlyAlbumFilesCount() {
        assertFalse(PhotoAlbum.isPhoto("IMG_0000000000005_00.jpg.tmp"))
        assertFalse(PhotoAlbum.isPhoto("notes.txt"))
        assertFalse(PhotoAlbum.isPhoto("IMG_5_00.jpg"))
    }

    @Test
    fun newestFirst() {
        val names = (1L..5L).map { PhotoAlbum.nameFor(it, emptyList()) }
        assertEquals(names.reversed(), PhotoAlbum.newestFirst(names.shuffled() + "junk.tmp"))
    }

    @Test
    fun theCapKeepsTheNewest() {
        val names = (1L..65L).map { PhotoAlbum.nameFor(it * 1000, emptyList()) }
        val drop = PhotoAlbum.overCap(names.shuffled())
        assertEquals(names.take(5), drop)
        assertEquals(emptyList<String>(), PhotoAlbum.overCap(names.take(60)))
    }

    @Test
    fun theCapIsSixty() {
        assertEquals(60, PhotoAlbum.CAP)
    }

    @Test
    fun sampleSizeKeepsAtLeastTheRequestedSize() {
        assertEquals(1, PhotoAlbum.sampleSize(1080, 1920, 1080, 1700))
        assertEquals(2, PhotoAlbum.sampleSize(2160, 3840, 1080, 1700))
        assertEquals(16, PhotoAlbum.sampleSize(1080, 1920, 60, 60))
    }

    @Test
    fun saveGateAllowsOneSavePerInterval() {
        val g = SaveGate(400L)
        assertTrue(g.tryAcquire(1000L))
        assertFalse(g.tryAcquire(1100L))
        assertFalse(g.tryAcquire(1399L))
        assertTrue(g.tryAcquire(1400L))
        // Mashing for 10 s saves at most 25 photos.
        val m = SaveGate(400L)
        val saved = (0 until 200).count { m.tryAcquire(it * 50L) }
        assertEquals(25, saved)
    }
}
