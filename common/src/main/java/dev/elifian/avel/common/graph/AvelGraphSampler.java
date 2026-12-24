package dev.elifian.avel.common.graph;

/**
 * How shaders sample a texture resource. Depth comparison is not part of it: it follows the sampler type the shader
 * binds, such as a shadow sampler.
 *
 * @param mipFilter filter between mip levels; {@link MipFilter#NONE} samples the base level, except where a mipmap
 *        node filled the levels of the contents read: there levels blend like {@code filter}
 */
public record AvelGraphSampler(Filter filter, MipFilter mipFilter, Wrap wrap) {
    public static final AvelGraphSampler LINEAR_CLAMP = new AvelGraphSampler(Filter.LINEAR, MipFilter.NONE, Wrap.CLAMP_TO_EDGE);
    public static final AvelGraphSampler NEAREST_CLAMP = new AvelGraphSampler(Filter.NEAREST, MipFilter.NONE, Wrap.CLAMP_TO_EDGE);

    public enum Filter {
        NEAREST, LINEAR
    }

    public enum MipFilter {
        NONE, NEAREST, LINEAR
    }

    public enum Wrap {
        CLAMP_TO_EDGE, REPEAT
    }
}
