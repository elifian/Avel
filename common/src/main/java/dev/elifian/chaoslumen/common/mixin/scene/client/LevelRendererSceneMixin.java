package dev.elifian.chaoslumen.common.mixin.scene.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.elifian.chaoslumen.common.world.hook.LumenSceneHooks;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LevelRenderer.class)
public abstract class LevelRendererSceneMixin {
    @ModifyExpressionValue(method = "renderSky", at = @At(value = "FIELD",
            target = "Lnet/minecraft/client/renderer/LevelRenderer;SUN_LOCATION:"
            + "Lnet/minecraft/resources/ResourceLocation;"),
            require = 0)
    private ResourceLocation chaoslumen$overrideSunTexture(ResourceLocation texture) {
        return LumenSceneHooks.sunTexture(texture);
    }

    @ModifyExpressionValue(method = "renderSky", at = @At(value = "FIELD",
            target = "Lnet/minecraft/client/renderer/LevelRenderer;MOON_LOCATION:"
            + "Lnet/minecraft/resources/ResourceLocation;"),
            require = 0)
    private ResourceLocation chaoslumen$overrideMoonTexture(ResourceLocation texture) {
        return LumenSceneHooks.moonTexture(texture);
    }
}
