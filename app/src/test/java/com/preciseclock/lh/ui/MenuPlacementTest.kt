package com.preciseclock.lh.ui

import com.preciseclock.lh.ui.material.resolveMenuPosition
import org.junit.Assert.assertEquals
import org.junit.Test

class MenuPlacementTest {

    private val W = 1000
    private val H = 800
    private val M = 8
    private val GAP = 6
    private val MW = 300
    private val MH = 200

    @Test
    fun `anchor with room opens right and below with gap`() {
        val p = resolveMenuPosition(100, 100, MW, MH, W, H, M, GAP)
        assertEquals(106, p.x)
        assertEquals(106, p.y)
    }

    @Test
    fun `near right edge flips to left`() {
        val p = resolveMenuPosition(950, 100, MW, MH, W, H, M, GAP)
        assertEquals(950 - MW - GAP, p.x)
        assertEquals(106, p.y)
    }

    @Test
    fun `near bottom edge flips to above`() {
        val p = resolveMenuPosition(100, 750, MW, MH, W, H, M, GAP)
        assertEquals(106, p.x)
        assertEquals(750 - MH - GAP, p.y)
    }

    @Test
    fun `both edges flip to left and above`() {
        val p = resolveMenuPosition(995, 795, MW, MH, W, H, M, GAP)
        assertEquals(995 - MW - GAP, p.x)
        assertEquals(795 - MH - GAP, p.y)
    }

    @Test
    fun `menu larger than window stays at margin`() {
        val p = resolveMenuPosition(500, 400, 2000, 2000, W, H, M, GAP)
        assertEquals(M, p.x)
        assertEquals(M, p.y)
    }

    @Test
    fun `anchor at origin keeps menu inside bounds`() {
        val p = resolveMenuPosition(0, 0, MW, MH, W, H, M, GAP)
        assertEquals(M, p.x)
        assertEquals(M, p.y)
    }
}
