package dev.elifian.avel.common.mixin.post.client;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import dev.elifian.avel.common.world.hook.AvelPostHooks;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.PostChain;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(GameRenderer.class)
abstract class GameRendererPostEffectMixin {
    @WrapWithCondition(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/PostChain;process(F)V"))
    private boolean avel$skipEntityEffectAppliedByPostStack(PostChain chain, float time) {
        return AvelPostHooks.shouldVanillaApplyEntityEffect();
    }
}
