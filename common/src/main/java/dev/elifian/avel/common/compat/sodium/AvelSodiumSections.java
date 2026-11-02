package dev.elifian.avel.common.compat.sodium;

//#if MC >= 1.21.1
import net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer;
//#else
//$$ import me.jellysquid.mods.sodium.client.render.SodiumWorldRenderer;
//#endif

final class AvelSodiumSections {
    private AvelSodiumSections() {
    }

    static boolean isBuilt(int x, int y, int z) {
        SodiumWorldRenderer renderer = SodiumWorldRenderer.instanceNullable();
        return renderer != null && renderer.isSectionReady(x, y, z);
    }

    /** Sodium widens the box by half a block, so the probe stays one block inside the column to keep its neighbors out. */
    static boolean isDrawn(int minX, int minZ, int minY, int maxY) {
        SodiumWorldRenderer renderer = SodiumWorldRenderer.instanceNullable();
        return renderer != null && renderer.isBoxVisible(minX + 1, minY, minZ + 1, minX + 15, maxY, minZ + 15);
    }
}
