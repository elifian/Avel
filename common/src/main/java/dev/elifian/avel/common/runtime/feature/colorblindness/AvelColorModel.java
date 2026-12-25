package dev.elifian.avel.common.runtime.feature.colorblindness;

import dev.elifian.avel.common.config.AvelColorProfile;
import net.minecraft.util.Mth;

public final class AvelColorModel {
    public static final int L_CONE = 0;
    public static final int M_CONE = 1;
    public static final int S_CONE = 2;
    public static final float[] LUMA = {0.2126f, 0.7152f, 0.0722f};

    private static final int SEVERITY_STEPS = 10;
    private static final int POWER_ITERATIONS = 64;
    // Lightness exponent and carrier shift per unit of lost signal, as weights of (1, L* - 0.5, seen carrier chroma); see Correction.Axis.
    // Fitted against CIE76 distances seen by protan and deutan observers, either type corrected for the other included, on the vanilla dye, ore
    // and flower colours, the dyes as the built-in pack shows them, 10 degree steps of the hue circle and 1500 block and item textures: as much
    // separation of confused colours as keeps pairs the observer already tells apart above 10 and within a quarter of their distance. The fit
    // includes the eased display top and shift onset of correction.glsl; without them the weights draw kinks across a hue bar.
    private static final float[] RED_GREEN_LIGHTNESS = {0.40f, 0.13f, 0.70f};
    private static final float[] RED_GREEN_SHIFT = {0.05f, -0.17f, 0.20f};
    private static final float[] BLUE_YELLOW_LIGHTNESS = {0.14f, -0.26f, -0.46f};
    private static final float[] BLUE_YELLOW_SHIFT = {-0.05f, 0.12f, 0.15f};
    private static final double[] LMS_OF_LINEAR_RGB = {17.8824, 43.5161, 4.11935, 3.45565, 27.1554, 3.86714, 0.0299566, 0.184309, 1.46709};
    private static final double[] LINEAR_RGB_OF_LMS = inverse(LMS_OF_LINEAR_RGB);
    private static final double[] LINEAR_RGB_OF_XYZ = {3.2404542, -1.5371385, -0.4985314, -0.9692660, 1.8760108, 0.0415560, 0.0556434, -0.2040259, 1.0572252};
    private static final double[] XYZ_485_NM = {0.05699, 0.16987, 0.5864};
    private static final double[] XYZ_660_NM = {0.16161, 0.061, 0.00001};
    private static final float[][] PROTAN = {{1.000000f, 0.000000f, -0.000000f, 0.000000f, 1.000000f, 0.000000f, -0.000000f, -0.000000f, 1.000000f}, {0.856167f, 0.182038f, -0.038205f, 0.029342f, 0.955115f, 0.015544f, -0.002880f, -0.001563f, 1.004443f}, {0.734766f, 0.334872f, -0.069637f, 0.051840f, 0.919198f, 0.028963f, -0.004928f, -0.004209f, 1.009137f}, {0.630323f, 0.465641f, -0.095964f, 0.069181f, 0.890046f, 0.040773f, -0.006308f, -0.007724f, 1.014032f}, {0.539009f, 0.579343f, -0.118352f, 0.082546f, 0.866121f, 0.051332f, -0.007136f, -0.011959f, 1.019095f}, {0.458064f, 0.679578f, -0.137642f, 0.092785f, 0.846313f, 0.060902f, -0.007494f, -0.016807f, 1.024301f}, {0.385450f, 0.769005f, -0.154455f, 0.100526f, 0.829802f, 0.069673f, -0.007442f, -0.022190f, 1.029632f}, {0.319627f, 0.849633f, -0.169261f, 0.106241f, 0.815969f, 0.077790f, -0.007025f, -0.028051f, 1.035076f}, {0.259411f, 0.923008f, -0.182420f, 0.110296f, 0.804340f, 0.085364f, -0.006276f, -0.034346f, 1.040622f}, {0.203876f, 0.990338f, -0.194214f, 0.112975f, 0.794542f, 0.092483f, -0.005222f, -0.041043f, 1.046265f}, {0.152286f, 1.052583f, -0.204868f, 0.114503f, 0.786281f, 0.099216f, -0.003882f, -0.048116f, 1.051998f}};
    private static final float[][] DEUTAN = {{1.000000f, 0.000000f, -0.000000f, 0.000000f, 1.000000f, 0.000000f, -0.000000f, -0.000000f, 1.000000f}, {0.866435f, 0.177704f, -0.044139f, 0.049567f, 0.939063f, 0.011370f, -0.003453f, 0.007233f, 0.996220f}, {0.760729f, 0.319078f, -0.079807f, 0.090568f, 0.889315f, 0.020117f, -0.006027f, 0.013325f, 0.992702f}, {0.675425f, 0.433850f, -0.109275f, 0.125303f, 0.847755f, 0.026942f, -0.007950f, 0.018572f, 0.989378f}, {0.605511f, 0.528560f, -0.134071f, 0.155318f, 0.812366f, 0.032316f, -0.009376f, 0.023176f, 0.986200f}, {0.547494f, 0.607765f, -0.155259f, 0.181692f, 0.781742f, 0.036566f, -0.010410f, 0.027275f, 0.983136f}, {0.498864f, 0.674741f, -0.173604f, 0.205199f, 0.754872f, 0.039929f, -0.011131f, 0.030969f, 0.980162f}, {0.457771f, 0.731899f, -0.189670f, 0.226409f, 0.731012f, 0.042579f, -0.011595f, 0.034333f, 0.977261f}, {0.422823f, 0.781057f, -0.203881f, 0.245752f, 0.709602f, 0.044646f, -0.011843f, 0.037423f, 0.974421f}, {0.392952f, 0.823610f, -0.216562f, 0.263559f, 0.690210f, 0.046232f, -0.011910f, 0.040281f, 0.971630f}, {0.367322f, 0.860646f, -0.227968f, 0.280085f, 0.672501f, 0.047413f, -0.011820f, 0.042940f, 0.968881f}};
    private static final float[] IDENTITY = PROTAN[0];
    private static final double[] NEUTRAL_LMS = multiply(LMS_OF_LINEAR_RGB, new double[] {1.0, 1.0, 1.0});
    private static final double[] TRITAN_BLUE_ANCHOR = multiply(LMS_OF_LINEAR_RGB, multiply(LINEAR_RGB_OF_XYZ, XYZ_485_NM));
    private static final double[] TRITAN_RED_ANCHOR = multiply(LMS_OF_LINEAR_RGB, multiply(LINEAR_RGB_OF_XYZ, XYZ_660_NM));
    private static final float[] TRITAN_BLUE_SIDE = tritanProjection(TRITAN_BLUE_ANCHOR);
    private static final float[] TRITAN_RED_SIDE = tritanProjection(TRITAN_RED_ANCHOR);
    private static final float[] TRITAN_SPLIT = tritanSplit();
    private static final float[] PROTAN_LOST = lostAxis(errorCovariance(PROTAN[SEVERITY_STEPS]), L_CONE);
    private static final float[] DEUTAN_LOST = lostAxis(errorCovariance(DEUTAN[SEVERITY_STEPS]), L_CONE);
    private static final float[] BLUE_YELLOW_LOST = lostAxis(add(errorCovariance(TRITAN_BLUE_SIDE), errorCovariance(TRITAN_RED_SIDE)), S_CONE);
    private static final float[] PROTAN_CARRIER = carrier(PROTAN_LOST, S_CONE);
    private static final float[] DEUTAN_CARRIER = carrier(DEUTAN_LOST, S_CONE);
    private static final float[] BLUE_YELLOW_CARRIER = carrier(BLUE_YELLOW_LOST, L_CONE);

