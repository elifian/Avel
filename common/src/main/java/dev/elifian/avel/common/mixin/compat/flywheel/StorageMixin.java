//#file-if MC >= 1.21.1 && MC < 26.3
package dev.elifian.avel.common.mixin.compat.flywheel;

import dev.elifian.avel.common.compat.flywheel.AvelFlywheelVisualOwners;
import dev.engine_room.flywheel.api.visual.Visual;
import dev.engine_room.flywheel.api.visualization.VisualizationContext;
import dev.engine_room.flywheel.impl.visualization.storage.Storage;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = Storage.class, remap = false)
abstract class StorageMixin implements AvelFlywheelVisualOwners {
    @Shadow
    @Final
    private Map<Object, Visual> visuals;

    @Unique
    private final Set<Object> avel$owners = ConcurrentHashMap.newKeySet();

    @Unique
    private volatile boolean avel$hasRemoval;

    @Override
    public Set<Object> avel$owners() {
        return this.avel$owners;
    }

    @Override
    public boolean avel$consumeRemoval() {
        boolean hasRemoval = this.avel$hasRemoval;
        this.avel$hasRemoval = false;
        return hasRemoval;
    }

    @Inject(method = "add", at = @At("RETURN"), require = 0, remap = false)
    private void avel$trackOwner(VisualizationContext context, Object owner, float partialTick, CallbackInfo info) {
        if (this.visuals.containsKey(owner)) this.avel$owners.add(owner);
    }

    @Inject(method = "remove", at = @At("HEAD"), require = 0, remap = false)
    private void avel$forgetOwner(Object owner, CallbackInfo info) {
        if (this.avel$owners.remove(owner)) this.avel$hasRemoval = true;
    }

    @Inject(method = "invalidate", at = @At("HEAD"), require = 0, remap = false)
    private void avel$forgetAllOwners(CallbackInfo info) {
        if (this.avel$owners.isEmpty()) return;
        this.avel$owners.clear();
        this.avel$hasRemoval = true;
    }
}
