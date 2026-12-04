package com.inkwave.app

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CamFocusTest {
    @Test fun modeSwitchRules() {
        assertTrue(CamFocus.canSwitch(0, 1, 3))
        assertTrue(CamFocus.canSwitch(1, 0, 3))
        assertFalse(CamFocus.canSwitch(1, 2, 3))
        assertFalse(CamFocus.canSwitch(2, 0, 1))
        assertTrue(CamFocus.canSwitch(2, 0, 0))
        assertTrue(CamFocus.canSwitch(2, 2, 2))
    }

    @Test fun tapMapsToSensorForPortraitBackCamera() {
        // 4000 x 3000 sensor, orientation 90: the top left of the screen is the bottom left of the sensor.
        val r = CamFocus.toSensor(0f, 0f, 90, 0, 0, 4000, 3000, 0.1f)
        assertArrayEquals(intArrayOf(0, 2700, 400, 3000), r)
        // the bottom right of the screen is the top right of the sensor
        val q = CamFocus.toSensor(1f, 1f, 90, 0, 0, 4000, 3000, 0.1f)
        assertArrayEquals(intArrayOf(3600, 0, 4000, 300), q)
    }

    @Test fun centerStaysInsideSensor() {
        val r = CamFocus.toSensor(0.5f, 0.5f, 270, 100, 50, 4000, 3000)
        assertTrue(r[0] >= 100 && r[1] >= 50 && r[2] <= 4100 && r[3] <= 3050 && r[2] > r[0] && r[3] > r[1])
        val e = CamFocus.toSensor(1f, 1f, 90, 0, 0, 4000, 3000)
        assertTrue(e[0] >= 0 && e[2] <= 4000 && e[3] <= 3000)
    }
}
