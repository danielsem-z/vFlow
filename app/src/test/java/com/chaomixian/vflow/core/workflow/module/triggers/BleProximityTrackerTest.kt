package com.chaomixian.vflow.core.workflow.module.triggers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BleProximityTrackerTest {
    private val prefixes = BleProximityTracker.parsePrefixes(" VMP, pbe ,,vmp")

    @Test
    fun `parses distinct lowercase prefixes`() {
        assertEquals(listOf("vmp", "pbe"), prefixes)
        assertTrue(BleProximityTracker.parsePrefixes(null).isEmpty())
    }

    @Test
    fun `reports a device only when it first appears`() {
        val tracker = BleProximityTracker()
        assertEquals("vmp", tracker.onSeen(prefixes, "VMP_123", "a", 0)?.prefix)
        assertNull(tracker.onSeen(prefixes, "vmp_456", "b", 1_000))
        assertEquals("pbe", tracker.onSeen(prefixes, "PBE1", "c", 2_000)?.prefix)
    }

    @Test
    fun `ignores other names and empty prefixes`() {
        val tracker = BleProximityTracker()
        assertNull(tracker.onSeen(prefixes, "JBL vmp", "a", 0))
        assertNull(tracker.onSeen(emptyList(), "vmp_1", "a", 0))
    }

    @Test
    fun `reports lost once and allows it to appear again`() {
        val tracker = BleProximityTracker()
        tracker.onSeen(prefixes, "vmp_1", "a", 0)
        tracker.onSeen(prefixes, "vmp_1", "a", 50_000)
        assertTrue(tracker.collectGone(60_000, 100_000).isEmpty())
        assertEquals(listOf("vmp"), tracker.collectGone(60_000, 110_000).map { it.prefix })
        assertTrue(tracker.collectGone(60_000, 200_000).isEmpty())
        assertNotNull(tracker.onSeen(prefixes, "vmp_1", "a", 210_000))
    }

    @Test
    fun `falls back to default away time`() {
        assertEquals(5.0, BleNearbyTriggerModule.awayMinutes(null), 0.0)
        assertEquals(5.0, BleNearbyTriggerModule.awayMinutes("0"), 0.0)
        assertEquals(2.0, BleNearbyTriggerModule.awayMinutes(2L), 0.0)
    }
}
