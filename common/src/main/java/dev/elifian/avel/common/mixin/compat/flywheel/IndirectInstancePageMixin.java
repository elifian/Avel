//#file-if MC >= 1.21.1 && MC < 26.3
package dev.elifian.avel.common.mixin.compat.flywheel;

import dev.elifian.avel.common.compat.flywheel.AvelFlywheelInstanceMoves;
import dev.engine_room.flywheel.backend.engine.InstanceHandleImpl;
import dev.engine_room.flywheel.backend.engine.indirect.IndirectInstancer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "dev.engine_room.flywheel.backend.engine.indirect.IndirectInstancer$InstancePage", remap = false)
abstract class IndirectInstancePageMixin {
    @Shadow
    @Final
    private IndirectInstancer<?> parent;

    @Shadow
    @Final
    private InstanceHandleImpl<?>[] handles;

    /** Merging sparse pages moves instances of {@code other} into free slots of this page. */
    @Inject(method = "takeFrom", at = @At("HEAD"), require = 0, remap = false)
    private void avel$recordMoves(@Coerce Object other, CallbackInfo info) {
        AvelFlywheelInstanceMoves moves = (AvelFlywheelInstanceMoves) this.parent;
        for (InstanceHandleImpl<?> handle : ((IndirectInstancePageMixin) other).handles) {
            if (handle != null) moves.avel$recordMove(handle);
        }
    }
}
