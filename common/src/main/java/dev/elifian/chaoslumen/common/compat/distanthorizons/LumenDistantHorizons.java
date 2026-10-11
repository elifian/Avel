package dev.elifian.chaoslumen.common.compat.distanthorizons;

import dev.elifian.chaoslumen.common.ChaosLumen;
import dev.elifian.chaoslumen.common.api.LumenApi;

public final class LumenDistantHorizons {
    private static final String DH_API_CLASS = "com.seibel.distanthorizons.api.DhApi";
    private static final String INTEGRATION_CLASS =
            "dev.elifian.chaoslumen.common.compat.distanthorizons.LumenDhIntegration";
    private static final boolean IS_PRESENT = isApiPresent();

    private LumenDistantHorizons() {
    }

    public static boolean isPresent() {
        return IS_PRESENT;
    }

    public static void register(LumenApi api) {
        if (!IS_PRESENT) {
            return;
        }
        try {
            Class.forName(INTEGRATION_CLASS).getMethod("register", LumenApi.class).invoke(null, api);
        } catch (ReflectiveOperationException | LinkageError exception) {
            ChaosLumen.LOGGER.error("Distant Horizons integration failed to register", exception);
        }
    }

    private static boolean isApiPresent() {
        try {
            Class.forName(DH_API_CLASS, false, LumenDistantHorizons.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException absent) {
            return false;
        }
    }
}
