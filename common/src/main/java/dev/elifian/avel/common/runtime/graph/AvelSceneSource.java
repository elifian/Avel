package dev.elifian.avel.common.runtime.graph;

import dev.elifian.avel.common.graph.AvelGraphWork;

/**
 * Makes the host draw the scene of a view other than the camera for one {@code SceneDraw} step: the shadow view, or a
 * custom view a mod or native pack registers. The batches it causes reach {@link AvelSceneDraws} while the executor
 * holds that step's table open.
 *
 * <p>Runs on the render thread inside a block of free steps, like {@link AvelGraphEffect}. The step's classes are
 * the work's draw filter; a source draws nothing outside it.
 */
public interface AvelSceneSource {
    void draw(AvelGraphWork.SceneDraw work, AvelEffectContext context);
}
