//#file-if MC < 26.3
package dev.elifian.avel.common.mixin.render.client.gl;

import dev.elifian.avel.common.world.hook.AvelCoreShaderHooks;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
abstract class GameRendererCoreShaderMixin {
    @Inject(method = "reloadShaders", at = @At("TAIL"))
    private void avel$reloadCoreShaders(CallbackInfo ci) {
        AvelCoreShaderHooks.reload();
    }
}
