//#file-if MC >= 26.3
package dev.elifian.avel.common.mixin.render.client.vk;

import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import dev.elifian.avel.common.runtime.coreshader.AvelCoreUniformBuffers;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PreparedRenderType.class)
abstract class PreparedRenderTypeMixin {
    @Inject(method = "draw", at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/api/commands/RenderPass;drawIndexed(IIIII)V"))
    private void avel$bindCoreShaderUniforms(StagedVertexBuffer.ExecuteInfo info, RenderPass renderPass, RenderPipeline renderPipeline, CallbackInfo ci) {
        AvelCoreUniformBuffers.bind(renderPass, renderPipeline);
    }
}
