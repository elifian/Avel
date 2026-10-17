package dev.elifian.avel.common.api.example;

import dev.elifian.avel.common.api.AvelApi;
import dev.elifian.avel.common.api.event.AvelListener;
import java.time.Duration;
import java.util.function.Consumer;

public final class AvelExampleFade implements AvelListener {
    private static final float NONE = 0.0f;
    private static final float FULL = 1.0f;
    private static final long CLOCK_NOT_STARTED = Long.MIN_VALUE;

    private final long fadeNanos;
    private final Consumer<AvelApi> start;
    private final Consumer<AvelApi> stop;
    private AvelApi api;
    private boolean isRunning;
    private boolean isRising;
    private float strengthAtChange;
    private long changeNanos = CLOCK_NOT_STARTED;

    public AvelExampleFade(Duration fade, Consumer<AvelApi> start, Consumer<AvelApi> stop) {
        this.fadeNanos = fade.toNanos();
        this.start = start;
        this.stop = stop;
    }

    public void fadeIn(AvelApi api) {
        if (this.isRunning) {
            changeDirection(true);
            return;
        }
        this.api = api;
        this.isRunning = true;
        this.isRising = true;
        this.strengthAtChange = NONE;
        this.changeNanos = CLOCK_NOT_STARTED;
        api.registerListener(this);
        this.start.accept(api);
    }

    public void fadeOut() {
        if (this.isRunning) {
            changeDirection(false);
        }
    }

    public float strength() {
        if (!this.isRunning) {
            return NONE;
        }
        long now = System.nanoTime();
        if (this.changeNanos == CLOCK_NOT_STARTED) {
            this.changeNanos = now;
        }
        float progress = this.fadeNanos == 0 ? FULL : Math.min(FULL, (float) (now - this.changeNanos) / this.fadeNanos);
        if (this.isRising) {
            return this.strengthAtChange + (FULL - this.strengthAtChange) * progress;
        }
        return this.strengthAtChange * (FULL - progress);
    }

    @Override
    public void frameBegin(float partialTick) {
        if (this.isRising || strength() > NONE) {
            return;
        }
        this.isRunning = false;
        this.api.unregisterListener(this);
        this.stop.accept(this.api);
    }

    private void changeDirection(boolean isRising) {
        this.strengthAtChange = strength();
        this.changeNanos = System.nanoTime();
        this.isRising = isRising;
    }
}