    private AvelColorModel() {
    }

    public static float[] redGreenSimulation(AvelColorProfile.RedGreen type, float severity) {
        float[][] table = type == AvelColorProfile.RedGreen.PROTAN ? PROTAN : DEUTAN;
        float position = Mth.clamp(severity, 0.0f, 1.0f) * SEVERITY_STEPS;
        int lower = Math.min(SEVERITY_STEPS - 1, (int) position);
        float weight = position - lower;
        float[] matrix = new float[9];
        for (int index = 0; index < matrix.length; index++) {
            matrix[index] = table[lower][index] + (table[lower + 1][index] - table[lower][index]) * weight;
        }
        return matrix;
    }

    public static Observer observer(AvelColorProfile profile) {
        float[] redGreen = profile.redGreen() > 0.0f ? redGreenSimulation(profile.redGreenType(), profile.redGreen()) : IDENTITY.clone();
        return new Observer(redGreen, towardIdentity(TRITAN_BLUE_SIDE, profile.blueYellow()), towardIdentity(TRITAN_RED_SIDE, profile.blueYellow()), TRITAN_SPLIT.clone(), profile.redGreen() * profile.blueYellow());
    }

    public static Correction correction(AvelColorProfile profile) {
        boolean isProtan = profile.redGreenType() == AvelColorProfile.RedGreen.PROTAN;
        float strength = profile.strength();
        // A carrier shift only reaches the observer as far as the other axis still works.
        Correction.Axis redGreen = new Correction.Axis(isProtan ? PROTAN_LOST : DEUTAN_LOST, isProtan ? PROTAN_CARRIER : DEUTAN_CARRIER, scale(RED_GREEN_LIGHTNESS, strength), scale(RED_GREEN_SHIFT, strength * (1.0f - profile.blueYellow())));
        Correction.Axis blueYellow = new Correction.Axis(BLUE_YELLOW_LOST, BLUE_YELLOW_CARRIER, scale(BLUE_YELLOW_LIGHTNESS, strength), scale(BLUE_YELLOW_SHIFT, strength * (1.0f - profile.redGreen())));
        return new Correction(observer(profile), redGreen, blueYellow);
    }

