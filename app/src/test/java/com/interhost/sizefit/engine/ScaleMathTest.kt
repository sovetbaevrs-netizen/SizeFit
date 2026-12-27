package com.interhost.sizefit.engine

import org.junit.Assert.*
import org.junit.Test

class ScaleMathTest {
    @Test fun narrowImageNeverGrows() {
        val (w,h) = ScaleMath.next(70,3000,2_000_000,100_000)
        assertTrue(w in 1..70 && h in 1..3000)
        assertTrue(kotlin.math.abs(w.toDouble()/h - 70.0/3000) < .002)
    }
    @Test fun monotonicReductionAtMinimumWidth() {
        val (w,h) = ScaleMath.next(1,20,100_000,10_000)
        assertEquals(1,w); assertTrue(h in 1..19)
    }
    @Test fun bothSidesStayPositive() {
        assertEquals(1 to 1, ScaleMath.next(2,2,100_000,10_000))
    }
    @Test fun roundingDoesNotStall() {
        for (w in 1..10) for (h in 1..10) {
            val (nw,nh) = ScaleMath.next(w,h,1050,1000)
            if(w>1 || h>1) assertTrue(nw<w || nh<h)
        }
    }
}
