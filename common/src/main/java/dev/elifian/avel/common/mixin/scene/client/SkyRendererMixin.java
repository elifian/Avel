//#file-if MC >= 26.3
package dev.elifian.avel.common.mixin.scene.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.elifian.avel.common.runtime.draw.host.AvelHostPipelines;
import dev.elifian.avel.common.world.AvelRuntime.SkyObject;
import dev.elifian.avel.common.world.hook.AvelSkyHooks;
import dev.elifian.avel.common.world.sky.AvelCelestialTextures;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.function.Supplier;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.world.level.MoonPhase;
import org.joml.Vector3fc;
import org.joml.Vector4f;
import org.joml.Vector4fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SkyRenderer.class)
abstract class SkyRendererMixin {
    private static final Vector4fc TRANSPARENT = new Vector4f(0.0F, 0.0F, 0.0F, 0.0F);

    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/RenderSystem;" + "setShaderFog(Lcom/mojang/renderpearl/api/buffers/GpuBufferSlice;)V", shift = At.Shift.AFTER))
    private void avel$enterSky(CallbackInfo ci) {
        AvelSkyHooks.onSkySection();
    }

    @WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/api/commands/CommandEncoder;createRenderPass(" + "Ljava/util/function/Supplier;Lcom/mojang/renderpearl/api/textures/GpuTextureView;" + "Ljava/util/Optional;Lcom/mojang/renderpearl/api/textures/GpuTextureView;" + "Ljava/util/OptionalDouble;)Lcom/mojang/renderpearl/api/commands/RenderPass;"))
    private RenderPass avel$routeSkyPass(CommandEncoder encoder, Supplier<String> label, GpuTextureView color, Optional<Vector4fc> clearColor, GpuTextureView depth, OptionalDouble clearDepth, Operation<RenderPass> original) {
        GpuTextureView override = AvelSkyHooks.routeSkyPass(color);
        if (override == null) {
            return AvelSkyHooks.beginSkyPass(original.call(encoder, label, color, clearColor, depth, clearDepth));
        }
        return AvelSkyHooks.beginSkyPass(original.call(encoder, label, override, Optional.of(TRANSPARENT), depth, clearDepth));
    }

    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/api/commands/RenderPass;close()V"))
    private void avel$finishSkyPass(CallbackInfo ci) {
        AvelSkyHooks.finishSkyPass();
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void avel$leaveSky(CallbackInfo ci) {
        AvelSkyHooks.endSkyPass();
    }

    @WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/SkyRenderer;" + "renderSkyDisc(Lcom/mojang/renderpearl/api/commands/RenderPass;Lorg/joml/Vector3fc;)V"))
    private void avel$drawSkyDisc(SkyRenderer sky, RenderPass pass, Vector3fc color, Operation<Void> original) {
        if (AvelSkyHooks.beginSkyObject(SkyObject.SKY_DISC)) {
            try {
                original.call(sky, pass, color);
            } finally {
                AvelSkyHooks.endSkyObject();
            }
        }
    }

    @WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/SkyRenderer;renderSunriseAndSunset(" + "Lcom/mojang/renderpearl/api/commands/RenderPass;Lcom/mojang/blaze3d/vertex/PoseStack;" + "FLorg/joml/Vector4fc;)V"))
    private void avel$drawSunset(SkyRenderer sky, RenderPass pass, PoseStack poseStack, float sunAngle, Vector4fc color, Operation<Void> original) {
        if (AvelSkyHooks.beginSkyObject(SkyObject.SUNSET)) {
            try {
                original.call(sky, pass, poseStack, sunAngle, color);
            } finally {
                AvelSkyHooks.endSkyObject();
            }
        }
    }

    @WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/SkyRenderer;" + "renderDarkDisc(Lcom/mojang/renderpearl/api/commands/RenderPass;)V"))
    private void avel$drawVoidDisc(SkyRenderer sky, RenderPass pass, Operation<Void> original) {
        if (AvelSkyHooks.beginSkyObject(SkyObject.VOID_DISC)) {
            try {
                original.call(sky, pass);
            } finally {
                AvelSkyHooks.endSkyObject();
            }
        }
    }

    @WrapOperation(method = "renderSunMoonAndStars", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;rotateDegrees(Lcom/mojang/math/Axis;F)V", ordinal = 0))
    private void avel$tiltSunPath(PoseStack poseStack, Axis axis, float degrees, Operation<Void> original) {
        original.call(poseStack, axis, degrees);
        AvelSkyHooks.tiltSunPath(poseStack);
    }

    @WrapOperation(method = "renderSunMoonAndStars", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/SkyRenderer;renderSun(" + "Lcom/mojang/renderpearl/api/commands/RenderPass;FLcom/mojang/blaze3d/vertex/PoseStack;)V"))
    private void avel$drawSun(SkyRenderer sky, RenderPass pass, float rainBrightness, PoseStack poseStack, Operation<Void> original) {
        if (AvelSkyHooks.beginSkyObject(SkyObject.SUN)) {
            AvelCelestialTextures.beginSun();
            try {
                original.call(sky, pass, rainBrightness, poseStack);
            } finally {
                AvelCelestialTextures.end();
                AvelSkyHooks.endSkyObject();
            }
        }
    }

    @WrapOperation(method = "renderSunMoonAndStars", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/SkyRenderer;renderMoon(" + "Lcom/mojang/renderpearl/api/commands/RenderPass;Lnet/minecraft/world/level/MoonPhase;F" + "Lcom/mojang/blaze3d/vertex/PoseStack;)V"))
    private void avel$drawMoon(SkyRenderer sky, RenderPass pass, MoonPhase phase, float rainBrightness, PoseStack poseStack, Operation<Void> original) {
        if (AvelSkyHooks.beginSkyObject(SkyObject.MOON)) {
            AvelCelestialTextures.beginMoon();
            try {
                original.call(sky, pass, phase, rainBrightness, poseStack);
            } finally {
                AvelCelestialTextures.end();
                AvelSkyHooks.endSkyObject();
            }
        }
    }

    @WrapOperation(method = "renderSunMoonAndStars", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/SkyRenderer;renderStars(" + "Lcom/mojang/renderpearl/api/commands/RenderPass;FLcom/mojang/blaze3d/vertex/PoseStack;)V"))
    private void avel$drawStars(SkyRenderer sky, RenderPass pass, float starBrightness, PoseStack poseStack, Operation<Void> original) {
        if (AvelSkyHooks.beginSkyObject(SkyObject.STARS)) {
            try {
                original.call(sky, pass, starBrightness, poseStack);
            } finally {
                AvelSkyHooks.endSkyObject();
            }
        }
    }

    @ModifyArg(method = {"renderSkyDisc", "renderDarkDisc", "renderSun", "renderMoon", "renderStars", "renderSunriseAndSunset"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/DynamicGpuData;writeTransform(" + "Lorg/joml/Matrix4f;Lorg/joml/Vector4f;)Lcom/mojang/renderpearl/api/buffers/GpuBufferSlice;"), index = 1)
    private Vector4f avel$tintSkyObject(Vector4f colorModulator) {
        return AvelSkyHooks.tint(colorModulator);
    }

    @ModifyArg(method = {"drawCelestialBody", "renderStars"}, at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/RenderSystem;getCompiledPipeline(" + "Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;)" + "Lcom/mojang/renderpearl/api/pipeline/CompiledRenderPipeline;"))
    private RenderPipeline avel$maskSpriteAlpha(RenderPipeline pipeline) {
        return AvelSkyHooks.masksSkyAlpha() ? AvelHostPipelines.colorOnly(pipeline) : pipeline;
    }

    @WrapOperation(method = "drawCelestialBody", at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/api/commands/RenderPass;setUniform(Ljava/lang/String;" + "Lcom/mojang/renderpearl/api/textures/GpuTextureView;" + "Lcom/mojang/renderpearl/api/textures/GpuSampler;)V"))
    private void avel$overrideCelestialTexture(RenderPass pass, String name, GpuTextureView view, GpuSampler sampler, Operation<Void> original) {
        AbstractTexture texture = AvelCelestialTextures.texture();
        if (texture == null) original.call(pass, name, view, sampler);
        else original.call(pass, name, texture.getTextureView(), texture.getSampler());
    }

    @WrapOperation(method = "drawCelestialBody", at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/api/commands/RenderPass;setVertexBuffer(" + "ILcom/mojang/renderpearl/api/buffers/GpuBufferSlice;)V"))
    private void avel$overrideCelestialQuads(RenderPass pass, int slot, GpuBufferSlice vertices, Operation<Void> original) {
        if (AvelCelestialTextures.quads() == null) original.call(pass, slot, vertices);
        else original.call(pass, slot, AvelCelestialTextures.quads().slice());
    }
}
