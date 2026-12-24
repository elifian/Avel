package dev.elifian.avel.common.compat.sodium;

public final class AvelSodiumCompat {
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

    static boolean isClassPresent(String className) {
        try {
            Class.forName(className, false, AvelSodiumCompat.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException | LinkageError exception) {
            return false;
        }
    }
}