    public static float[] coneIsolatingDirection(int cone, float[] background) {
        double[] lms = multiply(LMS_OF_LINEAR_RGB, background);
        float[] direction = new float[3];
        for (int row = 0; row < 3; row++) direction[row] = (float) (LINEAR_RGB_OF_LMS[row * 3 + cone] * lms[cone]);
        return direction;
    }

    public static float maxConeContrast(float[] direction, float[] background, float ceiling) {
        float max = Float.MAX_VALUE;
        for (int channel = 0; channel < 3; channel++) {
            if (direction[channel] > 0.0f) max = Math.min(max, (ceiling - background[channel]) / direction[channel]);
            else if (direction[channel] < 0.0f) max = Math.min(max, background[channel] / -direction[channel]);
        }
        return max;
    }

    public static float[] coneExcitation(float[] linearRgb) {
        double[] lms = multiply(LMS_OF_LINEAR_RGB, linearRgb);
        return new float[] {(float) lms[0], (float) lms[1], (float) lms[2]};
    }

    public static float[] toLinear(float[] encoded) {
        float[] linear = new float[3];
        for (int channel = 0; channel < 3; channel++) {
            linear[channel] = encoded[channel] <= 0.04045f ? encoded[channel] / 12.92f : (float) Math.pow((encoded[channel] + 0.055) / 1.055, 2.4);
        }
        return linear;
    }

    public static float[] toEncoded(float[] linear) {
        float[] encoded = new float[3];
        for (int channel = 0; channel < 3; channel++) {
            encoded[channel] = linear[channel] <= 0.0031308f ? linear[channel] * 12.92f : (float) (1.055 * Math.pow(linear[channel], 1.0 / 2.4) - 0.055);
        }
        return encoded;
    }

    public static float[] linearOfXyz(double[] xyz) {
        return toFloats(multiply(LINEAR_RGB_OF_XYZ, xyz));
    }

