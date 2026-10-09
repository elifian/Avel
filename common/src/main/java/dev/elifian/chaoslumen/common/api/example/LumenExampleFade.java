package dev.elifian.chaoslumen.common.api.example;

import dev.elifian.chaoslumen.common.api.LumenApi;
import dev.elifian.chaoslumen.common.api.control.LumenOverride;
import dev.elifian.chaoslumen.common.api.event.LumenListener;
import java.time.Duration;
import java.util.function.Consumer;

/**
 * Fade-in and fade-out for an example whose effect lives in its own shader uniforms instead of {@link LumenOverride}s
 * (which fade by themselves). {@link #fadeIn} starts the example and raises {@link #strength()} from 0 to 1;
 * {@link #fadeOut} lowers it back to 0 and then stops the example, so switching it off is smooth and leaves nothing
 * registered. Multiply {@link #strength()} into everything the shaders add.
 *
 * <p>The rise starts on the first {@link #strength()} read rather than in {@link #fadeIn}: registering a provider
 * reloads the pack, and uniform suppliers are only read once the reloaded pack renders, so the effect still fades in
 * visibly however long the reload takes.</p>
 *
 * <pre>{@code
 * private final LumenExampleFade fade = new LumenExampleFade(Duration.ofSeconds(2), this::start, this::stop);
 *
 * public void enable(LumenApi api) { this.fade.fadeIn(api); }
 * public void disable(LumenApi api) { this.fade.fadeOut(); }
 * }</pre>
 */
public final class LumenExampleFade implements LumenListener {
    private static final float NONE = 0.0f;
    private static final float FULL = 1.0f;
    private static final long CLOCK_NOT_STARTED = Long.MIN_VALUE;

    private final long fadeNanos;
    private final Consumer<LumenApi> start;
    private final Consumer<LumenApi> stop;
    private LumenApi api;
    private boolean isRunning;
    private boolean isRising;
    private float strengthAtChange;
    private long changeNanos = CLOCK_NOT_STARTED;

    /**
     * @param fade  time to rise from 0 to 1 and to fall back
     * @param start registers what the effect needs (providers, listeners, passes); called by {@link #fadeIn} when the
     *              example is not running
     * @param stop  undoes {@code start}; called on the first frame after the fade-out reached 0
     */
    public LumenExampleFade(Duration fade, Consumer<LumenApi> start, Consumer<LumenApi> stop) {
        this.fadeNanos = fade.toNanos();
        this.start = start;
        this.stop = stop;
    }

    /** Starts the example when it is not running and raises the strength towards 1 from wherever it is. */
    public void fadeIn(LumenApi api) {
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

    /** Lowers the strength towards 0; the example stops once it gets there. */
    public void fadeOut() {
        if (this.isRunning) {
            changeDirection(false);
        }
    }

    /** Current strength 0..1; 0 while the example is not running. */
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

    /** Stops the example once a fade-out has reached 0. */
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
