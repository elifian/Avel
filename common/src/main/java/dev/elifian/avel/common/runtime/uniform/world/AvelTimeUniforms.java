package dev.elifian.avel.common.runtime.uniform.world;

import dev.elifian.avel.common.runtime.uniform.AvelFrameWriter;
import java.time.LocalDateTime;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;

public final class AvelTimeUniforms {
    static final long TICKS_PER_DAY = 24000L;
    private static final double NANOS_PER_SECOND = 1.0e9;
    private static final double FRAME_TIME_COUNTER_WRAP_SECONDS = 3600.0;
    private static final int SECONDS_PER_MINUTE = 60;
    private static final int SECONDS_PER_HOUR = 3600;
    private static final int SECONDS_PER_DAY = 86400;

    private long lastFrameNanos;
    private boolean hasPreviousFrame;
    private float frameSeconds;
    private double frameTimeCounter;

    public float frameSeconds() {
        return this.frameSeconds;
    }

    public void write(AvelFrameWriter frame, long frameNanos, int frameCounter, ClientLevel level) {
        float previousFrameTimeCounter = (float) this.frameTimeCounter;
        advanceFrameTimer(frameNanos);
        frame.scalar("avel_previousFrameTimeCounter", Math.min(previousFrameTimeCounter, (float) this.frameTimeCounter));
        frame.scalar("frameTime", this.frameSeconds);
        frame.scalar("frameTimeCounter", (float) this.frameTimeCounter);
        frame.integer("frameCounter", frameCounter);
        //#if MC >= 26.3
        //$$ frame.integer("worldDay", level == null ? 0 : (int) (level.getOverworldClockTime() / TICKS_PER_DAY));
        //#else
        frame.integer("worldDay", level == null ? 0 : (int) (level.getDayTime() / TICKS_PER_DAY));
        //#endif
        writeWallClock(frame);
    }

    public void writeWorldDay(AvelFrameWriter frame, ClientLevel level) {
        //#if MC >= 26.3
        //$$ frame.integer("worldDay", (int) (level.getOverworldClockTime() / TICKS_PER_DAY));
        //#else
        frame.integer("worldDay", (int) (level.getDayTime() / TICKS_PER_DAY));
        //#endif
    }

    private void advanceFrameTimer(long frameNanos) {
        long elapsedNanos = this.hasPreviousFrame ? frameNanos - this.lastFrameNanos : 0L;
        this.frameSeconds = (float) (Math.max(0L, elapsedNanos) / NANOS_PER_SECOND);
        if (!Minecraft.getInstance().isPaused()) this.frameTimeCounter += this.frameSeconds;
        if (this.frameTimeCounter >= FRAME_TIME_COUNTER_WRAP_SECONDS) this.frameTimeCounter = 0.0;
        this.lastFrameNanos = frameNanos;
        this.hasPreviousFrame = true;
    }

    private static void writeWallClock(AvelFrameWriter frame) {
        LocalDateTime now = LocalDateTime.now();
        frame.ivec3("currentDate", now.getYear(), now.getMonthValue(), now.getDayOfMonth());
        frame.ivec3("currentTime", now.getHour(), now.getMinute(), now.getSecond());
        int secondsSinceNewYear = secondsSinceNewYear(now);
        int secondsInYear = now.toLocalDate().lengthOfYear() * SECONDS_PER_DAY;
        frame.ivec2("currentYearTime", secondsSinceNewYear, secondsInYear - secondsSinceNewYear);
    }

    private static int secondsSinceNewYear(LocalDateTime now) {
        int completedDays = now.getDayOfYear() - 1;
        return completedDays * SECONDS_PER_DAY + now.getHour() * SECONDS_PER_HOUR + now.getMinute() * SECONDS_PER_MINUTE + now.getSecond();
    }
}