    public static float luminance(float[] linearRgb) {
        return LUMA[0] * linearRgb[0] + LUMA[1] * linearRgb[1] + LUMA[2] * linearRgb[2];
    }

    private static float[] tritanProjection(double[] anchor) {
        double[] normal = cross(NEUTRAL_LMS, anchor);
        double[] projection = {1.0, 0.0, 0.0, 0.0, 1.0, 0.0, -normal[0] / normal[2], -normal[1] / normal[2], 0.0};
        return toFloats9(multiply3(LINEAR_RGB_OF_LMS, multiply3(projection, LMS_OF_LINEAR_RGB)));
    }

    private static float[] tritanSplit() {
        double[] split = cross(NEUTRAL_LMS, new double[] {0.0, 0.0, 1.0});
        if (dot(split, TRITAN_BLUE_ANCHOR) < 0.0) split = scale(split, -1.0);
        double[] splitRgb = new double[3];
        for (int column = 0; column < 3; column++) {
            for (int row = 0; row < 3; row++) splitRgb[column] += LMS_OF_LINEAR_RGB[row * 3 + column] * split[row];
        }
        return toFloats(normalized(splitRgb));
    }

    private static float[] towardIdentity(float[] matrix, float severity) {
        float[] blended = new float[9];
        for (int index = 0; index < 9; index++) {
            blended[index] = IDENTITY[index] + (matrix[index] - IDENTITY[index]) * severity;
        }
        return blended;
    }

