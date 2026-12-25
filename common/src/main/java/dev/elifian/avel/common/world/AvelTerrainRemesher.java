package dev.elifian.avel.common.world;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.runtime.host.AvelWorld;
import net.minecraft.client.Minecraft;
//#if MC >= 26.3
//$$ import dev.elifian.avel.common.runtime.draw.AvelVanillaBlockVertex;
//#endif

public final class AvelTerrainRemesher {
    private static MeshInputs meshedInputs;
    private static boolean hadSodiumFormatMismatch;

    private record MeshInputs(boolean isInstalled, boolean hasSeparateAo, boolean hasDirectionalShading, boolean voxelizesLightBlocks, int materialVersion) {
        static MeshInputs current() {
            boolean isInstalled = AvelWorld.isInstalled();
            if (!isInstalled) return new MeshInputs(false, false, false, false, 0);
            return new MeshInputs(true, AvelWorld.hasSeparateAo(), AvelWorld.hasDirectionalShading(), AvelWorld.voxelizesLightBlocks(), AvelWorld.control().materialVersion());
        }
    }

    private AvelTerrainRemesher() {
    }

    public static void remeshIfStale() {
        MeshInputs inputs = MeshInputs.current();
        if (meshedInputs == null) meshedInputs = inputs;
        boolean isStale = !inputs.equals(meshedInputs);
//#if MC >= 26.3
        //$$ isStale |= AvelVanillaBlockVertex.useExtendedTerrainFormat(AvelWorld.isInstalled());
//#endif
        boolean hasSodiumFormatMismatch = hasSodiumFormatMismatch();
        if (hasSodiumFormatMismatch && !hadSodiumFormatMismatch) isStale = true;
        hadSodiumFormatMismatch = hasSodiumFormatMismatch;
        if (isStale) {
            Avel.LOGGER.info("Rebuilding terrain meshes: {} -> {}, Sodium format mismatch {}", meshedInputs, inputs, hasSodiumFormatMismatch);
            meshedInputs = inputs;
//#if MC >= 26.3
            //$$ Minecraft.getInstance().levelExtractor.allChanged();
//#else
            Minecraft.getInstance().levelRenderer.allChanged();
//#endif
        }
    }

    private static boolean hasSodiumFormatMismatch() {
        return AvelWorld.terrainBackend().isPresent() && AvelWorld.terrainBackend().usesExtendedVertexFormat() != AvelWorld.isInstalled();
    }
}
