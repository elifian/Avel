package dev.elifian.chaoslumen.common.compat.distanthorizons;

public final class LumenDistantHorizonsCompat {
    private static final String DISTANT_HORIZONS_API_CLASS = "com.seibel.distanthorizons.api.DhApi";
    private static final String INTEGRATION_CLASS =
            "dev.elifian.chaoslumen.common.compat.distanthorizons.LumenDhIntegration";
    private static final boolean IS_DISTANT_HORIZONS_PRESENT = isClassPresent(DISTANT_HORIZONS_API_CLASS);

    private LumenDistantHorizonsCompat() {
    }

    public static boolean isDistantHorizonsPresent() {
        return IS_DISTANT_HORIZONS_PRESENT;
    }
    public static void initialize() {
        if (!IS_DISTANT_HORIZONS_PRESENT) {
            return;
        }
        try {
            Class<?> integration = Class.forName(INTEGRATION_CLASS, true,
                    LumenDistantHorizonsCompat.class.getClassLoader());
            integration.getMethod("initialize").invoke(null);
        } catch (ReflectiveOperationException | LinkageError exception) {
            throw new IllegalStateException("Failed to initialise Distant Horizons integration", exception);
        }
    }


    private static boolean isClassPresent(String className) {
        try {
            Class.forName(className, false, LumenDistantHorizonsCompat.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException | LinkageError exception) {
            return false;
        }
    }
}