    private static double[] errorCovariance(float[] simulation) {
        double[] error = new double[9];
        for (int index = 0; index < 9; index++) error[index] = IDENTITY[index] - simulation[index];
        double[] covariance = new double[9];
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 3; column++) {
                double sum = 0.0;
                for (int k = 0; k < 3; k++) sum += error[row * 3 + k] * error[column * 3 + k];
                covariance[row * 3 + column] = sum;
            }
        }
        return covariance;
    }

    private static float[] lostAxis(double[] covariance, int lostPositive) {
        double[] lost = {1.0, -1.0, 0.5};
        for (int iteration = 0; iteration < POWER_ITERATIONS; iteration++) {
            lost = normalized(multiply(covariance, lost));
        }
        double[] luma = normalized(new double[] {LUMA[0], LUMA[1], LUMA[2]});
        lost = normalized(subtract(lost, scale(luma, dot(lost, luma))));
        if (lost[lostPositive] < 0.0) lost = scale(lost, -1.0);
        return toFloats(lost);
    }

    private static float[] carrier(float[] lost, int carrierPositive) {
        double[] carrier = normalized(cross(normalized(new double[] {LUMA[0], LUMA[1], LUMA[2]}), new double[] {lost[0], lost[1], lost[2]}));
        if (carrier[carrierPositive] < 0.0) carrier = scale(carrier, -1.0);
        return toFloats(carrier);
    }

    private static float[] scale(float[] vector, float factor) {
        return new float[] {vector[0] * factor, vector[1] * factor, vector[2] * factor};
    }

    public static float[] multiply(float[] matrix, float[] vector) {
        float[] result = new float[3];
        for (int row = 0; row < 3; row++) {
            result[row] = matrix[row * 3] * vector[0] + matrix[row * 3 + 1] * vector[1] + matrix[row * 3 + 2] * vector[2];
        }
        return result;
    }

    private static double[] multiply(double[] matrix, float[] vector) {
        return multiply(matrix, new double[] {vector[0], vector[1], vector[2]});
    }

    private static double[] multiply(double[] matrix, double[] vector) {
        double[] result = new double[3];
        for (int row = 0; row < 3; row++) {
            result[row] = matrix[row * 3] * vector[0] + matrix[row * 3 + 1] * vector[1] + matrix[row * 3 + 2] * vector[2];
        }
        return result;
    }

    private static double[] multiply3(double[] left, double[] right) {
        double[] product = new double[9];
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 3; column++) {
                for (int k = 0; k < 3; k++) product[row * 3 + column] += left[row * 3 + k] * right[k * 3 + column];
            }
        }
        return product;
    }

    private static double[] add(double[] a, double[] b) {
        double[] sum = new double[a.length];
        for (int index = 0; index < a.length; index++) sum[index] = a[index] + b[index];
        return sum;
    }

    private static double[] inverse(double[] m) {
        double c00 = m[4] * m[8] - m[5] * m[7];
        double c01 = m[5] * m[6] - m[3] * m[8];
        double c02 = m[3] * m[7] - m[4] * m[6];
        double determinant = m[0] * c00 + m[1] * c01 + m[2] * c02;
        return new double[] {c00 / determinant, (m[2] * m[7] - m[1] * m[8]) / determinant, (m[1] * m[5] - m[2] * m[4]) / determinant, c01 / determinant, (m[0] * m[8] - m[2] * m[6]) / determinant, (m[2] * m[3] - m[0] * m[5]) / determinant, c02 / determinant, (m[1] * m[6] - m[0] * m[7]) / determinant, (m[0] * m[4] - m[1] * m[3]) / determinant};
    }

    private static double dot(double[] a, double[] b) {
        return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
    }

    private static double[] cross(double[] a, double[] b) {
        return new double[] {a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
    }

    private static double[] subtract(double[] a, double[] b) {
        return new double[] {a[0] - b[0], a[1] - b[1], a[2] - b[2]};
    }

    private static double[] scale(double[] vector, double factor) {
        return new double[] {vector[0] * factor, vector[1] * factor, vector[2] * factor};
    }

    private static double[] normalized(double[] vector) {
        double length = Math.sqrt(dot(vector, vector));
        return length == 0.0 ? vector : scale(vector, 1.0 / length);
    }

    private static float[] toFloats(double[] vector) {
        return new float[] {(float) vector[0], (float) vector[1], (float) vector[2]};
    }

    private static float[] toFloats9(double[] matrix) {
        float[] floats = new float[9];
        for (int index = 0; index < 9; index++) floats[index] = (float) matrix[index];
        return floats;
    }

    public record Observer(float[] redGreen, float[] blueSide, float[] redSide, float[] tritanSplit, float combinedLoss) {
        public float[] simulate(float[] linearRgb) {
            float[] seen = this.blueYellow(AvelColorModel.multiply(this.redGreen, linearRgb));
            float luma = LUMA[0] * seen[0] + LUMA[1] * seen[1] + LUMA[2] * seen[2];
            for (int channel = 0; channel < 3; channel++) seen[channel] += (luma - seen[channel]) * this.combinedLoss;
            return seen;
        }

        public float[] blueYellow(float[] linearRgb) {
            float side = this.tritanSplit[0] * linearRgb[0] + this.tritanSplit[1] * linearRgb[1] + this.tritanSplit[2] * linearRgb[2];
            return AvelColorModel.multiply(side >= 0.0f ? this.blueSide : this.redSide, linearRgb);
        }
    }

    public record Correction(Observer observer, Axis redGreen, Axis blueYellow) {
        /**
         * One lost axis of the observer and what the correction does with it. The lost signal is the colour's error projected on {@code lost}.
         * Divided by the peak channel plus a dark floor and times {@code dot(lightness, terms)} it is the lightness exponent; times
         * {@code dot(shift, terms)} it is the move along {@code carrier}. The terms are 1, L* / 100 - 0.5 and the seen chroma along
         * {@code carrier} divided like the signal.
         *
         * @param lost the axis, pointing to the L-cone (red) side for red-green and the S-cone (blue) side for blue-yellow
         * @param carrier the hue the observer keeps across it, pointing to blue for red-green and to red for blue-yellow
         */
        public record Axis(float[] lost, float[] carrier, float[] lightness, float[] shift) {
        }
    }
}
