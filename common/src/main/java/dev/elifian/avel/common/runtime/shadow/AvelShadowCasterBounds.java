package dev.elifian.avel.common.runtime.shadow;

import org.joml.FrustumIntersection;

public record AvelShadowCasterBounds(double maxDistance, double unculledDistance) {
    public static final double NEVER_UNCULLED = Double.NEGATIVE_INFINITY;
    private static final int SIDE_AND_FAR_PLANES = ~FrustumIntersection.PLANE_MASK_NZ;

    public boolean contains(FrustumIntersection shadowFrustum, float minX, float minY, float minZ, float maxX, float maxY, float maxZ) {
        return isWithin(this.maxDistance, minX, minY, minZ, maxX, maxY, maxZ) && (isWithin(this.unculledDistance, minX, minY, minZ, maxX, maxY, maxZ) || castsInto(shadowFrustum, minX, minY, minZ, maxX, maxY, maxZ));
    }

    /** Packs rescale shadow depth past the projection's near plane, so geometry toward the light can occlude at any distance. */
    public static boolean castsInto(FrustumIntersection shadowFrustum, float minX, float minY, float minZ, float maxX, float maxY, float maxZ) {
        return shadowFrustum.intersectAab(minX, minY, minZ, maxX, maxY, maxZ, SIDE_AND_FAR_PLANES) < 0;
    }

    private static boolean isWithin(double distance, float minX, float minY, float minZ, float maxX, float maxY, float maxZ) {
        return maxX >= -distance && minX <= distance && maxY >= -distance && minY <= distance && maxZ >= -distance && minZ <= distance;
    }
}
