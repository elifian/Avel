package dev.elifian.chaoslumen.common.world.terrain;

import org.joml.FrustumIntersection;

public record LumenShadowCasterBounds(double maxDistance, double unculledDistance) {
    public static final double NEVER_UNCULLED = Double.NEGATIVE_INFINITY;

    public boolean contains(FrustumIntersection shadowFrustum, float minX, float minY, float minZ, float maxX,
            float maxY, float maxZ) {
        return isWithin(this.maxDistance, minX, minY, minZ, maxX, maxY, maxZ)
                && (isWithin(this.unculledDistance, minX, minY, minZ, maxX, maxY, maxZ)
                        || shadowFrustum.testAab(minX, minY, minZ, maxX, maxY, maxZ));
    }

    private static boolean isWithin(double distance, float minX, float minY, float minZ, float maxX, float maxY,
            float maxZ) {
        return maxX >= -distance && minX <= distance
                && maxY >= -distance && minY <= distance
                && maxZ >= -distance && minZ <= distance;
    }
}
