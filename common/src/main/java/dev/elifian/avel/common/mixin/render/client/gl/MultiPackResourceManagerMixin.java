//#file-if MC < 26.3
package dev.elifian.avel.common.mixin.render.client.gl;

import dev.elifian.avel.common.world.hook.AvelCoreShaderHooks;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.server.packs.resources.Resource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MultiPackResourceManager.class)
abstract class MultiPackResourceManagerMixin {
    @Inject(method = "getResource", at = @At("HEAD"), cancellable = true)
    private void avel$serveAvslPrograms(ResourceLocation location, CallbackInfoReturnable<Optional<Resource>> cir) {
        Resource program = AvelCoreShaderHooks.generatedProgram(location);
        if (program != null) cir.setReturnValue(Optional.of(program));
    }
}
