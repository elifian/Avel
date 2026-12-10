//#file-if MC >= 1.21.1 && MC < 26.3
package dev.elifian.avel.common.mixin.compat.flywheel;

import dev.elifian.avel.common.compat.flywheel.AvelFlywheelInstanceMoves;
import dev.engine_room.flywheel.api.instance.Instance;
import dev.engine_room.flywheel.backend.engine.InstanceHandleImpl;
import dev.engine_room.flywheel.backend.engine.indirect.IndirectInstancer;
import dev.engine_room.flywheel.backend.engine.indirect.ObjectStorage;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Instances are added and merged into other pages on Flywheel's update threads; the render thread reads the records after the frame plan. */
@Mixin(value = IndirectInstancer.class, remap = false)
abstract class IndirectInstancerMixin implements AvelFlywheelInstanceMoves {
    @Shadow
    public ObjectStorage.Mapping mapping;

    @Unique
    private final Set<InstanceHandleImpl<?>> avel$added = ConcurrentHashMap.newKeySet();

    @Unique
    private final Map<InstanceHandleImpl<?>, Integer> avel$movedFrom = new ConcurrentHashMap<>();

    @Shadow
    public abstract int local2GlobalInstanceIndex(int instanceIndex);

    @Inject(method = "addInner", at = @At("HEAD"), require = 0, remap = false)
    private void avel$recordAdded(Instance instance, InstanceHandleImpl<?> handle, CallbackInfo info) {
        this.avel$added.add(handle);
    }

    @Override
    public void avel$recordMove(InstanceHandleImpl<?> handle) {
        if (this.mapping == null || ObjectStorage.objectIndex2PageIndex(handle.index) >= this.mapping.pageCount()) return;
        int from = this.mapping.objectIndex2GlobalIndex(handle.index);
        if (from >= 0) this.avel$movedFrom.putIfAbsent(handle, from);
    }

    @Override
    public void avel$collectMoves(LongArrayList slots) {
        for (Map.Entry<InstanceHandleImpl<?>, Integer> move : this.avel$movedFrom.entrySet()) {
            InstanceHandleImpl<?> handle = move.getKey();
            if (this.avel$added.contains(handle) || IndirectInstancer.fromState(handle.state) != (Object) this) continue;
            int to = local2GlobalInstanceIndex(handle.index);
            if (to != move.getValue()) slots.add((long) to << 32 | move.getValue());
        }
        this.avel$movedFrom.clear();
    }

    @Override
    public void avel$collectAdded(LongArrayList slots) {
        for (InstanceHandleImpl<?> handle : this.avel$added) {
            if (IndirectInstancer.fromState(handle.state) != (Object) this) continue;
            long slot = local2GlobalInstanceIndex(handle.index);
            slots.add(slot << 32 | slot);
        }
        this.avel$added.clear();
    }
}
