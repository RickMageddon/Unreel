package com.unreel.app

/** Which part of the night it is. */
enum class SleepPhase { AWAKE, WIND_DOWN, OVERNIGHT, MORNING }

/** Repeats every day. Times are minutes after midnight, durations are minutes. */
data class SleepSchedule(
    val enabled: Boolean,
    val bedtime: Int,
    val wake: Int,
    val windDown: Int,
    val morning: Int,
) {
    fun phaseAt(minuteOfDay: Int): SleepPhase = when {
        !enabled || bedtime == wake -> SleepPhase.AWAKE
        within(minuteOfDay, bedtime, minutesBetween(bedtime, wake)) -> SleepPhase.OVERNIGHT
        within(minuteOfDay, bedtime - windDown, windDown) -> SleepPhase.WIND_DOWN
        within(minuteOfDay, wake, morning) -> SleepPhase.MORNING
        else -> SleepPhase.AWAKE
    }

    private fun within(minute: Int, start: Int, length: Int) = minutesBetween(start, minute) < length

    private fun minutesBetween(from: Int, to: Int) = (to - from).mod(MINUTES_PER_DAY)

    companion object {
        const val MINUTES_PER_DAY = 24 * 60
    }
}

/** Why an app is locked as a whole. */
enum class Lock { SLEEP, LIMIT, APP }

object Rules {
    /**
     * Decides whether an app is locked. Post Mode opens an app that is blocked or out of time,
     * but not during Sleep Mode.
     */
    fun lock(
        phase: SleepPhase,
        isSocial: Boolean,
        /** False for essential apps and parts of the system that must always work. */
        lockableAtNight: Boolean,
        postMode: Boolean,
        wholeAppBlocked: Boolean,
        allowanceMinutes: Int,
        usedMillis: Long,
    ): Lock? = when {
        phase == SleepPhase.OVERNIGHT && lockableAtNight -> Lock.SLEEP
        (phase == SleepPhase.WIND_DOWN || phase == SleepPhase.MORNING) && isSocial -> Lock.SLEEP
        !isSocial || postMode -> null
        wholeAppBlocked -> Lock.APP
        allowanceMinutes > 0 && usedMillis >= allowanceMinutes * 60_000L -> Lock.LIMIT
        else -> null
    }
}
