package me.akshitbansal.edgepad.screens

import org.junit.Assert.assertEquals
import org.junit.Test

class TabletSizesTest {
    @Test
    fun aTabletPutsEveryTileOnOnePageUnlessTheOwnerChose() {
        assertEquals(13, ControlsPlan.perPage(13, 9, own = false, tablet = true, allHeight = 200, roomy = 96))
        assertEquals(9, ControlsPlan.perPage(13, 9, own = true, tablet = true, allHeight = 200, roomy = 96))
        assertEquals(9, ControlsPlan.perPage(13, 9, own = false, tablet = false, allHeight = 200, roomy = 96))
        assertEquals(9, ControlsPlan.perPage(13, 9, own = false, tablet = true, allHeight = 50, roomy = 96))
    }

    @Test
    fun legendsGrowWithATabletsKeysOnly() {
        assertEquals(1f, legendGrowth(tablet = false, keyDp = 120f), 0f)
        assertEquals(1f, legendGrowth(tablet = true, keyDp = 30f), 0f)
        assertEquals(1.5f, legendGrowth(tablet = true, keyDp = 72f), 0f)
        assertEquals(2f, legendGrowth(tablet = true, keyDp = 200f), 0f)
    }
}
