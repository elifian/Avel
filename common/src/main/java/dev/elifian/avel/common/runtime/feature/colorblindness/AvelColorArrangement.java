package dev.elifian.avel.common.runtime.feature.colorblindness;

import java.util.Locale;

public final class AvelColorArrangement {
    public static final int CAPS = 15;

    private static final double[][] CAP_UV = {{-21.54, -38.39}, {-23.26, -25.56}, {-22.41, -15.53}, {-23.11, -7.45}, {-22.45, 1.10}, {-21.67, 7.35}, {-14.08, 18.74}, {-2.72, 28.13}, {14.84, 31.13}, {23.87, 26.35}, {31.82, 14.76}, {31.42, 6.99}, {29.79, 0.10}, {26.64, -9.38}, {22.92, -18.65}, {11.20, -24.61}};
    private static final double CAP_LIGHTNESS = 50.0;
    private static final double WHITE_U = 0.19784;
    private static final double WHITE_V = 0.46834;
    private static final double NORMAL_MAJOR_RADIUS = score(normalOrder()).majorRadius;
    private static final double NORMAL_CONFUSION_INDEX = 1.6;
    private static final double DEUTAN_LOWEST_ANGLE = -25.0;
    private static final double PROTAN_HIGHEST_ANGLE = 30.0;
    private static final double TRITAN_LOWEST_ANGLE = 60.0;

    private AvelColorArrangement() {
    }

    public static float[] capColor(int cap) {
        double luminance = Math.pow((CAP_LIGHTNESS + 16.0) / 116.0, 3.0);
        double u = CAP_UV[cap][0] / (13.0 * CAP_LIGHTNESS) + WHITE_U;
        double v = CAP_UV[cap][1] / (13.0 * CAP_LIGHTNESS) + WHITE_V;
        double x = luminance * 9.0 * u / (4.0 * v);
        double z = luminance * (12.0 - 3.0 * u - 20.0 * v) / (4.0 * v);
        return AvelColorModel.linearOfXyz(new double[] {x, luminance, z});
    }

    public static int[] normalOrder() {
        int[] order = new int[CAPS];
        for (int index = 0; index < CAPS; index++) order[index] = index + 1;
        return order;
    }

    public static Result score(int[] order) {
        double uu = 0.0;
        double vv = 0.0;
        double uv = 0.0;
        int previous = 0;
        for (int cap : order) {
            double du = CAP_UV[cap][0] - CAP_UV[previous][0];
            double dv = CAP_UV[cap][1] - CAP_UV[previous][1];
            uu += du * du;
            vv += dv * dv;
            uv += du * dv;
            previous = cap;
        }
        double stationary = 0.5 * Math.atan2(2.0 * uv, uu - vv);
        double first = moment(uu, vv, uv, stationary);
        double second = moment(uu, vv, uv, stationary + Math.PI / 2.0);
        double axis = first <= second ? stationary : stationary + Math.PI / 2.0;
        double degrees = Math.toDegrees(Math.atan(Math.tan(axis)));
        return new Result(degrees, Math.sqrt(Math.max(first, second) / order.length), Math.sqrt(Math.min(first, second) / order.length));
    }

    private static double moment(double uu, double vv, double uv, double angle) {
        double sin = Math.sin(angle);
        double cos = Math.cos(angle);
        return uu * sin * sin + vv * cos * cos - 2.0 * uv * sin * cos;
    }

    public record Result(double angle, double majorRadius, double minorRadius) {
        public double confusionIndex() {
            return this.majorRadius / NORMAL_MAJOR_RADIUS;
        }

        public double selectivityIndex() {
            return this.majorRadius / this.minorRadius;
        }

        public Type type() {
            if (this.confusionIndex() <= NORMAL_CONFUSION_INDEX) return Type.NORMAL;
            if (Math.abs(this.angle) >= TRITAN_LOWEST_ANGLE) return Type.TRITAN;
            if (this.angle > 0.0 && this.angle <= PROTAN_HIGHEST_ANGLE) return Type.PROTAN;
            if (this.angle <= 0.0 && this.angle >= DEUTAN_LOWEST_ANGLE) return Type.DEUTAN;
            return Type.MIXED;
        }
    }

    public enum Type {
        NORMAL,
        PROTAN,
        DEUTAN,
        TRITAN,
        MIXED;

        public String key() {
            return this.name().toLowerCase(Locale.ROOT);
        }
    }
}
