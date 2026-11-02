package dev.elifian.avel.common.compat.sodium;

import dev.elifian.avel.common.compat.sodium.shadow.AvelSodiumShadow;
import dev.elifian.avel.common.world.terrain.AvelShadowCasterBounds;
import org.joml.Matrix4fc;

public final class AvelSodiumCompat {
    public static final int ALL_SHADOW_REGIONS = -1;
    public static final int FIRST_SHADOW_REGION_HALF = 0;
    public static final int SECOND_SHADOW_REGION_HALF = 1;
//#if MC >= 1.21.1
    private static final String SODIUM_MARKER_CLASS = "net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer";
//#else
    //$$ private static final String SODIUM_MARKER_CLASS = "me.jellysquid.mods.sodium.client.render.SodiumWorldRenderer";
//#endif
    private static final boolean IS_SODIUM_PRESENT = isClassPresent(SODIUM_MARKER_CLASS);

    private static volatile boolean usesExtendedVertexFormat;

    private AvelSodiumCompat() {
    }

    public static boolean isSodiumPresent() {
        return IS_SODIUM_PRESENT;
    }

    public static boolean usesExtendedVertexFormat() {
        return usesExtendedVertexFormat;
    }

    public static void setUsesExtendedVertexFormat(boolean isExtended) {
        usesExtendedVertexFormat = isExtended;
    }

    public static boolean beginShadowTerrain(Matrix4fc modelView, Matrix4fc projection, double cameraX, double cameraY, double cameraZ, AvelShadowCasterBounds bounds) {
        return IS_SODIUM_PRESENT && AvelSodiumShadow.beginShadowPass(modelView, projection, cameraX, cameraY, cameraZ, bounds);
    }

    public static void renderOpaqueShadowTerrain(int regionHalf) {
        if (IS_SODIUM_PRESENT) AvelSodiumShadow.drawOpaqueLayers(regionHalf);
    }

    public static void renderTranslucentShadowTerrain() {
        if (IS_SODIUM_PRESENT) AvelSodiumShadow.drawTranslucentLayer();
    }

    public static void endShadowTerrain() {
        if (IS_SODIUM_PRESENT) AvelSodiumShadow.endShadowPass();
    }

    /** Without Sodium every section counts as meshed. */
    public static boolean isSectionMeshed(int x, int y, int z) {
        return !IS_SODIUM_PRESENT || AvelSodiumSections.isBuilt(x, y, z);
    }

    /** Whether Sodium drew any section of the column between the block heights in its latest visibility search; without Sodium always true. */
    public static boolean isColumnDrawn(int minX, int minZ, int minY, int maxY) {
        return !IS_SODIUM_PRESENT || AvelSodiumSections.isDrawn(minX, minZ, minY, maxY);
    }

    static boolean isClassPresent(String className) {
        try {
            Class.forName(className, false, AvelSodiumCompat.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException | LinkageError exception) {
            return false;
        }
    }
}
