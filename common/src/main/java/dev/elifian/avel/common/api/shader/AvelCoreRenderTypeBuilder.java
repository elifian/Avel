package dev.elifian.avel.common.api.shader;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import dev.elifian.chaoslib.common.api.ChaosApi;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.resources.ResourceLocation;
//#if MC >= 26.3
//$$ import com.mojang.renderpearl.api.pipeline.RenderPipeline;
//$$ import com.mojang.blaze3d.vertex.VertexFormat;
//$$ import dev.elifian.avel.common.runtime.coreshader.AvelCorePipelineFactory;
//$$ import net.minecraft.client.renderer.RenderType;
//#else
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.elifian.avel.common.runtime.coreshader.AvelCoreShaderRenderType;
import net.minecraft.client.renderer.RenderType;
//#endif

/** Quad render type for a core shader with the overlay and lightmap bound; defaults to the entity vertex format, opaque and culled. */
@ChaosApi.Since("0.1.0")
public final class AvelCoreRenderTypeBuilder {
    private static final int OVERLAY_UNIT = 1;
    private static final int LIGHTMAP_UNIT = 2;
    private static final int LAST_UNIT = 11;

    private final ResourceLocation shader;
    private final Map<Integer, ResourceLocation> textures = new TreeMap<>();
    //#if MC >= 26.3
    //$$ private VertexFormat format = DefaultVertexFormat.ENTITY;
    //#else
    private VertexFormat format = DefaultVertexFormat.NEW_ENTITY;
    //#endif
    private AvelCoreBlend blend = AvelCoreBlend.OPAQUE;
    private boolean cull = true;

    public AvelCoreRenderTypeBuilder(ResourceLocation shader) {
        this.shader = shader;
    }

    public AvelCoreRenderTypeBuilder format(VertexFormat format) {
        this.format = format;
        return this;
    }

    /** Binds the texture as {@code Sampler0}. */
    public AvelCoreRenderTypeBuilder texture(ResourceLocation texture) {
        return texture(0, texture);
    }

    /** Binds the texture as {@code Sampler<unit>}, read in AvelSL through {@code texture name = unit;}; units 1 and 2 hold the overlay and lightmap. */
    public AvelCoreRenderTypeBuilder texture(int unit, ResourceLocation texture) {
        if (unit < 0 || unit > LAST_UNIT || unit == OVERLAY_UNIT || unit == LIGHTMAP_UNIT) {
            throw new IllegalArgumentException("Texture unit " + unit + " is not 0 or 3-" + LAST_UNIT);
        }
        this.textures.put(unit, texture);
        return this;
    }

    public AvelCoreRenderTypeBuilder blend(AvelCoreBlend blend) {
        this.blend = blend;
        return this;
    }

    public AvelCoreRenderTypeBuilder cull(boolean cull) {
        this.cull = cull;
        return this;
    }

    public RenderType build() {
        //#if MC >= 26.3
        //$$ return AvelCorePipelineFactory.renderType(this.shader, this.format, this.textures, this.blend, this.cull);
        //#else
        return AvelCoreShaderRenderType.create(this.shader, this.format, this.textures, this.blend, this.cull);
        //#endif
    }

    //#if MC >= 26.3
    //$$ /** The pipeline alone, for drawing in your own render pass; bind {@link AvelCoreUniforms#slice()} as {@code AvslUniforms}. */
    //$$ public RenderPipeline pipeline() {
        //$$ return AvelCorePipelineFactory.pipeline(this.shader, this.format, this.textures, this.blend, this.cull);
    //$$ }
    //#endif
}
