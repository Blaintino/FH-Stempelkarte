package de.fhstempelkarte

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LeaveLogicTest {

    @Test
    fun entfernung() {
        // 0,001° Breite ≈ 111 m
        assertEquals(111.2, LeaveLogic.distance(51.0, 7.0, 51.001, 7.0), 0.5)
        assertEquals(0.0, LeaveLogic.distance(51.0, 7.0, 51.0, 7.0), 1e-9)
    }

    @Test
    fun radiusMitUngenauigkeit() {
        assertEquals(200 + 30, LeaveLogic.radius(200, 30f))
        assertEquals(LeaveLogic.MIN_RADIUS_M + 20, LeaveLogic.radius(50, 20f))
        assertEquals(200 + 300, LeaveLogic.radius(200, 5000f))
    }

    @Test
    fun mittelpunktNurBeiBrauchbarerGenauigkeit() {
        assertTrue(LeaveLogic.usableAsAnchor(LeaveLogic.Fix(0.0, 0.0, 25f)))
        assertFalse(LeaveLogic.usableAsAnchor(LeaveLogic.Fix(0.0, 0.0, 800f)))
    }

    @Test
    fun wegErstWennSicherDraussen() {
        assertFalse("im Kreis", LeaveLogic.isAway(100.0, 10f, 230))
        assertFalse("knapp draußen, aber ungenau", LeaveLogic.isAway(300.0, 100f, 230))
        assertTrue("sicher draußen", LeaveLogic.isAway(400.0, 100f, 230))
        assertFalse("viel zu ungenau", LeaveLogic.isAway(5000.0, 2000f, 230))
    }
}
