package dev.elifian.chaoslumen.common.mixin.render.client.pipeline;

import dev.elifian.chaoslumen.common.runtime.frame.LumenLightChanges;
import dev.elifian.chaoslumen.common.runtime.uniform.view.LumenShadowReuse;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
abstract class LevelRendererLightChangeMixin {
    @Inject(method = "blockChanged", at = @At("HEAD"))
    private void chaoslumen$noteLightChange(BlockGetter level, BlockPos position, BlockState oldState,
            BlockState newState, int flags, CallbackInfo ci) {
        LumenLightChanges.onBlockChanged(level, position, oldState, newState);
        if (oldState != newState) {
            LumenShadowReuse.onBlockChanged();
        }
    }
}
