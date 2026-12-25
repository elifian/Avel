//#file-if MC >= 26.3
package dev.elifian.avel.common.mixin.render.client.vk;

import dev.elifian.avel.common.runtime.coreshader.AvelCorePipelineShaders;
import net.minecraft.client.renderer.ShaderManager;
import net.minecraft.server.packs.resources.ResourceManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ShaderManager.class)
abstract class ShaderManagerMixin {
    @Inject(method = "loadConfigs", at = @At("HEAD"))
    private static void avel$reloadCoreShaders(ResourceManager manager, CallbackInfoReturnable<ShaderManager.Configs> cir) {
        AvelCorePipelineShaders.reload(manager);
    }
}
