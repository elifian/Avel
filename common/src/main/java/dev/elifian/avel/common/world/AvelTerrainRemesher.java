package dev.elifian.avel.common.world;

import dev.elifian.avel.common.compat.sodium.AvelSodiumCompat;
import net.minecraft.client.Minecraft;

public final class AvelTerrainRemesher {
    private static AvelRuntime meshedRuntime;
    private static int meshedMaterialVersion;
    private static boolean hadSodiumFormatMismatch;

    private AvelTerrainRemesher() {
    }

    public static void remeshIfStale() {
        AvelRuntime runtime = AvelWorld.runtime();
        int materialVersion = AvelWorld.control().materialVersion();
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
        return AvelWorld.isInstalled() && materialVersion != meshedMaterialVersion;
    }

    private static boolean hasSodiumFormatMismatch() {
        return AvelSodiumCompat.isSodiumPresent()
                && AvelSodiumCompat.usesExtendedVertexFormat() != AvelWorld.isInstalled();
    }

    private static void rememberMeshedState(AvelRuntime runtime, int materialVersion) {
        meshedRuntime = runtime;
        meshedMaterialVersion = materialVersion;
    }
}
