package dev.elifian.chaoslumen.common.mixin.compat.sodium.world;

//#if MC >= 1.21.1
import net.caffeinemc.mods.sodium.client.render.chunk.ChunkRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionManager;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegionManager;
import net.caffeinemc.mods.sodium.client.render.chunk.translucent_sorting.SortBehavior;
//#else
//$$ import me.jellysquid.mods.sodium.client.render.chunk.ChunkRenderer;
//$$ import me.jellysquid.mods.sodium.client.render.chunk.RenderSectionManager;
//$$ import me.jellysquid.mods.sodium.client.render.chunk.region.RenderRegionManager;
//#endif
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = RenderSectionManager.class, remap = false)
public interface RenderSectionManagerAccessor {
    @Accessor(value = "regions", remap = false)
    RenderRegionManager getRegions();

    @Accessor(value = "chunkRenderer", remap = false)
    ChunkRenderer getChunkRenderer();

//#if MC >= 1.21.1
    @Accessor(value = "sortBehavior", remap = false)
    SortBehavior getSortBehavior();
//#endif
}
