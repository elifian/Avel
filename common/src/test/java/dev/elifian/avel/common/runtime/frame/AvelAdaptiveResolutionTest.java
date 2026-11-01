package dev.elifian.avel.common.runtime.frame;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

class AvelAdaptiveResolutionTest {
    private static final long TARGET = TimeUnit.MILLISECONDS.toNanos(10);
    private long now = TimeUnit.SECONDS.toNanos(100);

    private float run(AvelAdaptiveResolution controller, long frameNanos, long seconds, float maxScale) {
        float scale = maxScale;
        long end = this.now + TimeUnit.SECONDS.toNanos(seconds);
        while (this.now < end) {
            this.now += frameNanos;
            scale = controller.update(maxScale, TARGET, this.now);
        }
        return scale;
    }

    @Test
    void settlesWhereAGpuBoundFrameMeetsTheTarget() {
        AvelAdaptiveResolution controller = new AvelAdaptiveResolution();
        float scale = 1.0F;
        long end = this.now + TimeUnit.SECONDS.toNanos(5);
        while (this.now < end) {
            this.now += (long) (TARGET * 2 * scale * scale);
            scale = controller.update(1.0F, TARGET, this.now);
        }
        assertTrue(scale < 0.8F && scale > 0.6F, "scale " + scale);
    }

    @Test
    void returnsToTheConfiguredScaleWhenFramesAreFast() {
        AvelAdaptiveResolution controller = new AvelAdaptiveResolution();
        run(controller, TARGET * 2, 1, 1.0F);
        assertEquals(1.0F, run(controller, TARGET, 60, 1.0F), 0.0001F);
    }

    @Test
    void revertsADropThatDidNotSpeedFramesUp() {
        AvelAdaptiveResolution controller = new AvelAdaptiveResolution();
        float scale = run(controller, TARGET * 2, 5, 1.0F);
        assertEquals(1.0F, scale, 0.0001F);
    }

    @Test
    void unknownTargetGivesTheConfiguredScale() {
        AvelAdaptiveResolution controller = new AvelAdaptiveResolution();
        assertEquals(0.8F, controller.update(0.8F, 0, this.now), 0.0001F);
    }
}
