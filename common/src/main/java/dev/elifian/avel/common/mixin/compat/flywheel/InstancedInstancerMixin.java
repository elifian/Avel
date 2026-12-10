//#file-if MC >= 1.21.1 && MC < 26.3
package dev.elifian.avel.common.mixin.compat.flywheel;

import dev.elifian.avel.common.compat.flywheel.AvelFlywheelPreviousInstances;
import dev.elifian.avel.common.runtime.host.AvelWorld;
import dev.engine_room.flywheel.api.instance.Instance;
import dev.engine_room.flywheel.backend.engine.AbstractInstancer;
import dev.engine_room.flywheel.backend.engine.BaseInstancer;
import dev.engine_room.flywheel.backend.engine.InstancerKey;
import dev.engine_room.flywheel.backend.engine.instancing.InstancedInstancer;
import dev.engine_room.flywheel.backend.gl.TextureBuffer;
import dev.engine_room.flywheel.backend.gl.buffer.GlBuffer;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Instances live at consecutive slots: removals compact the survivors in order and additions append, so last frame's slot of
 * an instance follows from the deleted slots, and slots past the survivors hold instances added since.
 */
@Mixin(value = InstancedInstancer.class, remap = false)
abstract class InstancedInstancerMixin<I extends Instance> extends BaseInstancer<I> {
    @Shadow
    @Final
    private int instanceStride;

    @Shadow
    private GlBuffer vbo;

    @Unique
    private final AvelFlywheelPreviousInstances avel$previousInstances = AvelFlywheelPreviousInstances.instanced();

    /** Start and length of each run of last frame's slots that survived this frame's removals, in order. */
    @Unique
    private final IntArrayList avel$survivingRuns = new IntArrayList();

    @Unique
    private boolean avel$hasRemovals;

    @Unique
    private int avel$drawnCount;

    @Unique
    private int avel$survivorCount;

    private InstancedInstancerMixin(InstancerKey<I> key, AbstractInstancer.Recreate<I> recreate) {
        super(key, recreate);
    }

    /** Runs on Flywheel's update threads before the removals compact the instances. */
    @Inject(method = "parallelUpdate", at = @At("HEAD"), require = 0, remap = false)
    private void avel$recordSurvivors(CallbackInfo info) {
        if (this.deleted.isEmpty()) return;
        this.avel$hasRemovals = true;
        this.avel$survivingRuns.clear();
        int start = this.deleted.nextClearBit(0);
        while (start < this.avel$drawnCount) {
            int end = this.deleted.nextSetBit(start);
            if (end < 0 || end > this.avel$drawnCount) end = this.avel$drawnCount;
            this.avel$survivingRuns.add(start);
            this.avel$survivingRuns.add(end - start);
            start = this.deleted.nextClearBit(end);
        }
    }

    @Inject(method = "updateBuffer", at = @At("HEAD"), require = 0, remap = false)
    private void avel$keepPreviousInstances(CallbackInfo info) {
        if (this.vbo == null || !AvelWorld.isInstalled()) return;
        if (!this.avel$hasRemovals) {
            this.avel$survivingRuns.clear();
            this.avel$survivingRuns.add(0);
            this.avel$survivingRuns.add(this.avel$drawnCount);
        }
        this.avel$previousInstances.mirror(this.vbo.handle(), (long) this.instanceStride * this.instances.size());
        int survivors = 0;
        for (int i = 0; i < this.avel$survivingRuns.size(); i += 2) {
            int length = this.avel$survivingRuns.getInt(i + 1);
            this.avel$previousInstances.copy((long) this.avel$survivingRuns.getInt(i) * this.instanceStride, (long) survivors * this.instanceStride, (long) length * this.instanceStride);
            survivors += length;
        }
        this.avel$survivorCount = survivors;
    }

    @Inject(method = "updateBuffer", at = @At("TAIL"), require = 0, remap = false)
    private void avel$restAddedInstances(CallbackInfo info) {
        if (this.vbo != null && AvelWorld.isInstalled()) {
            long survivorBytes = (long) this.avel$survivorCount * this.instanceStride;
            this.avel$previousInstances.copy(survivorBytes, survivorBytes, (long) this.instanceStride * this.instances.size() - survivorBytes);
        }
        this.avel$drawnCount = this.instances.size();
        this.avel$hasRemovals = false;
    }

    @Inject(method = "bind", at = @At("TAIL"), require = 0, remap = false)
    private void avel$bindPreviousInstances(TextureBuffer buffer, CallbackInfo info) {
        if (this.vbo != null && AvelWorld.isInstalled()) this.avel$previousInstances.bindInstanced(this.vbo.handle());
    }

    @Inject(method = "delete", at = @At("TAIL"), require = 0, remap = false)
    private void avel$deletePreviousInstances(CallbackInfo info) {
        this.avel$previousInstances.delete();
    }
}
