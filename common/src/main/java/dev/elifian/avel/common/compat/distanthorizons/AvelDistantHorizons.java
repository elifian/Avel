package dev.elifian.avel.common.compat.distanthorizons;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.api.AvelApi;

public final class AvelDistantHorizons {
    private static final String DH_API_CLASS = "com.seibel.distanthorizons.api.DhApi";
    private static final String INTEGRATION_CLASS =
            "dev.elifian.avel.common.compat.distanthorizons.AvelDhIntegration";
    private static final boolean IS_PRESENT = isApiPresent();

    private AvelDistantHorizons() {
    }

    public static boolean isPresent() {
        return IS_PRESENT;
    }

    public static void register(AvelApi api) {
        if (!IS_PRESENT) {
            return;
        }
        try {
            Class.forName(INTEGRATION_CLASS).getMethod("register", AvelApi.class).invoke(null, api);
        } catch (ReflectiveOperationException | LinkageError exception) {
            Avel.LOGGER.error("Distant Horizons integration failed to register", exception);
        }
    }

    private static boolean isApiPresent() {
        try {
            Class.forName(DH_API_CLASS, false, AvelDistantHorizons.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException absent) {
            return false;
        }
    }
}
