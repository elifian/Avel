package dev.elifian.chaoslumen.common.compat.sodium;

import dev.elifian.chaoslumen.common.compat.sodium.shadow.LumenSodiumShadow;
import dev.elifian.chaoslumen.common.world.terrain.LumenShadowCasterBounds;
import org.joml.Matrix4fc;

public final class LumenSodiumCompat {
//#if MC >= 1.21.1
    private static final String SODIUM_MARKER_CLASS = "net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer";
//#else
    //$$ private static final String SODIUM_MARKER_CLASS =
            //$$ "me.jellysquid.mods.sodium.client.render.SodiumWorldRenderer";
//#endif
    private static final boolean IS_SODIUM_PRESENT = isClassPresent(SODIUM_MARKER_CLASS);

    private static volatile boolean usesExtendedVertexFormat;

    private LumenSodiumCompat() {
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

    public static boolean beginShadowTerrain(Matrix4fc modelView, Matrix4fc projection, double cameraX,
            double cameraY, double cameraZ, LumenShadowCasterBounds bounds) {
        return IS_SODIUM_PRESENT
                && LumenSodiumShadow.beginShadowPass(modelView, projection, cameraX, cameraY, cameraZ, bounds);
    }

    public static void renderOpaqueShadowTerrain() {
        if (IS_SODIUM_PRESENT) {
            LumenSodiumShadow.drawOpaqueLayers();
        }
    }

    public static void renderTranslucentShadowTerrain() {
        if (IS_SODIUM_PRESENT) {
            LumenSodiumShadow.drawTranslucentLayer();
        }
    }

    public static void endShadowTerrain() {
        if (IS_SODIUM_PRESENT) {
            LumenSodiumShadow.endShadowPass();
        }
    }

    static boolean isClassPresent(String className) {
        try {
            Class.forName(className, false, LumenSodiumCompat.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException | LinkageError exception) {
            return false;
        }
    }
}
