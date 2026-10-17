package dev.elifian.avel.common.mixin.compat.sodium.render;

import dev.elifian.avel.common.compat.sodium.shadow.AvelShadowRenderRegion;
//#if MC >= 1.21.1
import net.caffeinemc.mods.sodium.client.render.chunk.lists.ChunkRenderList;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
//#else
//$$ import me.jellysquid.mods.sodium.client.render.chunk.lists.ChunkRenderList;
//$$ import me.jellysquid.mods.sodium.client.render.chunk.region.RenderRegion;
//#endif
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(value = RenderRegion.class, remap = false)
abstract class RenderRegionMixin implements AvelShadowRenderRegion {
    @Unique
    private ChunkRenderList avel$shadowRenderList;

    @Override
    public ChunkRenderList avel$getShadowRenderList() {
        if (this.avel$shadowRenderList == null) {
            this.avel$shadowRenderList = new ChunkRenderList((RenderRegion) (Object) this);
        }
        return this.avel$shadowRenderList;
    }
}
