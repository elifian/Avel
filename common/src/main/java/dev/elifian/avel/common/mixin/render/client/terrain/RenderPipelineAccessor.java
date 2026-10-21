//#file-if MC >= 26.3
package dev.elifian.avel.common.mixin.render.client.terrain;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import java.util.List;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(RenderPipeline.class)
public interface RenderPipelineAccessor {
    @Mutable
    @Accessor("vertexFormatPerBuffer")
    void avel$setVertexFormats(List<VertexFormat> formats);
}
