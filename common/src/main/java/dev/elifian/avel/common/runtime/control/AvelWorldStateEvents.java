package dev.elifian.avel.common.runtime.control;

import dev.elifian.avel.common.api.event.AvelDayPhase;
import dev.elifian.avel.common.api.event.AvelWeather;
import dev.elifian.chaoslib.common.api.tick.ChaosTicks;
import net.minecraft.client.multiplayer.ClientLevel;

public final class AvelWorldStateEvents {
    private static final long NOT_CHECKED = Long.MIN_VALUE;

    private ClientLevel trackedLevel;
    private long lastCheckedGameTime = NOT_CHECKED;
    private AvelDayPhase dayPhase;
    private AvelWeather weather;

    public void update(ClientLevel level, AvelEvents events) {
        if (level == null || events.isEmpty()) {
            forgetLevel();
            return;
        }
        if (level != this.trackedLevel) startTracking(level);
        long gameTime = ChaosTicks.client();
        if (gameTime == this.lastCheckedGameTime) return;
        this.lastCheckedGameTime = gameTime;
        events.levelTicked(level);
        //#if MC >= 26.3
        //$$ reportDayPhase(AvelDayPhase.of(level.getOverworldClockTime()), events);
        //#else
        reportDayPhase(AvelDayPhase.of(level.getDayTime()), events);
        //#endif
        reportWeather(weatherOf(level), events);
    }

    public void forgetLevel() {
        this.trackedLevel = null;
    }

    private void startTracking(ClientLevel level) {
        this.trackedLevel = level;
        this.lastCheckedGameTime = NOT_CHECKED;
        this.dayPhase = null;
        this.weather = null;
    }

    private void reportDayPhase(AvelDayPhase current, AvelEvents events) {
        AvelDayPhase previous = this.dayPhase;
        if (current != previous) {
            this.dayPhase = current;
            events.dayPhaseChanged(previous, current);
        }
    }

    private void reportWeather(AvelWeather current, AvelEvents events) {
        AvelWeather previous = this.weather;
        if (current != previous) {
            this.weather = current;
            events.weatherChanged(previous, current);
        }
    }

    private static AvelWeather weatherOf(ClientLevel level) {
        if (level.isThundering()) return AvelWeather.THUNDER;
        return level.isRaining() ? AvelWeather.RAIN : AvelWeather.CLEAR;
    }
}
