package dev.elifian.chaoslumen.common.world.terrain;

public final class LumenShadowCasterDistance {
    private LumenShadowCasterDistance() {
    }

    public static boolean isCameraRelativeBoxWithin(double maxDistance, double minX, double minY, double minZ,
            double maxX, double maxY, double maxZ) {
        return maxX >= -maxDistance && minX <= maxDistance
                && maxY >= -maxDistance && minY <= maxDistance
                && maxZ >= -maxDistance && minZ <= maxDistance;
    }
}
