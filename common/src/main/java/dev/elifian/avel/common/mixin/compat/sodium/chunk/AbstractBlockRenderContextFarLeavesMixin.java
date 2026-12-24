//#file-if MC >= 1.21.1 && MC < 26.3
package dev.elifian.avel.common.mixin.compat.sodium.chunk;

import dev.elifian.avel.common.compat.sodium.AvelFarLeaves;
import net.caffeinemc.mods.sodium.client.render.frapi.render.AbstractBlockRenderContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = AbstractBlockRenderContext.class, remap = false)
abstract class AbstractBlockRenderContextFarLeavesMixin {
    @Shadow
    protected BlockAndTintGetter level;
    @Shadow
    protected BlockState state;
    @Shadow
    protected BlockPos pos;
    @Unique
    private final AvelFarLeaves.Section avel$section = new AvelFarLeaves.Section();

    @Inject(method = "isFaceCulled", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private void avel$cullInnerFarLeaves(Direction face, CallbackInfoReturnable<Boolean> cir) {
        if (face != null && this.level != null && AvelFarLeaves.hidesFace(this.avel$section, this.state, this.level, this.pos, face)) {
            cir.setReturnValue(true);
        }
    }
}
