package dev.elifian.avel.common.features.colorblindness;

import dev.elifian.avel.common.features.colorblindness.AvelColorDiagnosis.ExpressVotes;
import dev.elifian.avel.common.features.colorblindness.AvelColorDiagnosis.Measurement;
import dev.elifian.avel.common.features.colorblindness.AvelColorProfile.Method;
import dev.elifian.avel.common.features.colorblindness.AvelColorProfile.RedGreen;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class AvelColorBlindnessTest {
    private static final float[] GREY = {0.3f, 0.3f, 0.3f};
    private static final float[] WHITE = {1.0f, 1.0f, 1.0f};
    private static final float[][] SAMPLES = {{0.8f, 0.1f, 0.1f}, {0.1f, 0.7f, 0.1f}, {0.1f, 0.1f, 0.8f}, {0.9f, 0.8f, 0.1f}, {0.1f, 0.6f, 0.7f}, {0.6f, 0.2f, 0.7f}, {0.35f, 0.2f, 0.05f}};
    private static final double[] LINEAR_RGB_OF_XYZ = {3.2404542, -1.5371385, -0.4985314, -0.9692660, 1.8760108, 0.0415560, 0.0556434, -0.2040259, 1.0572252};
    private static final double[] XYZ_OF_LINEAR_RGB = {0.4124564, 0.3575761, 0.1804375, 0.2126729, 0.7151522, 0.0721750, 0.0193339, 0.1191920, 0.9503041};
    private static final double[] XYZ_485_NM = {0.05699, 0.16987, 0.5864};
    private static final double[] XYZ_660_NM = {0.16161, 0.061, 0.00001};
    private static final float PAIR_NOISE = 0.25f;

    @Test
    void coneDirection() {
        float[] direction = AvelColorModel.coneIsolatingDirection(AvelColorModel.L_CONE, GREY);

        assertArrayEquals(new float[] {1.59099f, -0.20144f, -0.00718f}, direction, 1.0e-4f);
    }

    @Test
    void coneIsolation() {
        float[] before = AvelColorModel.coneExcitation(GREY);
        float[] after = AvelColorModel.coneExcitation(offset(GREY, AvelColorModel.coneIsolatingDirection(AvelColorModel.L_CONE, GREY), 0.1f));

        assertEquals(1.1f, after[0] / before[0], 1.0e-4f);
        assertEquals(1.0f, after[1] / before[1], 1.0e-4f);
        assertEquals(1.0f, after[2] / before[2], 1.0e-4f);
    }

    @Test
    void machadoInterpolatesBetweenTableSteps() {
        float[] matrix = AvelColorModel.redGreenSimulation(RedGreen.PROTAN, 0.05f);

        assertArrayEquals(new float[] {0.9280835f, 0.091019f, -0.0191025f, 0.014671f}, new float[] {matrix[0], matrix[1], matrix[2], matrix[3]}, 1.0e-5f);
    }

    @Test
    void machadoClampsToDichromat() {
        float[] matrix = AvelColorModel.redGreenSimulation(RedGreen.PROTAN, 2.0f);

        assertEquals(0.152286f, matrix[0], 1.0e-6f);
        assertEquals(1.052583f, matrix[1], 1.0e-6f);
    }

    @Test
    void machadoKeepsWhite() {
        for (RedGreen type : RedGreen.values()) {
            for (float severity = 0.0f; severity <= 1.0f; severity += 0.25f) {
                assertArrayEquals(WHITE, AvelColorModel.multiply(AvelColorModel.redGreenSimulation(type, severity), WHITE), 1.0e-3f);
            }
        }
    }

    @Test
    void protanopeBarelySeesLConeStimulus() {
        float[] stimulus = AvelColorModel.coneIsolatingDirection(AvelColorModel.L_CONE, GREY);
        float[] seen = AvelColorModel.multiply(AvelColorModel.redGreenSimulation(RedGreen.PROTAN, 1.0f), stimulus);

        assertArrayEquals(new float[] {0.031726f, 0.023074f, -0.004037f}, seen, 1.0e-4f);
    }

    @Test
    void tritanopeSharesLAndMConeExcitation() {
        AvelColorModel.Observer tritanope = AvelColorModel.observer(profile(RedGreen.DEUTAN, 0.0f, 1.0f));
        for (float[] sample : SAMPLES) {
            float[] original = AvelColorModel.coneExcitation(sample);
            float[] seen = AvelColorModel.coneExcitation(tritanope.simulate(sample));

            assertEquals(original[0], seen[0], original[0] * 1.0e-4f);
            assertEquals(original[1], seen[1], original[1] * 1.0e-4f);
        }
    }

    @Test
    void tritanConfusionLineRunsAlongS() {
        AvelColorModel.Observer tritanope = AvelColorModel.observer(profile(RedGreen.DEUTAN, 0.0f, 1.0f));
        float[] sDirection = AvelColorModel.coneIsolatingDirection(AvelColorModel.S_CONE, GREY);
        float[] bluer = offset(GREY, sDirection, 0.04f);
        float[] bluest = offset(GREY, sDirection, 0.12f);

        assertArrayEquals(tritanope.simulate(bluer), tritanope.simulate(bluest), 1.0e-5f);
        assertArrayEquals(GREY, tritanope.simulate(offset(GREY, sDirection, -0.08f)), 1.0e-4f);
    }

    @Test
    void tritanKeepsNeutralAndAnchorWavelengths() {
        AvelColorModel.Observer tritanope = AvelColorModel.observer(profile(RedGreen.DEUTAN, 0.0f, 1.0f));
        for (double[] xyz : new double[][] {XYZ_485_NM, XYZ_660_NM}) {
            float[] anchor = linearRgb(xyz);

            assertArrayEquals(anchor, tritanope.simulate(anchor), 1.0e-4f);
        }
        assertArrayEquals(WHITE, tritanope.simulate(WHITE), 1.0e-4f);
    }

    @Test
    void tritanSeverityScalesLostSContrast() {
        float[] sDirection = AvelColorModel.coneIsolatingDirection(AvelColorModel.S_CONE, GREY);
        float[] stimulus = offset(GREY, sDirection, 0.1f);
        float grey = AvelColorModel.coneExcitation(GREY)[2];
        float half = AvelColorModel.coneExcitation(AvelColorModel.observer(profile(RedGreen.DEUTAN, 0.0f, 0.5f)).simulate(stimulus))[2];

        assertEquals(0.05f, half / grey - 1.0f, 1.0e-4f);
    }

    @Test
    void singleAxisKeepsItsPublishedModel() {
        float[] machado = AvelColorModel.redGreenSimulation(RedGreen.DEUTAN, 0.7f);
        AvelColorModel.Observer deutan = AvelColorModel.observer(profile(RedGreen.DEUTAN, 0.7f, 0.0f));
        for (float[] sample : SAMPLES) assertArrayEquals(AvelColorModel.multiply(machado, sample), deutan.simulate(sample), 1.0e-5f);
    }

    @Test
    void bothAxesLostLeaveOnlyLuminance() {
        AvelColorModel.Observer monochromat = AvelColorModel.observer(profile(RedGreen.PROTAN, 1.0f, 1.0f));
        for (float[] sample : SAMPLES) {
            float[] seen = monochromat.simulate(sample);

            assertEquals(seen[0], seen[1], 1.0e-5f);
            assertEquals(seen[1], seen[2], 1.0e-5f);
        }
    }

    @Test
    void combinedLossSeesLessChromaThanEitherAxis() {
        float[] green = {0.1f, 0.5f, 0.1f};
        float[] brown = {0.35f, 0.2f, 0.05f};
        double redGreenOnly = deltaE(AvelColorModel.observer(profile(RedGreen.DEUTAN, 0.8f, 0.0f)), green, brown);
        double combined = deltaE(AvelColorModel.observer(profile(RedGreen.DEUTAN, 0.8f, 0.6f)), green, brown);

        assertTrue(combined < redGreenOnly, () -> combined + " >= " + redGreenOnly);
    }

    @Test
    void dyePairsLieOnADichromatConfusionLine() {
        AvelColorModel.Observer typical = AvelColorModel.observer(profile(RedGreen.DEUTAN, 0.0f, 0.0f));
        AvelColorModel.Observer[] dichromats = {AvelColorModel.observer(profile(RedGreen.PROTAN, 1.0f, 0.0f)), AvelColorModel.observer(profile(RedGreen.DEUTAN, 1.0f, 0.0f)), AvelColorModel.observer(profile(RedGreen.DEUTAN, 0.0f, 1.0f))};
        for (AvelColorPair pair : AvelColorPair.values()) {
            float[][] colors = pair.equalLuminance(PAIR_NOISE);
            double seen = deltaE(typical, colors[0], colors[1]);
            double confused = Double.MAX_VALUE;
            for (AvelColorModel.Observer dichromat : dichromats) confused = Math.min(confused, deltaE(dichromat, colors[0], colors[1]));
            double least = confused;

            assertTrue(seen > 15.0, () -> pair + " differs by only " + seen);
            assertTrue(least < 0.3 * seen, () -> pair + " keeps " + least + " of " + seen);
        }
    }

    @Test
    void dyePairsDifferOnlyInHueUnderLuminanceNoise() {
        for (AvelColorPair pair : AvelColorPair.values()) {
            float[][] colors = pair.equalLuminance(PAIR_NOISE);

            assertEquals(AvelColorModel.luminance(colors[0]), AvelColorModel.luminance(colors[1]), 1.0e-5f);
            for (float[] color : colors) {
                for (float channel : color) assertTrue(channel * (1.0f + PAIR_NOISE) <= 1.0f + 1.0e-5f, () -> pair + " clips at " + channel);
            }
        }
    }

    @Test
    void simulatedObserversLineUpTheCapsAlongTheirConfusionAxis() {
        assertEquals(AvelColorArrangement.Type.NORMAL, AvelColorArrangement.score(arrangedBy(AvelColorModel.observer(profile(RedGreen.DEUTAN, 0.0f, 0.0f)))).type());
        assertEquals(AvelColorArrangement.Type.PROTAN, AvelColorArrangement.score(arrangedBy(AvelColorModel.observer(profile(RedGreen.PROTAN, 1.0f, 0.0f)))).type());
        assertEquals(AvelColorArrangement.Type.DEUTAN, AvelColorArrangement.score(arrangedBy(AvelColorModel.observer(profile(RedGreen.DEUTAN, 1.0f, 0.0f)))).type());
        assertEquals(AvelColorArrangement.Type.TRITAN, AvelColorArrangement.score(arrangedBy(AvelColorModel.observer(profile(RedGreen.DEUTAN, 0.0f, 1.0f)))).type());
    }

    @Test
    void perfectCapOrderMatchesTheNormalReferenceOfVingrysAndKingSmith() {
        AvelColorArrangement.Result result = AvelColorArrangement.score(AvelColorArrangement.normalOrder());

        assertEquals(9.234, result.majorRadius(), 0.01);
        assertEquals(62.0, result.angle(), 0.5);
    }

    @Test
    void classicProtanCrossingsScoreAsProtanWithAHighConfusionIndex() {
        AvelColorArrangement.Result result = AvelColorArrangement.score(new int[] {15, 1, 14, 2, 13, 3, 12, 4, 11, 5, 10, 6, 9, 7, 8});

        assertEquals(AvelColorArrangement.Type.PROTAN, result.type());
        assertTrue(result.confusionIndex() > 3.0, () -> "confusion index " + result.confusionIndex());
    }

    @Test
    void lostAxesCarryNoLuminance() {
        AvelColorModel.Correction correction = AvelColorModel.correction(profile(RedGreen.PROTAN, 1.0f, 1.0f));
        for (AvelColorModel.Axes axes : new AvelColorModel.Axes[] {correction.redGreen(), correction.blueYellow()}) {
            assertEquals(0.0f, dot(axes.lost(), AvelColorModel.LUMA), 1.0e-4f);
            assertEquals(0.0f, dot(axes.lost(), axes.carrier()), 1.0e-4f);
        }
    }

    @Test
    void deutanLossMovesToBlueYellow() {
        AvelColorModel.Axes axes = AvelColorModel.correction(profile(RedGreen.DEUTAN, 1.0f, 0.0f)).redGreen();

        assertArrayEquals(new float[] {0.95612f, -0.28905f, 0.04790f}, axes.lost(), 1.0e-3f);
        assertArrayEquals(new float[] {-0.07354f, -0.07851f, 0.99420f}, axes.carrier(), 1.0e-3f);
    }

    @Test
    void blueYellowLossMovesToRedGreen() {
        AvelColorModel.Axes axes = AvelColorModel.correction(profile(RedGreen.DEUTAN, 0.0f, 1.0f)).blueYellow();
        float[] carrierCones = AvelColorModel.coneExcitation(axes.carrier());

        assertTrue(axes.lost()[2] > 0.0f);
        assertTrue(Math.abs(carrierCones[0] - carrierCones[1]) > Math.abs(carrierCones[2]));
    }

    @Test
    void monochromatGetsLightnessOnly() {
        AvelColorModel.Correction correction = AvelColorModel.correction(profile(RedGreen.DEUTAN, 1.0f, 1.0f));

        assertArrayEquals(new float[] {0.0f, 0.0f}, correction.carrierGains(), 1.0e-6f);
        assertTrue(correction.lightnessGains()[0] > 0.0f && correction.lightnessGains()[1] > 0.0f);
    }

    @Test
    void carrierShrinksWithTheOtherAxis() {
        float healthy = AvelColorModel.correction(profile(RedGreen.DEUTAN, 0.8f, 0.0f).withMethod(Method.COLOR)).carrierGains()[0];
        float weakened = AvelColorModel.correction(profile(RedGreen.DEUTAN, 0.8f, 0.6f).withMethod(Method.COLOR)).carrierGains()[0];

        assertEquals(0.4f, weakened / healthy, 1.0e-5f);
    }

    @Test
    void recommendedMethodFollowsSidorchuk() {
        assertEquals(Method.LIGHTNESS, Method.recommendedFor(RedGreen.DEUTAN, 1.0f, 0.0f));
        assertEquals(Method.COLOR, Method.recommendedFor(RedGreen.PROTAN, 1.0f, 0.0f));
        assertEquals(Method.COLOR, Method.recommendedFor(RedGreen.DEUTAN, 0.0f, 1.0f));
        assertEquals(Method.BOTH, Method.recommendedFor(RedGreen.DEUTAN, 0.5f, 0.5f));
    }

    @Test
    void legacyTritanConfigBecomesBlueYellow() {
        AvelColorProfile profile = AvelColorProfile.fromConfig("tritan", 0.6f, 0.0f, Method.COLOR, 1.0f, true);

        assertEquals(0.0f, profile.redGreen());
        assertEquals(0.6f, profile.blueYellow(), 1.0e-6f);
        assertEquals(AvelColorProfile.Deficiency.TRITAN, profile.dominant());
    }

    @Test
    void protanFromLCeiling() {
        AvelColorDiagnosis diagnosis = AvelColorDiagnosis.of(new Measurement(0.27, 0.27), new Measurement(0.02, 0.22), new Measurement(0.05, 1.0), ExpressVotes.NONE);

        assertEquals(RedGreen.PROTAN, diagnosis.redGreenType());
        assertEquals(1.0f, diagnosis.redGreen(), 1.0e-6f);
        assertEquals(0.0f, diagnosis.blueYellow());
    }

    @Test
    void expressVotesBreakTie() {
        Measurement both = new Measurement(0.05, 0.25);
        AvelColorDiagnosis diagnosis = AvelColorDiagnosis.of(both, both, new Measurement(0.05, 1.0), new ExpressVotes(6, 1, 1));

        assertEquals(RedGreen.PROTAN, diagnosis.redGreenType());
        assertEquals(0.362797f, diagnosis.redGreen(), 1.0e-4f);
    }

    @Test
    void originalVoteVeto() {
        AvelColorDiagnosis diagnosis = AvelColorDiagnosis.of(new Measurement(0.05, 0.25), new Measurement(0.03, 0.25), new Measurement(0.05, 1.0), new ExpressVotes(1, 1, 6));

        assertEquals(false, diagnosis.hasLoss());
    }

    @Test
    void normalThresholds() {
        AvelColorDiagnosis diagnosis = AvelColorDiagnosis.of(new Measurement(0.026, 0.27), new Measurement(0.015, 0.22), new Measurement(0.06, 1.0), ExpressVotes.NONE);

        assertEquals(false, diagnosis.hasLoss());
        assertEquals(0.10081f, diagnosis.lSeverity(), 1.0e-4f);
    }

    @Test
    void tritanFromBlueLoss() {
        AvelColorDiagnosis diagnosis = AvelColorDiagnosis.of(new Measurement(0.02, 0.25), new Measurement(0.02, 0.25), new Measurement(0.3, 1.0), ExpressVotes.NONE);

        assertEquals(0.0f, diagnosis.redGreen());
        assertEquals(0.5981f, diagnosis.blueYellow(), 1.0e-4f);
    }

    @Test
    void combinedLossKeepsBothAxes() {
        AvelColorDiagnosis diagnosis = AvelColorDiagnosis.of(new Measurement(0.03, 0.25), new Measurement(0.18, 0.25), new Measurement(0.4, 1.0), ExpressVotes.NONE);
        AvelColorProfile profile = diagnosis.profile();

        assertEquals(RedGreen.DEUTAN, profile.redGreenType());
        assertTrue(profile.redGreen() > 0.8f);
        assertTrue(profile.blueYellow() > 0.6f);
        assertEquals(Method.BOTH, profile.method());
    }

    private static int[] arrangedBy(AvelColorModel.Observer observer) {
        List<Integer> left = new ArrayList<>();
        for (int cap = 1; cap <= AvelColorArrangement.CAPS; cap++) left.add(cap);
        int[] order = new int[AvelColorArrangement.CAPS];
        int last = 0;
        for (int position = 0; position < order.length; position++) {
            int previous = last;
            int nearest = left.stream().min(Comparator.comparingDouble(cap -> deltaE(observer, AvelColorArrangement.capColor(previous), AvelColorArrangement.capColor(cap)))).orElseThrow();
            left.remove(Integer.valueOf(nearest));
            order[position] = nearest;
            last = nearest;
        }
        return order;
    }

    private static AvelColorProfile profile(RedGreen type, float redGreen, float blueYellow) {
        return AvelColorProfile.recommended(type, redGreen, blueYellow, AvelColorProfile.DEFAULT_STRENGTH);
    }

    private static float[] offset(float[] base, float[] direction, float amount) {
        return new float[] {base[0] + direction[0] * amount, base[1] + direction[1] * amount, base[2] + direction[2] * amount};
    }

    private static float[] linearRgb(double[] xyz) {
        float[] rgb = new float[3];
        for (int row = 0; row < 3; row++) rgb[row] = (float) (LINEAR_RGB_OF_XYZ[row * 3] * xyz[0] + LINEAR_RGB_OF_XYZ[row * 3 + 1] * xyz[1] + LINEAR_RGB_OF_XYZ[row * 3 + 2] * xyz[2]);
        return rgb;
    }

    private static double deltaE(AvelColorModel.Observer observer, float[] first, float[] second) {
        double[] a = lab(observer.simulate(first));
        double[] b = lab(observer.simulate(second));
        return Math.sqrt((a[0] - b[0]) * (a[0] - b[0]) + (a[1] - b[1]) * (a[1] - b[1]) + (a[2] - b[2]) * (a[2] - b[2]));
    }

    private static double[] lab(float[] linearRgb) {
        double[] f = new double[3];
        for (int row = 0; row < 3; row++) {
            double white = XYZ_OF_LINEAR_RGB[row * 3] + XYZ_OF_LINEAR_RGB[row * 3 + 1] + XYZ_OF_LINEAR_RGB[row * 3 + 2];
            double ratio = (XYZ_OF_LINEAR_RGB[row * 3] * linearRgb[0] + XYZ_OF_LINEAR_RGB[row * 3 + 1] * linearRgb[1] + XYZ_OF_LINEAR_RGB[row * 3 + 2] * linearRgb[2]) / white;
            f[row] = ratio > 216.0 / 24389.0 ? Math.cbrt(ratio) : ratio * 24389.0 / 3132.0 + 4.0 / 29.0;
        }
        return new double[] {116.0 * f[1] - 16.0, 500.0 * (f[0] - f[1]), 200.0 * (f[1] - f[2])};
    }

    private static float dot(float[] a, float[] b) {
        return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
    }
}
