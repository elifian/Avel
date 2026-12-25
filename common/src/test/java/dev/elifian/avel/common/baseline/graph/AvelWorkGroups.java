package dev.elifian.avel.common.baseline.graph;

import dev.elifian.avel.common.glsl.directive.AvelProgramDirectives;

/** Work group counts of a pack compute program, as {@code AvelComputeDispatch.packWorkGroups} computes them. */
final class AvelWorkGroups {
    private AvelWorkGroups() {
    }

    static String ofDirectives(AvelProgramDirectives directives, int width, int height) {
        int[] fixed = directives.workGroups();
        if (fixed != null && fixed.length > 0) return format(atLeastOne(fixed, 0), atLeastOne(fixed, 1), atLeastOne(fixed, 2));
        float[] render = directives.workGroupsRender();
        return ofScale(directives.localSize(), fractionOrFull(render, 0), fractionOrFull(render, 1), width, height);
    }

    static String ofScale(int[] localSize, float scaleX, float scaleY, int width, int height) {
        int coveredWidth = Math.max(1, (int) Math.ceil(width * scaleX));
        int coveredHeight = Math.max(1, (int) Math.ceil(height * scaleY));
        int localX = atLeastOne(localSize, 0);
        int localY = atLeastOne(localSize, 1);
        return format((coveredWidth + localX - 1) / localX, (coveredHeight + localY - 1) / localY, 1);
    }

    static String format(int x, int y, int z) {
        return "(" + x + "," + y + "," + z + ")";
    }

    private static float fractionOrFull(float[] fractions, int index) {
        return fractions != null && fractions.length > index ? fractions[index] : 1.0f;
    }

    private static int atLeastOne(int[] values, int index) {
        return values != null && values.length > index ? Math.max(1, values[index]) : 1;
    }
}
