package dev.elifian.chaoslumen.common.runtime.control;

import dev.elifian.chaoslib.common.api.tick.ChaosTicks;
import dev.elifian.chaoslumen.common.api.event.LumenDayPhase;
import dev.elifian.chaoslumen.common.api.event.LumenWeather;
import net.minecraft.client.multiplayer.ClientLevel;

public final class LumenWorldStateEvents {
    private static final long NOT_CHECKED = Long.MIN_VALUE;

    private ClientLevel trackedLevel;
    private long lastCheckedGameTime = NOT_CHECKED;
    private LumenDayPhase dayPhase;
    private LumenWeather weather;

    public void update(ClientLevel level, LumenEvents events) {
        if (level == null || events.isEmpty()) {
            this.trackedLevel = null;
            return;
        }
        if (level != this.trackedLevel) {
            startTracking(level);
        }
        long gameTime = ChaosTicks.client();
        if (gameTime == this.lastCheckedGameTime) {
            return;
        }
        this.lastCheckedGameTime = gameTime;
        events.levelTicked(level);
        reportDayPhase(LumenDayPhase.of(level.getDayTime()), events);
        reportWeather(weatherOf(level), events);
    }

    private void startTracking(ClientLevel level) {
        this.trackedLevel = level;
        this.lastCheckedGameTime = NOT_CHECKED;
        this.dayPhase = null;
        this.weather = null;
    }

    private void reportDayPhase(LumenDayPhase current, LumenEvents events) {
        LumenDayPhase previous = this.dayPhase;
        if (current != previous) {
            this.dayPhase = current;
            events.dayPhaseChanged(previous, current);
        }
    }

    private void reportWeather(LumenWeather current, LumenEvents events) {
        LumenWeather previous = this.weather;
        if (current != previous) {
            this.weather = current;
            events.weatherChanged(previous, current);
        }
    }

    private static LumenWeather weatherOf(ClientLevel level) {
        if (level.isThundering()) {
            return LumenWeather.THUNDER;
        }
        return level.isRaining() ? LumenWeather.RAIN : LumenWeather.CLEAR;
    }
}
