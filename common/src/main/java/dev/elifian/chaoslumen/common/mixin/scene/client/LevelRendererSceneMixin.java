package dev.elifian.chaoslumen.common.mixin.scene.client;

import dev.elifian.chaoslumen.common.world.LumenSceneHooks;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(LevelRenderer.class)
public abstract class LevelRendererSceneMixin {
    @Shadow
    @Final
    private static ResourceLocation SUN_LOCATION;
    @Shadow
    @Final
    private static ResourceLocation MOON_LOCATION;

    @ModifyArg(method = "renderSky", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/systems/RenderSystem;setShaderTexture(ILnet/minecraft/resources/ResourceLocation;)V"),
            index = 1, require = 0)
    private ResourceLocation chaoslumen$overrideSunAndMoonTextures(ResourceLocation texture) {
        if (texture == SUN_LOCATION) {
            return LumenSceneHooks.sunTexture(texture);
        }
        if (texture == MOON_LOCATION) {
            return LumenSceneHooks.moonTexture(texture);
        }
        return texture;
    }
}
