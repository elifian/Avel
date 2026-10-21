//#file-if MC >= 26.3
package dev.elifian.avel.common.mixin.render.client.feature;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.commands.RenderPass;
import dev.elifian.avel.common.runtime.material.id.AvelMaterialIds;
import dev.elifian.avel.common.runtime.material.id.AvelSubmitIds;
import dev.elifian.avel.common.world.render.AvelDiscardingVertexConsumer;
import dev.elifian.avel.common.world.render.AvelShadowEntities;
import java.util.List;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.feature.FeatureFrameContext;
import net.minecraft.client.renderer.feature.RenderTypeFeatureRenderer;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(RenderTypeFeatureRenderer.class)
abstract class RenderTypeFeatureRendererMixin {
    private static final String BUILD_GROUP = "Lnet/minecraft/client/renderer/feature/RenderTypeFeatureRenderer;" + "buildGroup(Lnet/minecraft/client/renderer/feature/FeatureFrameContext;Ljava/util/List;)V";
    private static final String LIST_GET = "Ljava/util/List;get(I)Ljava/lang/Object;";
    private static final String DRAW = "Lnet/minecraft/client/renderer/rendertype/PreparedRenderType;" + "drawFromBuffer(Lnet/minecraft/client/renderer/StagedVertexBuffer$ExecuteInfo;" + "Lcom/mojang/renderpearl/api/commands/RenderPass;)V";
    private static final String DRAW_OIT = "Lnet/minecraft/client/renderer/rendertype/PreparedRenderType;" + "drawFromBufferOit(Lnet/minecraft/client/renderer/StagedVertexBuffer$ExecuteInfo;" + "Lnet/minecraft/client/renderer/oit/OitStage;Lcom/mojang/renderpearl/api/commands/RenderPass;)V";

    @Unique
    private AvelSubmitIds.DrawGroup avel$executingGroup;
    @Unique
    private int avel$executingDraw;

    @Inject(method = "getVertexBuilder", at = @At("HEAD"), cancellable = true)
    private void avel$discardNonCasters(RenderType renderType, CallbackInfoReturnable<VertexConsumer> cir) {
        if (AvelShadowEntities.discards(renderType)) cir.setReturnValue(AvelDiscardingVertexConsumer.INSTANCE);
    }

    @WrapOperation(method = "prepareGroup", at = @At(value = "INVOKE", target = BUILD_GROUP))
    private void avel$tagPreparedSubmits(RenderTypeFeatureRenderer<?> renderer, FeatureFrameContext context, List<?> submits, Operation<Void> original) {
        try {
            original.call(renderer, context, AvelSubmitIds.preparing(submits));
        } finally {
            AvelSubmitIds.endPreparing();
        }
    }

    @WrapOperation(method = "executeGroup", at = @At(value = "INVOKE", target = LIST_GET, ordinal = 0))
    private Object avel$captureExecutingGroup(List<?> groups, int index, Operation<Object> original) {
        Object group = original.call(groups, index);
        this.avel$executingGroup = (AvelSubmitIds.DrawGroup) group;
        return group;
    }

    @WrapOperation(method = "executeGroup", at = @At(value = "INVOKE", target = LIST_GET, ordinal = 1))
    private Object avel$captureExecutingDraw(List<?> renderTypes, int draw, Operation<Object> original) {
        this.avel$executingDraw = draw;
        return original.call(renderTypes, draw);
    }

    @WrapOperation(method = "executeGroup", at = @At(value = "INVOKE", target = DRAW))
    private void avel$drawUnderSubmitIds(PreparedRenderType renderType, StagedVertexBuffer.ExecuteInfo info, RenderPass renderPass, Operation<Void> original) {
        AvelMaterialIds.beginQueuedDraw(this.avel$executingGroup.avel$drawIds(this.avel$executingDraw), this.avel$executingGroup.avel$renderType(this.avel$executingDraw));
        try {
            original.call(renderType, info, renderPass);
        } finally {
            AvelMaterialIds.endQueuedDraw();
        }
    }

    @WrapOperation(method = "executeGroup", at = @At(value = "INVOKE", target = DRAW_OIT))
    private void avel$drawOitUnderSubmitIds(PreparedRenderType renderType, StagedVertexBuffer.ExecuteInfo info, OitStage stage, RenderPass renderPass, Operation<Void> original) {
        AvelMaterialIds.beginQueuedDraw(this.avel$executingGroup.avel$drawIds(this.avel$executingDraw), this.avel$executingGroup.avel$renderType(this.avel$executingDraw));
        try {
            original.call(renderType, info, stage, renderPass);
        } finally {
            AvelMaterialIds.endQueuedDraw();
        }
    }
}
