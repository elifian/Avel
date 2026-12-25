//#file-if MC < 26.3
package dev.elifian.avel.common.mixin.compat.distanthorizons;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.seibel.distanthorizons.common.wrappers.minecraft.MinecraftGLWrapper;
import com.seibel.distanthorizons.lwjgl.ILWJGLService;
import dev.elifian.avel.common.runtime.host.AvelWorld;
import dev.elifian.avel.common.runtime.texture.target.AvelTextureSizes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = {"com.seibel.distanthorizons.common.wrappers.misc.LightMapWrapper", "com.seibel.distanthorizons.common.wrappers.misc.LightMapWrapper_neoforge", "com.seibel.distanthorizons.common.wrappers.misc.LightMapWrapper_forge"}, remap = false)
abstract class LightMapWrapperMixin {
    @WrapOperation(method = "uploadLightmap", at = @At(value = "INVOKE", target = "Lcom/seibel/distanthorizons/common/wrappers/minecraft/MinecraftGLWrapper;getActiveTexture()I"), remap = false, require = 0)
    private int avel$readTrackedBinding(MinecraftGLWrapper wrapper, Operation<Integer> original) {
        if (!AvelWorld.isInstalled()) return original.call(wrapper);
        return AvelTextureSizes.boundTexture();
    }

    @WrapOperation(method = "uploadLightmap", at = @At(value = "INVOKE", target = "Lcom/seibel/distanthorizons/lwjgl/ILWJGLService;glIsTexture(I)Z"), remap = false, require = 0)
    private boolean avel$assumeTrackedBindingExists(ILWJGLService service, int texture, Operation<Boolean> original) {
        if (!AvelWorld.isInstalled()) return original.call(service, texture);
        return texture > 0;
    }
}
