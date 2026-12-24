package dev.elifian.avel.common.pack.graph;

import dev.elifian.avel.common.glsl.program.AvelProgramSource;
import dev.elifian.avel.common.graph.AvelGraphAccess;
import dev.elifian.avel.common.graph.AvelGraphClear;
import dev.elifian.avel.common.graph.AvelGraphResource;
import dev.elifian.avel.common.graph.AvelGraphSampler;
import dev.elifian.avel.common.graph.AvelGraphSize;
import java.util.List;
import java.util.Map;

/**
 * What the importer needs from a classic pack that only the runtime knows: the outputs and samplers of the transformed
 * program and the target settings the runtime parses. {@code AvelIrisFacts} answers it; each method names its source.
 */
public interface AvelIrisRuntimeFacts {
    /**
     * Color buffers the program draws to, in attachment order, from its DRAWBUFFERS or RENDERTARGETS directive or, without
     * one, from the highest output location the transformer found.
     */
    int[] drawBuffers(AvelProgramSource program);

    /**
     * Non-attachment accesses of the program, with resource ids from {@link AvelIrisGraphImporter}: what
     * {@code AvelIrisSamplers} binds to its active samplers and images, and
     * {@link AvelIrisGraphImporter#bufferObjectAccesses} over its preprocessed stages.
     *
     * @param writtenColorBuffers bit mask of color buffers already written in the pass group, which hides the
     *     custom textures that override them
     */
    List<AvelGraphAccess> reads(AvelProgramSource program, int writtenColorBuffers);

    /**
     * Source of each active sampler of the program under the same rules as {@link #reads}: a resource id that reads
     * also emits, or the name of a host texture such as the albedo, lightmap or a scene depth.
     */
    Map<String, String> samplers(AvelProgramSource program, int writtenColorBuffers);

    /** Settings of one color buffer: {@code AvelTargetSettings} color spec and declared size. */
    AvelIrisTarget colorTarget(int index);

    /** Settings of one shadow color buffer: {@code AvelTargetSettings} format, clear, clear color, mipmap and filter flags. */
    AvelIrisTarget shadowColor(int index);

    /** Settings of one shadow depth texture: {@code AvelTargetSettings} mipmap and filter flags. */
    AvelIrisTarget shadowDepth(int index);

    /**
     * Custom images of the pack with ids from {@link AvelIrisGraphImporter#image}: {@code AvelImageDeclaration.parse}
     * over the {@code image.*} properties; images that clear are cleared at frame start, the rest keep their contents.
     * Only 3D images have a depth above 1; images that follow the render size round {@link AvelGraphSize.Rounding#DOWN}.
     */
    List<AvelGraphResource.Texture> images();

    /**
     * One render target as the runtime declares it.
     *
     * @param clears whether the frame starts from {@code clearColor}; otherwise the contents carry over
     * @param hasExplicitClearColor whether the pack set the clear color; the scene color clears to fog otherwise
     * @param isMipmapped whether the settings themselves ask for a mip chain, besides the passes that request one
     * @param sampler base sampler without mipmaps: clamped, and comparing for shadow depth with hardware filtering
     */
    record AvelIrisTarget(String format, AvelGraphSize size, boolean clears, AvelGraphClear.Color clearColor, boolean hasExplicitClearColor, boolean isMipmapped, AvelGraphSampler sampler) {
    }
}
