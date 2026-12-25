package dev.elifian.avel.common.runtime.coreshader;

import dev.elifian.avel.common.api.shader.AvelCoreBlend;
import dev.elifian.avel.common.api.shader.AvelCoreRenderTypeBuilder;
import dev.elifian.avel.common.api.shader.AvelCoreShaders;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.ResourceLocation;
//#if MC >= 26.3
//$$ import com.mojang.blaze3d.vertex.VertexFormat;
//$$ import com.mojang.renderpearl.api.pipeline.RenderPipeline;
//$$ import net.minecraft.client.renderer.RenderType;
//#else
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderType;
//#endif

public final class AvelCoreShaderRegistry implements AvelCoreShaders, AvelCoreRenderTypeBuilder.Factory {
    private final Map<String, AvelCoreUniformValues> uniforms = new ConcurrentHashMap<>();

    @Override
    public AvelCoreUniformValues uniforms(ResourceLocation shader) {
        return this.uniforms.computeIfAbsent(shader.toString(), name -> new AvelCoreUniformValues(shader));
    }

    @Override
    public AvelCoreRenderTypeBuilder renderType(ResourceLocation shader) {
        return new AvelCoreRenderTypeBuilder(shader, this);
    }

    @Override
    public RenderType createRenderType(ResourceLocation shader, VertexFormat format, Map<Integer, ResourceLocation> textures, AvelCoreBlend blend, boolean cull) {
//#if MC >= 26.3
        //$$ return AvelCorePipelineFactory.renderType(shader, format, textures, blend, cull);
//#else
        return AvelCoreShaderRenderType.create(shader, format, textures, blend, cull);
//#endif
    }

    public AvelCoreUniformValues existing(String shader) {
        return this.uniforms.get(shader);
    }

    public void reload() {
        for (AvelCoreUniformValues values : this.uniforms.values()) values.reload();
    }

//#if MC >= 26.3
    //$$ @Override
    //$$ public RenderPipeline createPipeline(ResourceLocation shader, VertexFormat format, Map<Integer, ResourceLocation> textures, AvelCoreBlend blend, boolean cull) {
        //$$ return AvelCorePipelineFactory.pipeline(shader, format, textures, blend, cull);
    //$$ }
//#endif
}
