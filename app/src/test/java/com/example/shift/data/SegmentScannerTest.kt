package com.example.shift.data

import com.example.shift.utils.PolylineUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * What the scanner will and will not accept as having ridden a segment.
 *
 * The case that drove most of this: a ride that reached the finish gate along a
 * different road, having passed the start gate earlier in the day, was timed as an
 * effort and went on the leaderboard. Gates alone cannot tell that apart from the
 * real thing — only the road in between can.
 */
class SegmentScannerTest {

    private val baseLat = 53.8
    private val baseLng = -1.5

    private fun latOffset(metres: Double) = metres / 111_320.0
    private fun lngOffset(metres: Double) = metres / (111_320.0 * cos(Math.toRadians(baseLat)))

    /** A straight kilometre running due east, with a vertex every 50m. */
    private val straightSegment: List<Pair<Double, Double>> =
        (0..20).map { Pair(baseLat, baseLng + lngOffset(it * 50.0)) }

    /** A kilometre of S-bends swinging 40m either side — a lane, not a drag strip. */
    private val windingSegment: List<Pair<Double, Double>> =
        (0..100).map { i ->
            val along = i * 10.0
            Pair(baseLat + latOffset(40.0 * sin(along / 1000.0 * 4 * Math.PI)), baseLng + lngOffset(along))
        }

    private fun courseOf(points: List<Pair<Double, Double>>) = Course(
        id = "course",
        name = "Test Segment",
        startLat = points.first().first,
        startLng = points.first().second,
        endLat = points.last().first,
        endLng = points.last().second,
        encodedPolyline = PolylineUtils.encodePolyline(points)
    )

    private fun activity() = Activity(
        id = "ride-1",
        start_date_local = "2026-12-08T09:00:00",
        type = "Ride",
        name = "Morning Ride"
    )

    /** Fixes laid every [spacingM] along the given corners, one second apart. */
    private fun rideThrough(corners: List<Pair<Double, Double>>, spacingM: Double = 10.0): ParsedStream {
        val fixes = mutableListOf<List<Double>>()
        for (i in 0 until corners.size - 1) {
            val (fromLat, fromLng) = corners[i]
            val (toLat, toLng) = corners[i + 1]
            val northM = (toLat - fromLat) * 111_320.0
            val eastM = (toLng - fromLng) * 111_320.0 * cos(Math.toRadians(baseLat))
            val steps = maxOf(1, Math.round(hypot(northM, eastM) / spacingM).toInt())
            for (step in 0 until steps) {
                val fraction = step.toDouble() / steps
                fixes.add(
                    listOf(
                        fromLat + (toLat - fromLat) * fraction,
                        fromLng + (toLng - fromLng) * fraction
                    )
                )
            }
        }
        fixes.add(listOf(corners.last().first, corners.last().second))
        return ParsedStream(fixes, fixes.indices.toList(), null, null, null, null)
    }

    /** Fixes along the winding segment itself, optionally pushed sideways. */
    private fun rideWinding(spacingM: Double, lateralDriftM: Double = 0.0): ParsedStream {
        val fixes = mutableListOf<List<Double>>()
        var along = 0.0
        while (along <= 1000.0) {
            val lateral = 40.0 * sin(along / 1000.0 * 4 * Math.PI) + lateralDriftM
            fixes.add(listOf(baseLat + latOffset(lateral), baseLng + lngOffset(along)))
            along += spacingM
        }
        return ParsedStream(fixes, fixes.indices.toList(), null, null, null, null)
    }

    private val straightStart get() = straightSegment.first()
    private val straightEnd get() = straightSegment.last()

    // ── What counts ──────────────────────────────────────────────────────────

    @Test
    fun ridingTheWholeSegmentCounts() {
        val matches = SegmentScanner.detectGates(
            courseOf(straightSegment), activity(), rideThrough(listOf(straightStart, straightEnd))
        )
        assertEquals(1, matches.size)
        assertTrue("A kilometre at 10m a second should time near 100s", matches[0].timeSeconds in 95..105)
    }

    @Test
    fun bendsAreNoObstacle() {
        val matches = SegmentScanner.detectGates(courseOf(windingSegment), activity(), rideWinding(11.0))
        assertEquals(1, matches.size)
    }

