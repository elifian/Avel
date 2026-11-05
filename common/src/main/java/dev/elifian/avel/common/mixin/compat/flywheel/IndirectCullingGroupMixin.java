//#file-if MC >= 1.21.1 && MC < 26.3
package dev.elifian.avel.common.mixin.compat.flywheel;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.elifian.avel.common.compat.flywheel.AvelFlywheelShadowCull;
import dev.elifian.avel.common.compat.flywheel.AvelFlywheelShadowGroup;
import dev.engine_room.flywheel.backend.engine.indirect.IndirectBuffers;
import dev.engine_room.flywheel.backend.engine.indirect.IndirectCullingGroup;
import dev.engine_room.flywheel.backend.engine.indirect.IndirectDraw;
import java.util.List;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = IndirectCullingGroup.class, remap = false)
abstract class IndirectCullingGroupMixin implements AvelFlywheelShadowGroup {
    @Unique
    private final AvelFlywheelShadowCull avel$shadowCull = new AvelFlywheelShadowCull();

    @Shadow
    @Final
    private IndirectBuffers buffers;

    @Shadow
    @Final
    private List<?> instancers;

    @Shadow
    @Final
    private List<IndirectDraw> indirectDraws;

    @Shadow
    private int instanceCountThisFrame;

    @Override
    public void avel$snapshotShadow() {
        this.avel$shadowCull.snapshot(this.buffers.model.handle(), this.instancers.size() * IndirectBuffers.MODEL_STRIDE, this.buffers.draw.handle(), this.indirectDraws.size() * IndirectBuffers.DRAW_COMMAND_STRIDE, this.instanceCountThisFrame * IndirectBuffers.INT_SIZE);
    }

    @Override
    public void avel$cullShadow() {
        if (!this.avel$shadowCull.begin()) return;
        try {
            ((IndirectCullingGroup<?>) (Object) this).dispatchCull();
        } finally {
            AvelFlywheelShadowCull.end();
        }
    }

    @Override
    public void avel$applyShadow() {
        if (!this.avel$shadowCull.begin()) return;
        try {
            ((IndirectCullingGroup<?>) (Object) this).dispatchApply();
        } finally {
            AvelFlywheelShadowCull.end();
        }
    }

    @Override
    public void avel$drawShadow() {
        if (!this.avel$shadowCull.begin()) return;
        try {
            ((IndirectCullingGroup<?>) (Object) this).submitSolid();
        } finally {
            AvelFlywheelShadowCull.end();
        }
    }

    @Inject(method = "delete", at = @At("HEAD"), require = 0, remap = false)
    private void avel$deleteShadowCull(CallbackInfo info) {
        this.avel$shadowCull.delete();
    }

    @WrapOperation(method = "dispatchCull", at = @At(value = "INVOKE", target = "Ldev/engine_room/flywheel/backend/engine/indirect/IndirectBuffers;bindForCull()V"), require = 0, remap = false)
    private void avel$bindShadowCull(IndirectBuffers buffers, Operation<Void> original) {
        original.call(buffers);
        AvelFlywheelShadowCull shadowCull = AvelFlywheelShadowCull.current();
        if (shadowCull != null) shadowCull.bindForCull();
    }

    @WrapOperation(method = "dispatchApply", at = @At(value = "INVOKE", target = "Ldev/engine_room/flywheel/backend/engine/indirect/IndirectBuffers;bindForApply()V"), require = 0, remap = false)
    private void avel$bindShadowApply(IndirectBuffers buffers, Operation<Void> original) {
        original.call(buffers);
        AvelFlywheelShadowCull shadowCull = AvelFlywheelShadowCull.current();
        if (shadowCull != null) shadowCull.bindForApply();
    }

    @WrapOperation(method = "submitSolid", at = @At(value = "INVOKE", target = "Ldev/engine_room/flywheel/backend/engine/indirect/IndirectBuffers;bindForDraw()V"), require = 0, remap = false)
    private void avel$bindShadowDraw(IndirectBuffers buffers, Operation<Void> original) {
        original.call(buffers);
        AvelFlywheelShadowCull shadowCull = AvelFlywheelShadowCull.current();
        if (shadowCull != null) shadowCull.bindForDraw();
    }
}
