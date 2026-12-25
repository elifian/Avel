//#file-if MC >= 26.3
package dev.elifian.avel.common.mixin.render.client.vk;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.ShaderSource;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import com.mojang.renderpearl.frontend.shaders.PipelineBuilder;
import dev.elifian.avel.common.runtime.coreshader.AvelCorePipelineShaders;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(PipelineBuilder.class)
abstract class PipelineBuilderMixin {
    @WrapOperation(method = "generateBackendCreateInfo", at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/frontend/shaders/PipelineBuilder;loadShaderSource(Lnet/minecraft/resources/Identifier;Lcom/mojang/renderpearl/api/pipeline/ShaderType;Lcom/mojang/renderpearl/api/pipeline/ShaderSource;)Ljava/lang/String;"))
    private String avel$loadCoreShader(Identifier id, ShaderType type, ShaderSource shaderSource, Operation<String> original, @Local(argsOnly = true) RenderPipeline pipeline) {
        String source = shaderSource.getShader(id, type);
        if (source != null) return original.call(id, type, shaderSource);
        String generated = AvelCorePipelineShaders.source(pipeline, id, type);
        return generated != null ? generated : original.call(id, type, shaderSource);
    }
}
