package dev.elifian.avel.common.runtime.pack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.elifian.avel.common.runtime.pack.AvelLoadingStatus.Stage;
import org.junit.jupiter.api.Test;

class AvelShaderWarmupTest {
    @Test
    void deferredCompilesDoNotCountTowardsTheShownProgress() {
        AvelShaderWarmup.Builder builder = new AvelShaderWarmup.Builder();
        builder.add(Stage.TERRAIN, () -> null);
        builder.add(Stage.FINAL, () -> null);
        builder.addDeferred(Stage.SHADOWS, () -> null);
        AvelShaderWarmup warmup = builder.build();
        assertEquals(new AvelLoadingStatus(Stage.TERRAIN, 0, 2), warmup.status());

        warmup.compileWithinFrameBudget();

        assertTrue(warmup.isComplete());
        assertEquals(new AvelLoadingStatus(Stage.FINAL, 2, 2), warmup.status());
    }

    @Test
    void planWithoutRequiredProgramsShowsNoCounter() {
        assertFalse(AvelShaderWarmup.DONE.status().isCounted());

        AvelShaderWarmup.Builder builder = new AvelShaderWarmup.Builder();
        builder.addDeferred(Stage.SHADOWS, () -> null);
        assertFalse(builder.build().status().isCounted());
    }
}
