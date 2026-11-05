//#file-if MC >= 1.21.1 && MC < 26.3
package dev.elifian.avel.common.mixin.compat.sodium.world;

import dev.elifian.avel.common.compat.sodium.AvelFarLeaves;
import net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer;
import net.caffeinemc.mods.sodium.client.render.viewport.Viewport;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = SodiumWorldRenderer.class, remap = false)
abstract class SodiumWorldRendererFarLeavesMixin {
    @Inject(method = "setupTerrain", at = @At("HEAD"), require = 0, remap = false)
    private void avel$updateFarLeaves(Camera camera, Viewport viewport, boolean spectator, boolean updateChunksImmediately, CallbackInfo ci) {
        AvelFarLeaves.update(camera.getPosition());
    }
}
