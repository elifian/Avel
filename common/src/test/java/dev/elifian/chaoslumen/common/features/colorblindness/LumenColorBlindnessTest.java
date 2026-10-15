package dev.elifian.chaoslumen.common.features.colorblindness;

import dev.elifian.chaoslumen.common.features.colorblindness.LumenColorDiagnosis.ExpressVotes;
import dev.elifian.chaoslumen.common.features.colorblindness.LumenColorDiagnosis.Measurement;
import dev.elifian.chaoslumen.common.features.colorblindness.LumenColorProfile.Deficiency;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

final class LumenColorBlindnessTest {
    private static final float[] GREY = {0.3f, 0.3f, 0.3f};

    @Test
    void coneDirection() {
        float[] direction = LumenColorModel.coneIsolatingDirection(LumenColorModel.L_CONE, GREY);

        assertArrayEquals(new float[] {1.59099f, -0.20144f, -0.00718f}, direction, 1.0e-4f);
    }

    @Test
    void coneIsolation() {
        float[] direction = LumenColorModel.coneIsolatingDirection(LumenColorModel.L_CONE, GREY);
        float[] before = LumenColorModel.coneExcitation(GREY);
        float[] stimulus = {GREY[0] + direction[0] * 0.1f, GREY[1] + direction[1] * 0.1f, GREY[2] + direction[2] * 0.1f};
        float[] after = LumenColorModel.coneExcitation(stimulus);

        assertEquals(1.1f, after[0] / before[0], 1.0e-4f);
        assertEquals(1.0f, after[1] / before[1], 1.0e-4f);
        assertEquals(1.0f, after[2] / before[2], 1.0e-4f);
    }

    @Test
    void simulationInterpolates() {
        float[] matrix = LumenColorModel.simulation(Deficiency.PROTAN, 0.05f);

        assertArrayEquals(new float[] {0.9280835f, 0.091019f, -0.0191025f, 0.014671f}, new float[] {matrix[0], matrix[1], matrix[2], matrix[3]}, 1.0e-5f);
    }

    @Test
    void simulationClamps() {
        float[] matrix = LumenColorModel.simulation(Deficiency.PROTAN, 2.0f);

        assertEquals(0.152286f, matrix[0], 1.0e-6f);
        assertEquals(1.052583f, matrix[1], 1.0e-6f);
    }

    @Test
    void protanHidesLCone() {
        float[] stimulus = LumenColorModel.coneIsolatingDirection(LumenColorModel.L_CONE, GREY);
        float[] seen = LumenColorModel.multiply(LumenColorModel.simulation(Deficiency.PROTAN, 1.0f), stimulus);

        assertArrayEquals(new float[] {0.031726f, 0.023074f, -0.004037f}, seen, 1.0e-4f);
    }

    @Test
    void deutanAxes() {
        LumenColorModel.Axes axes = LumenColorModel.correctionAxes(LumenColorModel.simulation(Deficiency.DEUTAN, 1.0f));

        assertArrayEquals(new float[] {0.95612f, -0.28905f, 0.04790f}, axes.lost(), 1.0e-3f);
        assertArrayEquals(new float[] {-0.07354f, -0.07851f, 0.99420f}, axes.carrier(), 1.0e-3f);
    }

    @Test
    void protanFromLCeiling() {
        LumenColorDiagnosis diagnosis = LumenColorDiagnosis.of(new Measurement(0.27, 0.27), new Measurement(0.02, 0.22), new Measurement(0.05, 1.0), ExpressVotes.NONE);

        assertEquals(Deficiency.PROTAN, diagnosis.deficiency());
        assertEquals(1.0f, diagnosis.severity(), 1.0e-6f);
    }

    @Test
    void expressVotesBreakTie() {
        Measurement both = new Measurement(0.05, 0.25);
        LumenColorDiagnosis diagnosis = LumenColorDiagnosis.of(both, both, new Measurement(0.05, 1.0), new ExpressVotes(6, 1, 1));

        assertEquals(Deficiency.PROTAN, diagnosis.deficiency());
        assertEquals(0.362797f, diagnosis.severity(), 1.0e-4f);
    }

    @Test
    void originalVoteVeto() {
        LumenColorDiagnosis diagnosis = LumenColorDiagnosis.of(new Measurement(0.05, 0.25), new Measurement(0.03, 0.25), new Measurement(0.05, 1.0), new ExpressVotes(1, 1, 6));

        assertEquals(Deficiency.NONE, diagnosis.deficiency());
        assertEquals(0.0f, diagnosis.severity(), 1.0e-6f);
    }

    @Test
    void normalThresholds() {
        LumenColorDiagnosis diagnosis = LumenColorDiagnosis.of(new Measurement(0.026, 0.27), new Measurement(0.015, 0.22), new Measurement(0.06, 1.0), ExpressVotes.NONE);

        assertEquals(Deficiency.NONE, diagnosis.deficiency());
        assertEquals(0.10081f, diagnosis.lSeverity(), 1.0e-4f);
    }

    @Test
    void tritanFromBlueLoss() {
        LumenColorDiagnosis diagnosis = LumenColorDiagnosis.of(new Measurement(0.02, 0.25), new Measurement(0.02, 0.25), new Measurement(0.3, 1.0), ExpressVotes.NONE);

        assertEquals(Deficiency.TRITAN, diagnosis.deficiency());
        assertEquals(0.5981f, diagnosis.severity(), 1.0e-4f);
    }
}
