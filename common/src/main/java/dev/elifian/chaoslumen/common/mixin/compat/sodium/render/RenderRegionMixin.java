package dev.elifian.chaoslumen.common.mixin.compat.sodium.render;

import dev.elifian.chaoslumen.common.compat.sodium.shadow.LumenShadowRenderRegion;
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
abstract class RenderRegionMixin implements LumenShadowRenderRegion {
    @Unique
    private ChunkRenderList chaosLumen$shadowRenderList;

    @Override
    public ChunkRenderList chaosLumen$getShadowRenderList() {
        if (this.chaosLumen$shadowRenderList == null) {
            this.chaosLumen$shadowRenderList = new ChunkRenderList((RenderRegion) (Object) this);
        }
        return this.chaosLumen$shadowRenderList;
    }
}
