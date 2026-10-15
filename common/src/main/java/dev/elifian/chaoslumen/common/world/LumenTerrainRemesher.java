package dev.elifian.chaoslumen.common.world;

import dev.elifian.chaoslumen.common.compat.sodium.LumenSodiumCompat;
import net.minecraft.client.Minecraft;

public final class LumenTerrainRemesher {
    private static LumenRuntime meshedRuntime;
    private static int meshedMaterialVersion;
    private static boolean hadSodiumFormatMismatch;

    private LumenTerrainRemesher() {
    }

    public static void remeshIfStale() {
        LumenRuntime runtime = LumenWorld.runtime();
        int materialVersion = LumenWorld.control().materialVersion();
        if (meshedRuntime == null) {
            rememberMeshedState(runtime, materialVersion);
        }
        boolean isStale = runtime != meshedRuntime || haveMaterialIdsMoved(materialVersion);
        boolean hasSodiumFormatMismatch = hasSodiumFormatMismatch();
        if (hasSodiumFormatMismatch && !hadSodiumFormatMismatch) {
            isStale = true;
        }
        hadSodiumFormatMismatch = hasSodiumFormatMismatch;
        if (isStale) {
            rememberMeshedState(runtime, materialVersion);
            Minecraft.getInstance().levelRenderer.allChanged();
        }
    }

    private static boolean haveMaterialIdsMoved(int materialVersion) {
        return LumenWorld.isInstalled() && materialVersion != meshedMaterialVersion;
    }

    private static boolean hasSodiumFormatMismatch() {
        return LumenSodiumCompat.isSodiumPresent()
                && LumenSodiumCompat.usesExtendedVertexFormat() != LumenWorld.isInstalled();
    }

    private static void rememberMeshedState(LumenRuntime runtime, int materialVersion) {
        meshedRuntime = runtime;
        meshedMaterialVersion = materialVersion;
    }
}
