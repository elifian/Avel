//#file-if MC >= 26.3
package dev.elifian.avel.common.mixin.render.client.feature;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import dev.elifian.avel.common.world.render.AvelParticleShadowCasters;
import dev.elifian.avel.common.world.render.AvelParticles;
import java.util.Map;
import java.util.Map.Entry;
import java.util.function.Function;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.feature.QuadParticleFeatureRenderer;
import net.minecraft.client.renderer.state.level.QuadParticleRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(QuadParticleFeatureRenderer.class)
abstract class QuadParticleFeatureRendererMixin {
    @WrapOperation(method = "prepareGroup", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/particle/SingleQuadParticle$Layer;translucent()Z"))
    private boolean avel$orderLayer(SingleQuadParticle.Layer layer, Operation<Boolean> original) {
        return AvelParticles.drawsAfterTerrain(layer);
    }

    @WrapOperation(method = "prepareGroup", at = @At(value = "INVOKE", target = "Ljava/util/Map;computeIfAbsent(Ljava/lang/Object;Ljava/util/function/Function;)Ljava/lang/Object;"))
    private Object avel$sortLayer(Map<Object, Object> draws, Object layer, Function<Object, Object> appendDraw, Operation<Object> original, @Local StagedVertexBuffer stagedVertexBuffer) {
        VertexSorting sorting = AvelParticles.sortingFor((SingleQuadParticle.Layer) layer);
        if (sorting == null || draws.containsKey(layer)) return original.call(draws, layer, appendDraw);
        StagedVertexBuffer.Draw draw = stagedVertexBuffer.appendDraw(DefaultVertexFormat.PARTICLE, PrimitiveTopology.QUADS, sorting);
        draws.put(layer, draw);
        return draw;
    }

    @WrapOperation(method = "prepareGroup", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/state/level/QuadParticleRenderState;buildLayer(" + "Lnet/minecraft/client/particle/SingleQuadParticle$Layer;" + "Lcom/mojang/blaze3d/vertex/VertexConsumer;)V"))
    private void avel$placeShadowParticles(QuadParticleRenderState particles, SingleQuadParticle.Layer layer, VertexConsumer builder, Operation<Void> original) {
        original.call(particles, layer, AvelParticleShadowCasters.vertexConsumerFor(particles, builder));
    }

    @Inject(method = "executeGroup", at = @At("HEAD"))
    private void avel$enterParticlePhase(CallbackInfo ci) {
        AvelParticles.beginGroup();
    }

    @Inject(method = "executeGroup", at = @At("RETURN"))
    private void avel$leaveParticlePhase(CallbackInfo ci) {
        AvelParticles.endGroup();
    }

    @WrapOperation(method = "drawLayers", at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/api/commands/RenderPass;drawIndexed(IIIII)V"))
    private static void avel$drawLayer(RenderPass renderPass, int indexCount, int instanceCount, int firstIndex, int baseVertex, int firstInstance, Operation<Void> original, @Local Entry<SingleQuadParticle.Layer, StagedVertexBuffer.Draw> entry) {
        AvelParticles.beginLayer(entry.getKey());
        try {
            original.call(renderPass, indexCount, instanceCount, firstIndex, baseVertex, firstInstance);
        } finally {
            AvelParticles.endLayer();
        }
    }
}
