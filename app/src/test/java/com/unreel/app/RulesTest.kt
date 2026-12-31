package com.unreel.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RulesTest {
    private val night = SleepSchedule(enabled = true, bedtime = 23 * 60, wake = 7 * 60, windDown = 60, morning = 30)

    private fun at(hour: Int, minute: Int = 0) = hour * 60 + minute

    @Test
    fun `phases follow each other across midnight`() {
        assertEquals(SleepPhase.AWAKE, night.phaseAt(at(21, 59)))
        assertEquals(SleepPhase.WIND_DOWN, night.phaseAt(at(22)))
        assertEquals(SleepPhase.WIND_DOWN, night.phaseAt(at(22, 59)))
        assertEquals(SleepPhase.OVERNIGHT, night.phaseAt(at(23)))
        assertEquals(SleepPhase.OVERNIGHT, night.phaseAt(at(0)))
        assertEquals(SleepPhase.OVERNIGHT, night.phaseAt(at(6, 59)))
        assertEquals(SleepPhase.MORNING, night.phaseAt(at(7)))
        assertEquals(SleepPhase.AWAKE, night.phaseAt(at(7, 30)))
    }

    @Test
    fun `wind-down can start before midnight when bedtime is after it`() {
        val late = night.copy(bedtime = at(0, 30))
        assertEquals(SleepPhase.WIND_DOWN, late.phaseAt(at(23, 45)))
        assertEquals(SleepPhase.WIND_DOWN, late.phaseAt(at(0, 10)))
        assertEquals(SleepPhase.OVERNIGHT, late.phaseAt(at(0, 30)))
    }

    @Test
    fun `nothing happens when off or empty`() {
        assertEquals(SleepPhase.AWAKE, night.copy(enabled = false).phaseAt(at(2)))
        assertEquals(SleepPhase.AWAKE, night.copy(wake = night.bedtime).phaseAt(at(23)))
        assertEquals(SleepPhase.AWAKE, night.copy(windDown = 0).phaseAt(at(22, 59)))
    }

    private fun lock(
        phase: SleepPhase = SleepPhase.AWAKE,
        social: Boolean = true,
        lockable: Boolean = true,
        post: Boolean = false,
        whole: Boolean = false,
        allowance: Int = 0,
        used: Long = 0,
    ) = Rules.lock(phase, social, lockable, post, whole, allowance, used)

    @Test
    fun `allowance locks once used up`() {
        assertNull(lock(allowance = 15, used = 15 * 60_000L - 1))
        assertEquals(Lock.LIMIT, lock(allowance = 15, used = 15 * 60_000L))
        assertNull(lock(allowance = 0, used = 99 * 60_000L))
    }

    @Test
    fun `post mode opens blocked apps but not at night`() {
        assertEquals(Lock.APP, lock(whole = true))
        assertNull(lock(whole = true, post = true))
        assertNull(lock(allowance = 1, used = 60_000L, post = true))
        assertEquals(Lock.SLEEP, lock(phase = SleepPhase.OVERNIGHT, post = true))
    }

    @Test
    fun `night locks everything but essentials, the edges only social apps`() {
        assertEquals(Lock.SLEEP, lock(phase = SleepPhase.OVERNIGHT, social = false))
        assertNull(lock(phase = SleepPhase.OVERNIGHT, social = false, lockable = false))
        assertNull(lock(phase = SleepPhase.WIND_DOWN, social = false))
        assertEquals(Lock.SLEEP, lock(phase = SleepPhase.WIND_DOWN))
        assertEquals(Lock.SLEEP, lock(phase = SleepPhase.MORNING))
    }
}
