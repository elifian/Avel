//#file-if MC >= 26.3
package dev.elifian.avel.common.runtime.coreshader;

import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import dev.elifian.avel.common.api.shader.AvelCoreBlend;
import dev.elifian.avel.common.mixin.render.client.vk.RenderTypeInvoker;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;

public final class AvelCorePipelineFactory {
    private static final DepthStencilState NO_DEPTH_WRITE = new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false);

    private AvelCorePipelineFactory() {
    }

    public static RenderType renderType(Identifier shader, VertexFormat format, Map<Integer, Identifier> textures, AvelCoreBlend blend, boolean cull) {
        RenderSetup.RenderSetupBuilder setup = RenderSetup.builder(pipeline(shader, format, textures, blend, cull)).useLightmap().useOverlay();
        for (Map.Entry<Integer, Identifier> texture : textures.entrySet()) {
            setup.withTexture("Sampler" + texture.getKey(), texture.getValue());
        }
        if (blend == AvelCoreBlend.TRANSLUCENT) setup.sortOnUpload();
        return RenderTypeInvoker.avel$create(name(shader, blend, cull), setup.createRenderSetup());
    }

    public static RenderPipeline pipeline(Identifier shader, VertexFormat format, Map<Integer, Identifier> textures, AvelCoreBlend blend, boolean cull) {
        Identifier program = shader.withPath("core/" + shader.getPath());
        BindGroupLayout.Builder bindings = BindGroupLayout.builder();
        for (int unit : textures.keySet()) bindings.withUniform("Sampler" + unit, UniformType.COMBINED_IMAGE_SAMPLER);
        bindings.withUniform("Sampler1", UniformType.COMBINED_IMAGE_SAMPLER);
        bindings.withUniform("Sampler2", UniformType.COMBINED_IMAGE_SAMPLER);
        bindings.withUniform(AvelCoreUniformBuffers.USER_BLOCK, UniformType.UNIFORM_BUFFER);
        RenderPipeline.Builder builder = RenderPipeline.builder()
                .withLocation(shader.withPath("pipeline/" + name(shader, blend, cull)))
                .withVertexShader(program)
                .withFragmentShader(program)
                .withBindGroupLayout(BindGroupLayouts.GLOBALS)
                .withBindGroupLayout(BindGroupLayouts.PROJECTION)
                .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
                .withBindGroupLayout(BindGroupLayouts.FOG)
                .withBindGroupLayout(BindGroupLayouts.LIGHTING)
                .withBindGroupLayout(bindings.build())
                .withVertexBinding(0, format)
                .withPrimitiveTopology(PrimitiveTopology.QUADS)
                .withCull(cull);
        if (blend == AvelCoreBlend.OPAQUE) builder.withColorTargetState(ColorTargetState.DEFAULT);
        if (blend == AvelCoreBlend.TRANSLUCENT) {
            builder.withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT));
        }
        if (blend == AvelCoreBlend.ADDITIVE) {
            builder.withColorTargetState(new ColorTargetState(BlendFunction.ADDITIVE)).withDepthStencilState(NO_DEPTH_WRITE);
        } else {
            builder.withDepthStencilState(DepthStencilState.DEFAULT);
        }
        return builder.build();
    }

    private static String name(Identifier shader, AvelCoreBlend blend, boolean cull) {
        return "avsl_" + shader.getNamespace() + "_" + shader.getPath() + "_" + blend.name().toLowerCase(Locale.ROOT) + (cull ? "" : "_no_cull");
    }
}
