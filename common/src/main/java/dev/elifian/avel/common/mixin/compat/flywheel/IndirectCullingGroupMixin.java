//#file-if MC >= 1.21.1 && MC < 26.3
package dev.elifian.avel.common.mixin.compat.flywheel;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.elifian.avel.common.compat.flywheel.AvelFlywheelDraws;
import dev.elifian.avel.common.compat.flywheel.AvelFlywheelInstanceMoves;
import dev.elifian.avel.common.compat.flywheel.AvelFlywheelPreviousInstanceGroup;
import dev.elifian.avel.common.compat.flywheel.AvelFlywheelPreviousInstances;
import dev.elifian.avel.common.compat.flywheel.AvelFlywheelShadowCull;
import dev.elifian.avel.common.compat.flywheel.AvelFlywheelShadowGroup;
import dev.elifian.avel.common.runtime.host.AvelWorld;
import dev.engine_room.flywheel.backend.engine.indirect.IndirectBuffers;
import dev.engine_room.flywheel.backend.engine.indirect.IndirectCullingGroup;
import dev.engine_room.flywheel.backend.engine.indirect.IndirectDraw;
import dev.engine_room.flywheel.backend.engine.indirect.ObjectStorage;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import java.util.List;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = IndirectCullingGroup.class, remap = false)
abstract class IndirectCullingGroupMixin implements AvelFlywheelShadowGroup, AvelFlywheelPreviousInstanceGroup {
    @Unique
    private final AvelFlywheelShadowCull avel$shadowCull = new AvelFlywheelShadowCull();

    @Unique
    private final AvelFlywheelPreviousInstances avel$previousInstances = AvelFlywheelPreviousInstances.indirect();

    @Unique
    private final LongArrayList avel$previousSlots = new LongArrayList();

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

    /** Records are drained every frame, so a pack installed later starts from this frame's moves only. */
    @Override
    public void avel$keepPreviousInstances() {
        for (Object instancer : this.instancers) ((AvelFlywheelInstanceMoves) instancer).avel$collectMoves(this.avel$previousSlots);
        if (!AvelWorld.isInstalled()) {
            this.avel$previousSlots.clear();
            return;
        }
        ObjectStorage storage = this.buffers.objectStorage;
        this.avel$previousInstances.mirror(storage.objectBuffer.handle(), storage.objectBuffer.capacity());
        this.avel$previousInstances.copy(0L, 0L, storage.byteOffsetOf(storage.capacity()));
        this.avel$previousInstances.copySlots(this.avel$previousSlots, storage.byteOffsetOf(1) / ObjectStorage.PAGE_SIZE);
    }

    @Override
    public void avel$restAddedInstances() {
        for (Object instancer : this.instancers) ((AvelFlywheelInstanceMoves) instancer).avel$collectAdded(this.avel$previousSlots);
        if (!AvelWorld.isInstalled()) {
            this.avel$previousSlots.clear();
            return;
        }
        this.avel$previousInstances.copySlots(this.avel$previousSlots, this.buffers.objectStorage.byteOffsetOf(1) / ObjectStorage.PAGE_SIZE);
    }

    @Inject(method = "delete", at = @At("HEAD"), require = 0, remap = false)
    private void avel$deleteShadowCull(CallbackInfo info) {
        this.avel$shadowCull.delete();
        this.avel$previousInstances.delete();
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

    @WrapOperation(method = {"submitSolid", "submitTransparent"}, at = @At(value = "INVOKE", target = "Ldev/engine_room/flywheel/backend/engine/indirect/IndirectBuffers;bindForDraw()V"), require = 0, remap = false)
    private void avel$bindGroupDraw(IndirectBuffers buffers, Operation<Void> original) {
        AvelFlywheelDraws.beforeGroupDraw();
        original.call(buffers);
        AvelFlywheelShadowCull shadowCull = AvelFlywheelShadowCull.current();
        if (shadowCull != null) shadowCull.bindForDraw();
    }
}
