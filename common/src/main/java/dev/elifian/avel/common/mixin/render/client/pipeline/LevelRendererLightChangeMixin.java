package dev.elifian.avel.common.mixin.render.client.pipeline;

import dev.elifian.avel.common.runtime.frame.AvelLightChanges;
import dev.elifian.avel.common.runtime.uniform.view.AvelShadowReuse;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//#if MC >= 26.3
//$$ import net.minecraft.client.multiplayer.ClientLevel;
//#else
import net.minecraft.client.renderer.LevelRenderer;
//#endif

//#if MC >= 26.3
//$$ @Mixin(ClientLevel.class)
//$$ abstract class LevelRendererLightChangeMixin {
    //$$ @Inject(method = "sendBlockUpdated", at = @At("HEAD"))
    //$$ private void avel$noteLightChange(BlockPos position, BlockState oldState, BlockState newState, int flags, CallbackInfo ci) {
        //$$ noteLightChange((BlockGetter) this, position, oldState, newState);
    //$$ }
//#else
@Mixin(LevelRenderer.class)
abstract class LevelRendererLightChangeMixin {
    @Inject(method = "blockChanged", at = @At("HEAD"))
    private void avel$noteLightChange(BlockGetter level, BlockPos position, BlockState oldState, BlockState newState, int flags, CallbackInfo ci) {
        noteLightChange(level, position, oldState, newState);
    }
//#endif

    private static void noteLightChange(BlockGetter level, BlockPos position, BlockState oldState, BlockState newState) {
        AvelLightChanges.onBlockChanged(level, position, oldState, newState);
        if (oldState != newState) AvelShadowReuse.onBlockChanged();
    }
}
