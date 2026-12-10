//#file-if MC >= 1.21.1 && MC < 26.3
package dev.elifian.avel.common.mixin.compat.flywheel;

import dev.elifian.avel.common.compat.flywheel.AvelFlywheelPreviousMatrices;
import dev.engine_room.flywheel.backend.engine.CpuArena;
import dev.engine_room.flywheel.backend.engine.embed.EmbeddedEnvironment;
import dev.engine_room.flywheel.backend.engine.embed.EnvironmentStorage;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import it.unimi.dsi.fastutil.objects.ReferenceSet;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = EnvironmentStorage.class, remap = false)
abstract class EnvironmentStorageMixin {
    @Shadow
    @Final
    protected ReferenceSet<EmbeddedEnvironment> environments;

    @Shadow
    @Final
    public CpuArena arena;

    @Unique
    private final ReferenceSet<EmbeddedEnvironment> avel$flushed = new ReferenceOpenHashSet<>();

    @Inject(method = "flush", at = @At("HEAD"), require = 0, remap = false)
    private void avel$keepPreviousMatrices(CallbackInfo info) {
        AvelFlywheelPreviousMatrices.keep(this.arena);
    }

    @Inject(method = "flush", at = @At("TAIL"), require = 0, remap = false)
    private void avel$startNewEnvironmentsAtRest(CallbackInfo info) {
        this.avel$flushed.retainAll(this.environments);
        for (EmbeddedEnvironment environment : this.environments) {
            if (this.avel$flushed.add(environment)) AvelFlywheelPreviousMatrices.startAtRest(this.arena, environment.matrixIndex);
        }
    }
}
