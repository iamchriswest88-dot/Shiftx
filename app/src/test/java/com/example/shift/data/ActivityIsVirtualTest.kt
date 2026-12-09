package com.example.shift.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Which rides wear the V.
 *
 * No single signal covers it: some platforms get typed virtual by Intervals, some
 * uploads carry an indoor flag, and some — Veloscape among them — arrive as a plain
 * "Ride" and only name themselves in the title.
 */
class ActivityIsVirtualTest {

    private fun ride(
        type: String = "Ride",
        name: String = "Morning Ride",
        source: String? = null,
        trainer: Boolean? = null
    ) = Activity(
        id = "ride-1",
        start_date_local = "2026-12-08T09:00:00",
        type = type,
        name = name,
        source = source,
        trainer = trainer
    )

    @Test
    fun aTypedVirtualRideIsVirtual() {
        assertTrue(ride(type = "VirtualRide").isVirtual)
        assertTrue(ride(type = "VirtualRun").isVirtual)
    }

    @Test
    fun anIndoorFlagOnTheUploadIsEnough() {
        assertTrue(ride(trainer = true).isVirtual)
        assertFalse("An explicit false must not be read as true", ride(trainer = false).isVirtual)
    }

    @Test
    fun veloscapeCountsHoweverItArrives() {
        // Typed as a plain Ride, which is why the type check alone missed these.
        assertTrue(ride(name = "Veloscape - Dolomites").isVirtual)
        assertTrue(ride(name = "veloscape session").isVirtual)
        assertTrue(ride(source = "Veloscape").isVirtual)
    }

    @Test
    fun anOrdinaryRoadRideIsNotVirtual() {
        assertFalse(ride().isVirtual)
        assertFalse(ride(name = "Evening Ride", source = "STRAVA").isVirtual)
        assertFalse(ride(type = "EBikeRide", name = "Commute").isVirtual)
    }

    @Test
    fun aHealthConnectRunIsNotVirtual() {
        // Those carry a locally set source; nothing in it should trip the platform list.
        assertFalse(ride(type = "Run", name = "Morning Run", source = "HealthConnect").isVirtual)
    }
}
