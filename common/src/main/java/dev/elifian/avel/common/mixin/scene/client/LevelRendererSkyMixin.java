package dev.elifian.avel.common.mixin.scene.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.PoseStack;
//#if MC >= 1.21.1
import com.mojang.blaze3d.vertex.MeshData;
//#else
//$$ import com.mojang.blaze3d.vertex.BufferBuilder;
//#endif
import dev.elifian.avel.common.world.AvelRuntime.SkyObject;
import dev.elifian.avel.common.world.hook.AvelSkyHooks;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LevelRenderer.class)
public abstract class LevelRendererSkyMixin {
    private static final int SKY_DISC_DRAW = 0;
    private static final int STARS_DRAW = 1;
    private static final int VOID_DISC_DRAW = 2;
    private static final int SUNSET_DRAW = 0;
    private static final int SUN_DRAW = 1;
    private static final int MOON_DRAW = 2;
    private static final int CELESTIAL_YAW_ROTATION = 3;

    private static final String VERTEX_BUFFER_DRAW =
            "Lcom/mojang/blaze3d/vertex/VertexBuffer;drawWithShader(Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;"
            + "Lnet/minecraft/client/renderer/ShaderInstance;)V";
//#if MC >= 1.21.1
    private static final String UPLOADER_DRAW =
            "Lcom/mojang/blaze3d/vertex/BufferUploader;drawWithShader(Lcom/mojang/blaze3d/vertex/MeshData;)V";
//#else
    //$$ private static final String UPLOADER_DRAW =
            //$$ "Lcom/mojang/blaze3d/vertex/BufferUploader;drawWithShader(Lcom/mojang/blaze3d/vertex/"
            //$$ + "BufferBuilder$RenderedBuffer;)V";
//#endif

    @WrapOperation(method = "renderSky", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/vertex/PoseStack;mulPose(Lorg/joml/Quaternionf;)V",
            ordinal = CELESTIAL_YAW_ROTATION))
    private void avel$tiltSunPath(PoseStack poseStack, Quaternionf rotation, Operation<Void> original) {
        original.call(poseStack, rotation);
        AvelSkyHooks.tiltSunPath(poseStack);
    }

    @WrapOperation(method = "renderSky", at = @At(value = "INVOKE", target = VERTEX_BUFFER_DRAW,
            ordinal = SKY_DISC_DRAW))
    private void avel$drawSkyDisc(VertexBuffer buffer, Matrix4f modelView, Matrix4f projection,
            ShaderInstance shader, Operation<Void> original) {
        avel$drawSkyObject(SkyObject.SKY_DISC, buffer, modelView, projection, shader, original);
    }

    @WrapOperation(method = "renderSky", at = @At(value = "INVOKE", target = VERTEX_BUFFER_DRAW, ordinal = STARS_DRAW))
    private void avel$drawStars(VertexBuffer buffer, Matrix4f modelView, Matrix4f projection,
            ShaderInstance shader, Operation<Void> original) {
        avel$drawSkyObject(SkyObject.STARS, buffer, modelView, projection, shader, original);
    }

    @WrapOperation(method = "renderSky", at = @At(value = "INVOKE", target = VERTEX_BUFFER_DRAW,
            ordinal = VOID_DISC_DRAW))
    private void avel$drawVoidDisc(VertexBuffer buffer, Matrix4f modelView, Matrix4f projection,
            ShaderInstance shader, Operation<Void> original) {
        avel$drawSkyObject(SkyObject.VOID_DISC, buffer, modelView, projection, shader, original);
    }

//#if MC >= 1.21.1
    @WrapOperation(method = "renderSky", at = @At(value = "INVOKE", target = UPLOADER_DRAW, ordinal = SUNSET_DRAW))
    private void avel$drawSunset(MeshData mesh, Operation<Void> original) {
        avel$drawSkyObject(SkyObject.SUNSET, mesh, original);
    }

    @WrapOperation(method = "renderSky", at = @At(value = "INVOKE", target = UPLOADER_DRAW, ordinal = SUN_DRAW))
    private void avel$drawSun(MeshData mesh, Operation<Void> original) {
        avel$drawSkyObject(SkyObject.SUN, mesh, original);
    }

    @WrapOperation(method = "renderSky", at = @At(value = "INVOKE", target = UPLOADER_DRAW, ordinal = MOON_DRAW))
    private void avel$drawMoon(MeshData mesh, Operation<Void> original) {
        avel$drawSkyObject(SkyObject.MOON, mesh, original);
    }

    private static void avel$drawSkyObject(SkyObject object, MeshData mesh, Operation<Void> original) {
        if (!AvelSkyHooks.beginSkyObject(object)) {
            mesh.close();
            return;
        }
        try {
            original.call(mesh);
        } finally {
            AvelSkyHooks.endSkyObject();
        }
    }
//#else
    //$$ @WrapOperation(method = "renderSky", at = @At(value = "INVOKE", target = UPLOADER_DRAW, ordinal = SUNSET_DRAW))
    //$$ private void avel$drawSunset(BufferBuilder.RenderedBuffer mesh, Operation<Void> original) {
        //$$ avel$drawSkyObject(SkyObject.SUNSET, mesh, original);
    //$$ }
//$$
    //$$ @WrapOperation(method = "renderSky", at = @At(value = "INVOKE", target = UPLOADER_DRAW, ordinal = SUN_DRAW))
    //$$ private void avel$drawSun(BufferBuilder.RenderedBuffer mesh, Operation<Void> original) {
        //$$ avel$drawSkyObject(SkyObject.SUN, mesh, original);
    //$$ }
//$$
    //$$ @WrapOperation(method = "renderSky", at = @At(value = "INVOKE", target = UPLOADER_DRAW, ordinal = MOON_DRAW))
    //$$ private void avel$drawMoon(BufferBuilder.RenderedBuffer mesh, Operation<Void> original) {
        //$$ avel$drawSkyObject(SkyObject.MOON, mesh, original);
    //$$ }
//$$
    //$$ private static void avel$drawSkyObject(SkyObject object, BufferBuilder.RenderedBuffer mesh,
            //$$ Operation<Void> original) {
        //$$ if (!AvelSkyHooks.beginSkyObject(object)) {
            //$$ mesh.release();
            //$$ return;
        //$$ }
        //$$ try {
            //$$ original.call(mesh);
        //$$ } finally {
            //$$ AvelSkyHooks.endSkyObject();
        //$$ }
    //$$ }
//#endif

    private static void avel$drawSkyObject(SkyObject object, VertexBuffer buffer, Matrix4f modelView,
            Matrix4f projection, ShaderInstance shader, Operation<Void> original) {
        if (!AvelSkyHooks.beginSkyObject(object)) {
            return;
        }
        try {
            original.call(buffer, modelView, projection, shader);
        } finally {
            AvelSkyHooks.endSkyObject();
        }
    }
}
