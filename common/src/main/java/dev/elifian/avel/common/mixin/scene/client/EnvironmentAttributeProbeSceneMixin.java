//#file-if MC >= 26.3
package dev.elifian.avel.common.mixin.scene.client;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.elifian.avel.common.world.hook.AvelSceneHooks;
import net.minecraft.world.attribute.EnvironmentAttribute;
import net.minecraft.world.attribute.EnvironmentAttributeProbe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(EnvironmentAttributeProbe.class)
public abstract class EnvironmentAttributeProbeSceneMixin {
    @ModifyReturnValue(method = "getValue", at = @At("RETURN"))
    private Object avel$overrideSceneAttribute(Object value, EnvironmentAttribute<Object> attribute, float partialTicks) {
        return AvelSceneHooks.attribute(attribute, value);
    }
}
