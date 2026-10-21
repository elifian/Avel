//#file-if MC >= 26.3
package dev.elifian.avel.common.mixin.render.client.feature;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.elifian.avel.common.runtime.material.id.AvelDrawIds;
import dev.elifian.avel.common.runtime.material.id.AvelMaterialIds;
import dev.elifian.avel.common.runtime.material.id.AvelSubmitIds;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "net.minecraft.client.renderer.feature.RenderTypeFeatureRenderer$Group")
abstract class RenderTypeFeatureRendererGroupMixin implements AvelSubmitIds.DrawGroup {
    @Shadow
    private StagedVertexBuffer.Draw lastDraw;
    @Unique
    private final List<AvelDrawIds> avel$drawIds = new ArrayList<>();
    @Unique
    private final List<RenderType> avel$renderTypes = new ArrayList<>();
    @Unique
    private AvelDrawIds avel$lastDrawIds;

    @Override
    public AvelDrawIds avel$drawIds(int draw) {
        return this.avel$drawIds.get(draw);
    }

    @Override
    public RenderType avel$renderType(int draw) {
        return this.avel$renderTypes.get(draw);
    }

    @Inject(method = "getVertexBuilder", at = @At("HEAD"))
    private void avel$splitDrawOnIdChange(RenderType renderType, CallbackInfoReturnable<VertexConsumer> cir) {
        if (this.lastDraw != null && !AvelMaterialIds.preparingIds().matches(this.avel$lastDrawIds)) {
            this.lastDraw = null;
        }
    }

    @Inject(method = "getVertexBuilder", at = @At("RETURN"))
    private void avel$rememberDrawIds(RenderType renderType, CallbackInfoReturnable<VertexConsumer> cir) {
        this.avel$lastDrawIds = AvelMaterialIds.preparingIds();
    }

    @WrapOperation(method = "getOrAddDraw", at = @At(value = "INVOKE", target = "Ljava/util/List;indexOf(Ljava/lang/Object;)I"))
    private int avel$findDrawWithSameIds(List<?> renderTypes, Object renderType, Operation<Integer> original) {
        AvelDrawIds ids = AvelMaterialIds.preparingIds();
        for (int draw = 0; draw < renderTypes.size(); draw++) {
            if (renderTypes.get(draw).equals(renderType) && this.avel$drawIds.get(draw).matches(ids)) return draw;
        }
        return -1;
    }

    @Inject(method = "getOrAddDraw", at = @At(value = "INVOKE", target = "Ljava/util/List;add(Ljava/lang/Object;)Z", ordinal = 1, shift = At.Shift.AFTER))
    private void avel$recordDrawIds(RenderType renderType, CallbackInfoReturnable<StagedVertexBuffer.Draw> cir) {
        this.avel$drawIds.add(AvelMaterialIds.preparingIds());
        this.avel$renderTypes.add(renderType);
    }
}