    @Test
    fun aFasterRunIsNotPenalisedForHavingFewerFixes() {
        // Fixes arrive once a second whatever the speed, so a quick run is sampled
        // more sparsely. Coverage is measured along the line travelled rather than
        // over the fixes themselves so that this cannot decide a match.
        val course = courseOf(windingSegment)
        assertEquals(1, SegmentScanner.detectGates(course, activity(), rideWinding(6.0)).size)
        assertEquals(1, SegmentScanner.detectGates(course, activity(), rideWinding(17.0)).size)
    }

    @Test
    fun aGpsDropoutDoesNotLoseTheEffort() {
        // Nothing recorded for 120m in the middle. The rider plainly stayed on the
        // road — they reappear on it — so the gap is bridged rather than held against
        // them.
        val fixes = rideThrough(listOf(straightStart, Pair(baseLat, baseLng + lngOffset(400.0)))).latlng!! +
            rideThrough(listOf(Pair(baseLat, baseLng + lngOffset(520.0)), straightEnd)).latlng!!
        val stream = ParsedStream(fixes, fixes.indices.toList(), null, null, null, null)

        assertEquals(1, SegmentScanner.detectGates(courseOf(straightSegment), activity(), stream).size)
    }

    @Test
    fun ordinaryGpsDriftIsTolerated() {
        // Twenty metres off the road centreline, as happens between buildings.
        val matches = SegmentScanner.detectGates(
            courseOf(windingSegment), activity(), rideWinding(11.0, lateralDriftM = 20.0)
        )
        assertEquals(1, matches.size)
    }

    // ── What does not ────────────────────────────────────────────────────────

    @Test
    fun reachingTheFinishByAnotherRoadDoesNotCount() {
        // The reported bug. Start gate clipped, then a road 150m north for most of
        // the way, rejoining only for the last stretch into the finish gate.
        val matches = SegmentScanner.detectGates(
            courseOf(straightSegment), activity(), rideThrough(
                listOf(
                    straightStart,
                    Pair(baseLat + latOffset(150.0), baseLng + lngOffset(60.0)),
                    Pair(baseLat + latOffset(150.0), baseLng + lngOffset(900.0)),
                    Pair(baseLat, baseLng + lngOffset(940.0)),
                    straightEnd
                )
            )
        )
        assertTrue("Never rode the segment, so there is nothing to time", matches.isEmpty())
    }

    @Test
    fun theNextRoadOverDoesNotCount() {
        val matches = SegmentScanner.detectGates(
            courseOf(straightSegment), activity(), rideThrough(
                listOf(
                    straightStart,
                    Pair(baseLat + latOffset(60.0), baseLng + lngOffset(60.0)),
                    Pair(baseLat + latOffset(60.0), baseLng + lngOffset(940.0)),
                    straightEnd
                )
            )
        )
        assertTrue("A road 60m away is a different road", matches.isEmpty())
    }

    @Test
    fun turningBackHalfWayDoesNotCount() {
        val matches = SegmentScanner.detectGates(
            courseOf(straightSegment), activity(), rideThrough(
                listOf(
                    straightStart,
                    Pair(baseLat, baseLng + lngOffset(500.0)),
                    Pair(baseLat + latOffset(200.0), baseLng + lngOffset(520.0)),
                    Pair(baseLat + latOffset(200.0), baseLng + lngOffset(960.0)),
                    straightEnd
                )
            )
        )
        assertTrue("Half a segment is not an effort", matches.isEmpty())
    }

    @Test
    fun aDetourTakenMidEffortDoesNotCount() {
        // Riding away from the segment and back leaves road unridden and inflates the
        // clock; neither belongs on a leaderboard.
        val matches = SegmentScanner.detectGates(
            courseOf(straightSegment), activity(), rideThrough(
                listOf(
                    straightStart,
                    Pair(baseLat, baseLng + lngOffset(400.0)),
                    Pair(baseLat + latOffset(300.0), baseLng + lngOffset(450.0)),
                    Pair(baseLat, baseLng + lngOffset(500.0)),
                    straightEnd
                )
            )
        )
        assertTrue(matches.isEmpty())
    }
}
