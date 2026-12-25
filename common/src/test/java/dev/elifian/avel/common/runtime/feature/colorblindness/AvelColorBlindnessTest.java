package dev.elifian.avel.common.runtime.feature.colorblindness;

import dev.elifian.avel.common.config.AvelColorProfile;
import dev.elifian.avel.common.config.AvelColorProfile.RedGreen;
import dev.elifian.avel.common.runtime.feature.colorblindness.AvelColorDiagnosis.ExpressVotes;
import dev.elifian.avel.common.runtime.feature.colorblindness.AvelColorDiagnosis.Measurement;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import net.minecraft.util.Mth;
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
    private static final float DARK_FLOOR = 0.05f;
    private static final float LIGHTEN_ONSET = 0.03f;
    private static final float SHIFT_ONSET = 0.02f;
    private static final float WHITE_ONSET = 0.05f;
    private static final float[][] PICKER_ROWS = {{1.0f, 1.0f}, {0.5f, 1.0f}, {1.0f, 0.5f}, {0.5f, 0.5f}};
    private static final int PICKER_WINDOW = 10;
    private static final double PICKER_STEP = 8.0;
    private static final int PICKER_CLOSEST = 40;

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
    void lostAxesAndCarriersCarryNoLuminance() {
        AvelColorModel.Correction correction = AvelColorModel.correction(profile(RedGreen.PROTAN, 1.0f, 1.0f));
        for (AvelColorModel.Correction.Axis axis : new AvelColorModel.Correction.Axis[] {correction.redGreen(), correction.blueYellow()}) {
            assertEquals(0.0f, dot(axis.lost(), AvelColorModel.LUMA), 1.0e-4f);
            assertEquals(0.0f, dot(axis.carrier(), AvelColorModel.LUMA), 1.0e-4f);
        }
    }

    @Test
    void correctionSeparatesTheColorPicker() {
        AvelColorProfile protan = profile(RedGreen.PROTAN, 1.0f, 0.0f);
        AvelColorProfile deutan = profile(RedGreen.DEUTAN, 1.0f, 0.0f);
        AvelColorProfile mildProtan = profile(RedGreen.PROTAN, 0.8f, 0.0f);
        AvelColorProfile mildDeutan = profile(RedGreen.DEUTAN, 0.8f, 0.0f);
        // The last two pick the wrong type, which the test can do near the protan-deutan line.
        AvelColorProfile[][] profileAndObserver = {{mildProtan, mildProtan}, {protan, protan}, {mildDeutan, mildDeutan}, {deutan, deutan}, {protan, deutan}, {deutan, protan}};
        for (AvelColorProfile[] pair : profileAndObserver) {
            AvelColorModel.Correction correction = AvelColorModel.correction(pair[0]);
            AvelColorModel.Observer observer = AvelColorModel.observer(pair[1]);
            float[][] picker = picker();
            float[][] corrected = new float[picker.length][];
            for (int index = 0; index < picker.length; index++) corrected[index] = corrected(correction, picker[index]);
            double closestBefore = closestSteps(observer, picker, picker);
            double closestAfter = closestSteps(observer, picker, corrected);
            double violetBefore = deltaE(observer, picker[255], picker[296]);
            double violetAfter = deltaE(observer, corrected[255], corrected[296]);

            assertTrue(closestAfter >= 1.1 * closestBefore, () -> pair[0] + " seen as " + pair[1] + " keeps the closest hue steps at " + closestAfter + " from " + closestBefore);
            assertTrue(violetAfter > 1.15 * violetBefore, () -> pair[0] + " seen as " + pair[1] + " keeps blue-violet at " + violetAfter + " from " + violetBefore);
        }
    }

    @Test
    void correctionKeepsDyesTheObserverTellsApart() {
        // Red and green concrete as the built-in pack shows them, and the redstone and emerald ore spots: lightness with one sign everywhere merged both.
        float[][] concrete = {AvelColorModel.toLinear(new float[] {186 / 255.0f, 51 / 255.0f, 47 / 255.0f}), AvelColorModel.toLinear(new float[] {133 / 255.0f, 150 / 255.0f, 56 / 255.0f})};
        float[][] ore = {AvelColorModel.toLinear(new float[] {211 / 255.0f, 86 / 255.0f, 86 / 255.0f}), AvelColorModel.toLinear(new float[] {92 / 255.0f, 192 / 255.0f, 117 / 255.0f})};
        for (float severity : new float[] {0.8f, 1.0f}) {
            assertKeepsApart(profile(RedGreen.DEUTAN, severity, 0.0f), concrete);
            assertKeepsApart(profile(RedGreen.PROTAN, severity, 0.0f), ore);
        }
    }

    private static void assertKeepsApart(AvelColorProfile profile, float[][] pair) {
        AvelColorModel.Correction correction = AvelColorModel.correction(profile);
        AvelColorModel.Observer observer = AvelColorModel.observer(profile);
        double before = deltaE(observer, pair[0], pair[1]);
        double after = deltaE(observer, corrected(correction, pair[0]), corrected(correction, pair[1]));

        assertTrue(after >= 0.75 * before, () -> profile + " brings the pair from " + before + " to " + after);
    }

    @Test
    void correctionKeepsTheHueBarSmooth() {
        // A hard clip at the display top or at zero shows as a crease or a stripe across a smooth ramp, at the yellow end of the bar first.
        float[][] bar = Arrays.copyOf(picker(), 360);
        double[] plain = roughness(bar);
        for (AvelColorProfile profile : new AvelColorProfile[] {profile(RedGreen.PROTAN, 0.8f, 0.0f), profile(RedGreen.PROTAN, 1.0f, 0.0f), profile(RedGreen.DEUTAN, 0.8f, 0.0f), profile(RedGreen.DEUTAN, 1.0f, 0.0f), profile(RedGreen.DEUTAN, 0.0f, 1.0f)}) {
            AvelColorModel.Correction correction = AvelColorModel.correction(profile);
            float[][] corrected = new float[bar.length][];
            for (int hue = 0; hue < bar.length; hue++) corrected[hue] = corrected(correction, bar[hue]);
            double[] rough = roughness(corrected);

            assertTrue(rough[0] <= 2.5 * plain[0], () -> profile + " bends a channel by " + rough[0] + " levels per degree squared against " + plain[0]);
            assertTrue(rough[1] <= 1.3 * plain[1], () -> profile + " bends lightness by " + rough[1] + " against " + plain[1]);
        }
    }

    /** Largest second difference along a closed 1 degree hue bar: of the encoded channels in 0-255 levels, and of L*. */
    private static double[] roughness(float[][] bar) {
        double channels = 0.0;
        double lightness = 0.0;
        for (int hue = 0; hue < bar.length; hue++) {
            float[] previous = AvelColorModel.toEncoded(bar[hue]);
            float[] current = AvelColorModel.toEncoded(bar[(hue + 1) % bar.length]);
            float[] next = AvelColorModel.toEncoded(bar[(hue + 2) % bar.length]);
            for (int channel = 0; channel < 3; channel++) channels = Math.max(channels, 255.0 * Math.abs(next[channel] - 2.0 * current[channel] + previous[channel]));
            lightness = Math.max(lightness, Math.abs(lab(bar[(hue + 2) % bar.length])[0] - 2.0 * lab(bar[(hue + 1) % bar.length])[0] + lab(bar[hue])[0]));
        }
        return new double[] {channels, lightness};
    }

    @Test
    void correctionLeavesGreysAlone() {
        for (AvelColorProfile profile : new AvelColorProfile[] {profile(RedGreen.PROTAN, 1.0f, 0.0f), profile(RedGreen.DEUTAN, 0.8f, 0.6f), profile(RedGreen.DEUTAN, 0.0f, 1.0f)}) {
            AvelColorModel.Correction correction = AvelColorModel.correction(profile);
            for (float level : new float[] {0.0f, 0.05f, 0.3f, 1.0f}) {
                float[] grey = {level, level, level};
                assertArrayEquals(grey, corrected(correction, grey), 1.0e-5f, () -> profile + " moves grey " + level);
            }
        }
    }

    @Test
    void noLossOrNoStrengthChangesNothing() {
        AvelColorModel.Correction typical = AvelColorModel.correction(profile(RedGreen.DEUTAN, 0.0f, 0.0f));
        AvelColorModel.Correction weightless = AvelColorModel.correction(profile(RedGreen.PROTAN, 1.0f, 0.6f).withStrength(0.0f));
        for (float[] sample : SAMPLES) {
            assertArrayEquals(sample, corrected(typical, sample), 1.0e-5f);
            assertArrayEquals(sample, corrected(weightless, sample), 1.0e-5f);
        }
    }

    @Test
    void legacyTritanConfigBecomesBlueYellow() {
        AvelColorProfile profile = AvelColorProfile.fromConfig("tritan", 0.6f, 0.0f, 1.0f, true);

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

    /** Picker colours in linear RGB, 360 hues per row of {@link #PICKER_ROWS}; the first row is the hue bar, indexed by degree. */
    private static float[][] picker() {
        float[][] picker = new float[PICKER_ROWS.length * 360][];
        for (int row = 0; row < PICKER_ROWS.length; row++) {
            float saturation = PICKER_ROWS[row][0];
            float value = PICKER_ROWS[row][1];
            for (int hue = 0; hue < 360; hue++) {
                float[] pure = hsv(hue);
                float[] encoded = new float[3];
                for (int channel = 0; channel < 3; channel++) encoded[channel] = value * (1.0f - saturation + saturation * pure[channel]);
                picker[row * 360 + hue] = AvelColorModel.toLinear(encoded);
            }
        }
        return picker;
    }

    /** Mean distance the observer sees across the {@link #PICKER_CLOSEST} closest picker steps of {@link #PICKER_WINDOW} degrees that a typical eye tells apart. */
    private static double closestSteps(AvelColorModel.Observer observer, float[][] picker, float[][] shown) {
        AvelColorModel.Observer typical = AvelColorModel.observer(profile(RedGreen.DEUTAN, 0.0f, 0.0f));
        List<Double> distances = new ArrayList<>();
        for (int index = 0; index < picker.length; index++) {
            int next = index - index % 360 + (index % 360 + PICKER_WINDOW) % 360;
            if (deltaE(typical, picker[index], picker[next]) >= PICKER_STEP) distances.add(deltaE(observer, shown[index], shown[next]));
        }
        return distances.stream().sorted().limit(PICKER_CLOSEST).mapToDouble(Double::doubleValue).average().orElseThrow();
    }

    /** Mirrors {@code colorCorrect} in {@code runtime/color/correction.glsl}. */
    private static float[] corrected(AvelColorModel.Correction correction, float[] linear) {
        AvelColorModel.Observer observer = correction.observer();
        AvelColorModel.Correction.Axis redGreen = correction.redGreen();
        AvelColorModel.Correction.Axis blueYellow = correction.blueYellow();
        float[] redGreenSeen = AvelColorModel.multiply(observer.redGreen(), linear);
        float[] tritanSeen = observer.blueYellow(redGreenSeen);
        float tritanLuma = dot(tritanSeen, AvelColorModel.LUMA);
        float[] seenChroma = new float[3];
        float redGreenLost = 0.0f;
        float blueYellowLost = 0.0f;
        for (int channel = 0; channel < 3; channel++) {
            float combinedError = (tritanSeen[channel] - tritanLuma) * observer.combinedLoss();
            seenChroma[channel] = tritanSeen[channel] - combinedError;
            redGreenLost += (linear[channel] - redGreenSeen[channel] + combinedError) * redGreen.lost()[channel];
            blueYellowLost += (redGreenSeen[channel] - tritanSeen[channel] + combinedError) * blueYellow.lost()[channel];
        }
        float seenLuma = dot(seenChroma, AvelColorModel.LUMA);
        for (int channel = 0; channel < 3; channel++) seenChroma[channel] -= seenLuma;
        float scale = Math.max(linear[0], Math.max(linear[1], linear[2])) + DARK_FLOOR;
        float lightness = lightness(linear);
        float[] redGreenTerms = {1.0f, lightness, dot(seenChroma, redGreen.carrier()) / scale};
        float[] blueYellowTerms = {1.0f, lightness, dot(seenChroma, blueYellow.carrier()) / scale};
        float lighten = easeIn((redGreenLost * dot(redGreen.lightness(), redGreenTerms) + blueYellowLost * dot(blueYellow.lightness(), blueYellowTerms)) / scale, LIGHTEN_ONSET);
        float redGreenShift = easeIn(redGreenLost * dot(redGreen.shift(), redGreenTerms), SHIFT_ONSET);
        float blueYellowShift = easeIn(blueYellowLost * dot(blueYellow.shift(), blueYellowTerms), SHIFT_ONSET);
        float[] lightened = lighten(linear, lighten);
        float[] shifted = new float[3];
        for (int channel = 0; channel < 3; channel++) {
            float shift = redGreenShift * redGreen.carrier()[channel] + blueYellowShift * blueYellow.carrier()[channel];
            float floored = Math.max(lightened[channel], 1.0e-6f);
            shifted[channel] = shift >= 0.0f ? lightened[channel] + shift : floored * (float) Math.exp(shift / floored);
        }
        return fitDisplay(shifted);
    }

    private static float easeIn(float x, float onset) {
        return x - onset * (float) Math.tanh(x / onset);
    }

    private static float[] lighten(float[] linear, float lighten) {
        float exp = (float) Math.exp(lighten);
        if (lighten <= 0.0f) return new float[] {linear[0] * exp, linear[1] * exp, linear[2] * exp};
        float peak = Math.max(linear[0], Math.max(linear[1], linear[2]));
        float headroom = Math.max(1.0f - peak, 1.0e-6f);
        float lifted = peak + headroom * (1.0f - (float) Math.exp(-peak * (exp - 1.0f) / headroom));
        float factor = lifted / Math.max(peak, 1.0e-6f);
        float[] kneed = {linear[0] * factor, linear[1] * factor, linear[2] * factor};
        float withheld = dot(linear, AvelColorModel.LUMA) * exp - dot(kneed, AvelColorModel.LUMA);
        float white = Mth.clamp(easeIn(Math.max(withheld, 0.0f), WHITE_ONSET), 0.0f, 1.0f);
        return new float[] {kneed[0] + (1.0f - kneed[0]) * white, kneed[1] + (1.0f - kneed[1]) * white, kneed[2] + (1.0f - kneed[2]) * white};
    }

    private static float lightness(float[] linear) {
        float luma = dot(linear, AvelColorModel.LUMA);
        return (luma > 0.008856f ? 1.16f * (float) Math.cbrt(luma) - 0.16f : 9.033f * luma) - 0.5f;
    }

    private static float[] fitDisplay(float[] linear) {
        float peak = Math.max(linear[0], Math.max(linear[1], linear[2]));
        if (peak <= 1.0f) return linear;
        return new float[] {linear[0] / peak, linear[1] / peak, linear[2] / peak};
    }

    private static float[] hsv(int hue) {
        float sector = hue % 360 / 60.0f;
        float rising = sector - (int) sector;
        return switch ((int) sector) {
            case 0 -> new float[] {1.0f, rising, 0.0f};
            case 1 -> new float[] {1.0f - rising, 1.0f, 0.0f};
            case 2 -> new float[] {0.0f, 1.0f, rising};
            case 3 -> new float[] {0.0f, 1.0f - rising, 1.0f};
            case 4 -> new float[] {rising, 0.0f, 1.0f};
            default -> new float[] {1.0f, 0.0f, 1.0f - rising};
        };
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
