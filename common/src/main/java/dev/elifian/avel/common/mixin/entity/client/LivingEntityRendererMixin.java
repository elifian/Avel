//#file-if MC < 26.3
package dev.elifian.avel.common.mixin.entity.client;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.elifian.avel.common.config.AvelConfig;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.avel.common.runtime.shadow.AvelShadowEntities;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.CapeLayer;
import net.minecraft.client.renderer.entity.layers.ElytraLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin {
    // A condition, not a wrap: Operation.call boxes the six floats into an Object[] for every layer of every mob each frame.
    @WrapWithCondition(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/layers/RenderLayer;render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/Entity;FFFFFF)V"))
    private boolean avel$skipPlayerAccessoriesInShadow(RenderLayer<?, ?> layer, PoseStack poseStack, MultiBufferSource buffers, int light, Entity entity, float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        return !(entity instanceof Player) || layer instanceof CapeLayer || layer instanceof ElytraLayer<?, ?> || !drawsCheapPlayers();
    }

    private static boolean drawsCheapPlayers() {
        return AvelShadowEntities.drawingBuffers() != null && AvelRuntimeManager.get().setting(AvelConfig.SHADOW_CHEAP_PLAYERS);
    }
}
