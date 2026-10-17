package dev.elifian.avel.common.mixin.render.client.gl;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.elifian.avel.common.runtime.material.AvelTranslucentEntityDraws;
import net.minecraft.client.renderer.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
//#if MC >= 1.21.1
import com.mojang.blaze3d.vertex.MeshData;
//#else
//$$ import com.mojang.blaze3d.vertex.BufferBuilder;
//$$ import org.spongepowered.asm.mixin.Final;
//$$ import org.spongepowered.asm.mixin.Shadow;
//#endif

@Mixin(RenderType.class)
abstract class RenderTypeMixin {
//#if MC >= 1.21.1
    @WrapOperation(method = "draw", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/vertex/BufferUploader;drawWithShader(Lcom/mojang/blaze3d/vertex/MeshData;)V"))
    private void avel$holdTranslucentEntityDraw(MeshData mesh, Operation<Void> original) {
        RenderType type = (RenderType) (Object) this;
        if (!type.sortOnUpload() || !AvelTranslucentEntityDraws.hold(type, mesh)) {
            original.call(mesh);
        }
    }
//#else
    //$$ @Shadow
    //$$ @Final
    //$$ private boolean sortOnUpload;
//$$
    //$$ @WrapOperation(method = "end", at = @At(value = "INVOKE",
            //$$ target = "Lcom/mojang/blaze3d/vertex/BufferUploader;"
            //$$ + "drawWithShader(Lcom/mojang/blaze3d/vertex/BufferBuilder$RenderedBuffer;)V"))
    //$$ private void avel$holdTranslucentEntityDraw(BufferBuilder.RenderedBuffer mesh,
            //$$ Operation<Void> original) {
        //$$ if (!this.sortOnUpload || !AvelTranslucentEntityDraws.hold((RenderType) (Object) this, mesh)) {
            //$$ original.call(mesh);
        //$$ }
    //$$ }
//#endif
}
