package dev.elifian.avel.common.shader.link;

/** How a linked entry sees one pack option. */
public enum AvelOptionMode {
    /** Replaced by its value before emission; branches it decides are removed and the value enters the variant key. */
    CONSTANT,
    /** A Vulkan specialization constant: one shader text, the value is supplied when the pipeline is created. */
    SPECIALIZATION,
    /** A uniform the runtime updates every frame without recompiling. */
    LIVE
}
