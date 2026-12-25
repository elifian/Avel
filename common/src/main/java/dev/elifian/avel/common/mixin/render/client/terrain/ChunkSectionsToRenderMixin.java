//#file-if MC >= 26.3
package dev.elifian.avel.common.mixin.render.client.terrain;

import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.elifian.avel.common.runtime.draw.host.AvelTerrainOcclusion;
import dev.elifian.avel.common.runtime.shadow.AvelVanillaTerrain;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.chunk.ChunkSectionLayerGroup;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChunkSectionsToRender.class)
abstract class ChunkSectionsToRenderMixin {
    @Shadow
    private void renderLayers(ChunkSectionLayer[] layers, GpuSampler sampler, RenderPass renderPass, GpuTextureView atlas, GpuTextureView lightmap, RenderPipeline renderPipelineOverride, RenderPipeline renderPipelineOverrideMultidraw) {
        throw new AssertionError();
    }

    @Inject(method = "renderGroup", at = @At("HEAD"))
    private void avel$cullAgainstPreviousFrame(ChunkSectionLayerGroup group, RenderPass renderPass, GpuSampler sampler, GpuTextureView atlas, boolean renderWireframeTerrain, CallbackInfo ci) {
        if (group == ChunkSectionLayerGroup.OPAQUE && !renderWireframeTerrain && !AvelVanillaTerrain.isShadowPass()) {
            AvelTerrainOcclusion.beginOpaque();
        }
    }

    @Inject(method = "renderGroup", at = @At("TAIL"))
    private void avel$drawDisoccludedSections(ChunkSectionLayerGroup group, RenderPass renderPass, GpuSampler sampler, GpuTextureView atlas, boolean renderWireframeTerrain, CallbackInfo ci) {
        if (group != ChunkSectionLayerGroup.OPAQUE || !AvelTerrainOcclusion.finishOpaque()) return;
        this.renderLayers(group.layers(), sampler, renderPass, atlas, Minecraft.getInstance().gameRenderer.lightmap(), null, null);
        AvelTerrainOcclusion.endOpaque();
    }
}
