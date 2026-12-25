//#file-if MC < 26.3
package dev.elifian.avel.common.mixin.compat.distanthorizons;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.elifian.avel.common.runtime.host.AvelWorld;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = {"com.seibel.distanthorizons.neoforge.NeoforgeClientProxy", "com.seibel.distanthorizons.forge.ForgeClientProxy"}, remap = false)
abstract class ClientProxyMixin {
    @WrapOperation(method = "afterLevelRenderEvent", at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL33;glGetInteger(I)I"), remap = false, require = 0)
    private int avel$useMainTargetWhenPackActive(int parameter, Operation<Integer> original) {
        if (!AvelWorld.isActive()) return original.call(parameter);
        return Minecraft.getInstance().getMainRenderTarget().frameBufferId;
    }
}
