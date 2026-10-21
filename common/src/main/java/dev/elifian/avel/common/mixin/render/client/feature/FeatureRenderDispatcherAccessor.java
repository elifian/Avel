//#file-if MC >= 26.3
package dev.elifian.avel.common.mixin.render.client.feature;

import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(FeatureRenderDispatcher.class)
public interface FeatureRenderDispatcherAccessor {
    @Mutable
    @Accessor("stagedVertexBuffer")
    void avel$setStagedVertexBuffer(StagedVertexBuffer stagedVertexBuffer);
}
