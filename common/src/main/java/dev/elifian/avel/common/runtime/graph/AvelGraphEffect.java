package dev.elifian.avel.common.runtime.graph;

/**
 * Work of an {@code External} node, registered under the node's effect id: built-in effects (temporal and spatial
 * upscaling, post stack, centre depth, scene depth merge, shadow finish) and mod callbacks.
 *
 * <p>Runs on the render thread inside a block of free steps: host state is captured, the step's barriers are issued
 * and its condition held. It touches only the resources the node declares, and leaves no pass open.
 */
public interface AvelGraphEffect {
    void run(AvelEffectContext context);

    /** Whether the pipelines the effect runs have linked; a plan that runs the effect is not swapped in before. */
    default boolean isReady() {
        return true;
    }

    /** Releases the GPU objects the effect owns outside the graph; called once when its runtime unloads. */
    void close();
}
