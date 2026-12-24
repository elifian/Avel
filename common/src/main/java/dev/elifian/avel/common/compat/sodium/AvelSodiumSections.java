package dev.elifian.avel.common.compat.sodium;

import dev.elifian.avel.common.mixin.compat.sodium.access.RenderSectionManagerAccessor;
import dev.elifian.avel.common.mixin.compat.sodium.access.SodiumWorldRendererAccessor;
import java.util.function.Consumer;
import net.minecraft.world.level.block.entity.BlockEntity;
//#if MC >= 1.21.1
import net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
//#else
//$$ import me.jellysquid.mods.sodium.client.render.SodiumWorldRenderer;
//$$ import me.jellysquid.mods.sodium.client.render.chunk.RenderSection;
//#endif

final class AvelSodiumSections {
    private AvelSodiumSections() {
    }

    static boolean isBuilt(int x, int y, int z) {
        SodiumWorldRenderer renderer = SodiumWorldRenderer.instanceNullable();
        return renderer != null && renderer.isSectionReady(x, y, z);
    }

    /** Visits the culled and global block entities of the section's latest mesh; false without one. Render thread. */
    static boolean forEachBlockEntity(int x, int y, int z, Consumer<BlockEntity> action) {
        SodiumWorldRenderer renderer = SodiumWorldRenderer.instanceNullable();
        if (renderer == null) return false;
        RenderSection section = ((RenderSectionManagerAccessor) ((SodiumWorldRendererAccessor) renderer).getRenderSectionManager()).avel$getRenderSection(x, y, z);
        if (section == null || !section.isBuilt()) return false;
        visit(culledBlockEntities(section), action);
        visit(globalBlockEntities(section), action);
        return true;
    }

    private static void visit(BlockEntity[] blockEntities, Consumer<BlockEntity> action) {
        if (blockEntities == null) return;
        for (BlockEntity blockEntity : blockEntities) action.accept(blockEntity);
    }

    /** Sodium widens the box by half a block, so the probe stays one block inside the column to keep its neighbors out. */
    static boolean isDrawn(int minX, int minZ, int minY, int maxY) {
        SodiumWorldRenderer renderer = SodiumWorldRenderer.instanceNullable();
        return renderer != null && renderer.isBoxVisible(minX + 1, minY, minZ + 1, minX + 15, maxY, minZ + 15);
    }

//#if MC >= 26.3
    //$$ private static BlockEntity[] culledBlockEntities(RenderSection section) {
        //$$ return section.getRegion().getCulledBlockEntities(section.getSectionIndex());
    //$$ }
//$$
    //$$ private static BlockEntity[] globalBlockEntities(RenderSection section) {
        //$$ return section.getRegion().getGlobalBlockEntities(section.getSectionIndex());
    //$$ }
//#else
    private static BlockEntity[] culledBlockEntities(RenderSection section) {
        return section.getCulledBlockEntities();
    }

    private static BlockEntity[] globalBlockEntities(RenderSection section) {
        return section.getGlobalBlockEntities();
    }
//#endif
}
