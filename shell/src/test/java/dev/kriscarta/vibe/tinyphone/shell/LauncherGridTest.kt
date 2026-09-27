package dev.kriscarta.vibe.tinyphone.shell

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Launcher column choice. Sizes are in dp for readability (the math is unit-free): a
 * 411×731 portrait phone with 16dp gutters, and an 1280×800 landscape tablet for contrast.
 */
class LauncherGridTest {

    private val gutter = 16f

    private fun phone(n: Int) = LauncherGrid.columnsFor(n, 411f, 731f, gutter)
    private fun tablet(n: Int) = LauncherGrid.columnsFor(n, 1280f, 800f, gutter)

    @Test
    fun aFewAppsStackInOneColumnOnAPortraitPhone() {
        assertEquals(1, phone(1))
        assertEquals(1, phone(2))
        assertEquals(1, phone(3))
    }

    @Test
    fun moreAppsSpreadToTwoColumnsOnAPortraitPhone() {
        assertEquals(2, phone(4))
        assertEquals(2, phone(6))
    }

    @Test
    fun landscapeGoesWide() {
        assertEquals(2, tablet(2))
        assertEquals(3, tablet(6))
    }

    @Test
    fun chosenColumnsBeatTheSquareIshGrid() {
        // The fixed ceil(sqrt(n)) rule this replaces: 6 apps → 3 columns → skinny tiles.
        val fitted = LauncherGrid.tileSize(6, phone(6), 411f, 731f, gutter)
        val squareish = LauncherGrid.tileSize(6, 3, 411f, 731f, gutter)
        assertTrue(fitted > squareish)
    }

    @Test
    fun rowsCoverEveryTile() {
        assertEquals(1, LauncherGrid.rowsFor(1, 1))
        assertEquals(3, LauncherGrid.rowsFor(5, 2))
        assertEquals(2, LauncherGrid.rowsFor(6, 3))
    }

    @Test
    fun degenerateInputsStaySane() {
        assertEquals(1, LauncherGrid.columnsFor(0, 411f, 731f, gutter))
        assertEquals(0f, LauncherGrid.tileSize(4, 2, 10f, 10f, gutter), 0f) // gutters eat it all
    }
}
