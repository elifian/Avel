//#file-if MC >= 26.3
package dev.elifian.avel.common.mixin.render.client.vk;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.elifian.avel.common.runtime.draw.host.AvelHostDraws;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(GameRenderer.class)
abstract class GameRendererTransparencyMixin {
    @ModifyReturnValue(method = "useImprovedTransparency", at = @At("RETURN"))
    private boolean avel$keepClassicTransparency(boolean usesOit) {
        return usesOit && !AvelHostDraws.takesOverTerrainDraws();
    }
}
