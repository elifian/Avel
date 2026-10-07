package dev.elifian.chaoslumen.common.runtime.uniform;

import java.time.LocalDateTime;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;

final class LumenTimeUniforms {
    static final long TICKS_PER_DAY = 24000L;
    private static final long NANOS_PER_MILLISECOND = 1_000_000L;
    private static final float MILLISECONDS_PER_SECOND = 1000.0f;
    private static final float FRAME_TIME_COUNTER_WRAP_SECONDS = 3600.0f;
    private static final int SECONDS_PER_MINUTE = 60;
    private static final int SECONDS_PER_HOUR = 3600;
    private static final int SECONDS_PER_DAY = 86400;

    private long lastFrameNanos;
    private boolean hasPreviousFrame;
    private float frameSeconds;
    private float frameTimeCounter;

    float frameSeconds() {
        return this.frameSeconds;
    }

    void write(LumenFrameWriter frame, long frameNanos, int frameCounter, ClientLevel level) {
        float previousFrameTimeCounter = this.frameTimeCounter;
        advanceFrameTimer(frameNanos);
        frame.scalar("lumen_previousFrameTimeCounter",
                previousFrameTimeCounter <= this.frameTimeCounter ? previousFrameTimeCounter : this.frameTimeCounter);
        frame.scalar("frameTime", this.frameSeconds);
        frame.scalar("frameTimeCounter", this.frameTimeCounter);
        frame.integer("frameCounter", frameCounter);
        frame.integer("worldDay", level == null ? 0 : (int) (level.getDayTime() / TICKS_PER_DAY));
        writeWallClock(frame);
    }

    private void advanceFrameTimer(long frameNanos) {
        long elapsedMilliseconds = this.hasPreviousFrame
                ? (frameNanos - this.lastFrameNanos) / NANOS_PER_MILLISECOND : 0L;
        this.frameSeconds = Math.max(0L, elapsedMilliseconds) / MILLISECONDS_PER_SECOND;
        if (!Minecraft.getInstance().isPaused()) {
            this.frameTimeCounter += this.frameSeconds;
        }
        if (this.frameTimeCounter >= FRAME_TIME_COUNTER_WRAP_SECONDS) {
            this.frameTimeCounter = 0.0f;
        }
        this.lastFrameNanos = frameNanos;
        this.hasPreviousFrame = true;
    }

    private static void writeWallClock(LumenFrameWriter frame) {
        LocalDateTime now = LocalDateTime.now();
        frame.ivec3("currentDate", now.getYear(), now.getMonthValue(), now.getDayOfMonth());
        frame.ivec3("currentTime", now.getHour(), now.getMinute(), now.getSecond());
        int secondsSinceNewYear = secondsSinceNewYear(now);
        int secondsInYear = now.toLocalDate().lengthOfYear() * SECONDS_PER_DAY;
        frame.ivec2("currentYearTime", secondsSinceNewYear, secondsInYear - secondsSinceNewYear);
    }

    private static int secondsSinceNewYear(LocalDateTime now) {
        int completedDays = now.getDayOfYear() - 1;
        return completedDays * SECONDS_PER_DAY + now.getHour() * SECONDS_PER_HOUR
                + now.getMinute() * SECONDS_PER_MINUTE + now.getSecond();
    }
}
