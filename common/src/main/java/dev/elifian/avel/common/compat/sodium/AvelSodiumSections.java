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
}
