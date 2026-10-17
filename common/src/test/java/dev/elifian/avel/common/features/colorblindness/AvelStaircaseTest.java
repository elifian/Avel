package dev.elifian.avel.common.features.colorblindness;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class AvelStaircaseTest {
    private static AvelStaircase staircase(double start, int maxTrials) {
        return new AvelStaircase(start, 0.0005, 0.25, maxTrials);
    }

    @Test
    void hitsLowerLevel() {
        AvelStaircase staircase = staircase(0.125, 60);
        staircase.record(true);
        staircase.record(true);

        assertEquals(0.03125, staircase.level(), 1.0e-9);
    }

    @Test
    void reversalShrinksStep() {
        AvelStaircase staircase = staircase(0.125, 60);
        staircase.record(true);
        staircase.record(true);
        staircase.record(false);

        assertEquals(0.04419417, staircase.level(), 1.0e-7);
    }

    @Test
    void alternatingThreshold() {
        AvelStaircase staircase = staircase(0.125, 60);
        for (int trial = 0; trial < 6; trial++) {
            staircase.record(trial % 2 == 0);
        }

        assertTrue(staircase.isFinished());
        assertEquals(6, staircase.trials());
        assertEquals(0.0790569, staircase.threshold(), 1.0e-6);
    }

    @Test
    void missesAtCeiling() {
        AvelStaircase staircase = staircase(0.25, 60);
        staircase.record(false);
        staircase.record(false);
        staircase.record(false);

        assertTrue(staircase.isAtCeiling());
        assertEquals(0.25, staircase.threshold(), 1.0e-9);
    }

    @Test
    void hitsAtFloor() {
        AvelStaircase staircase = staircase(0.0005, 60);
        staircase.record(true);
        staircase.record(true);
        staircase.record(true);

        assertTrue(staircase.isAtFloor());
        assertEquals(0.0005, staircase.threshold(), 1.0e-9);
    }

    @Test
    void extendAddsTrials() {
        AvelStaircase staircase = staircase(0.125, 2);
        staircase.record(true);
        staircase.record(true);
        assertTrue(staircase.isFinished());

        staircase.extend(4, 3);
        assertFalse(staircase.isFinished());
        staircase.record(true);
        staircase.record(true);
        assertFalse(staircase.isFinished());
        staircase.record(true);

        assertTrue(staircase.isFinished());
        assertEquals(5, staircase.trials());
    }
}
