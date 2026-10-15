package dev.elifian.chaoslumen.common.api.event;

import dev.elifian.chaoslib.common.api.ChaosApi;

/**
 * Part of the day of the client level, from its day time (ticks modulo one day), reported by
 * LumenListener.dayPhaseChanged. Levels with a fixed time (Nether, End) stay in one phase.
 */
@ChaosApi.Since("0.1.0")
public enum LumenDayPhase {
    /** Day time 23000 to 1000: the sun rises. */
    SUNRISE,
    /** Day time 1000 to 12000. */
    DAY,
    /** Day time 12000 to 13000: the sun sets. */
    SUNSET,
    /** Day time 13000 to 23000. */
    NIGHT;

    private static final long TICKS_PER_DAY = 24000L;
    private static final long DAY_START = 1000L;
    private static final long SUNSET_START = 12000L;
    private static final long NIGHT_START = 13000L;
    private static final long SUNRISE_START = 23000L;

    /** Phase of a day time in ticks (any value; taken modulo one day). */
    public static LumenDayPhase of(long dayTime) {
        long timeOfDay = Math.floorMod(dayTime, TICKS_PER_DAY);
        if (timeOfDay < DAY_START || timeOfDay >= SUNRISE_START) {
            return SUNRISE;
        }
        if (timeOfDay < SUNSET_START) {
            return DAY;
        }
        return timeOfDay < NIGHT_START ? SUNSET : NIGHT;
    }
}
