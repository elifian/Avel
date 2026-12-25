package dev.elifian.avel.common.runtime.graph;

import dev.elifian.avel.common.graph.AvelFramePlan;
import dev.elifian.avel.common.graph.AvelGraphAnchor;
import org.jetbrains.annotations.Nullable;

/**
 * Runtime form of one {@link AvelFramePlan}, built when the plan binds: per step its slot tables, render pass
 * descriptors and effect, per scene step and segment a draw table indexed by {@link AvelDrawKey#slot()}. It owns all of
 * them; nothing it hands out outlives it.
 *
 * <p>Render thread only. The runtime closes it after a newer plan has replaced it and the GPU has finished the frame
 * that used it. Steps are indexed as in {@link AvelFramePlan#steps()}.
 */
public interface AvelBoundPlan {
    AvelFramePlan plan();

    /**
     * Returns the slot table of a {@code Fullscreen} or {@code Compute} step for the element set; built at bind, so no
     * allocation.
     */
    AvelSlotTable slots(int step, int elementSet);

    /**
     * Returns the binding of the segment member that draws the key's class, or null when no member draws it or its
     * variant is still compiling or failed. One array read; the first sighting of a key grows the table once.
     */
    @Nullable AvelDrawBinding segmentDraw(AvelGraphAnchor anchor, AvelDrawKey key, int elementSet);

    /** Returns the binding of a scene step outside the segments (shadow and custom views), as {@link #segmentDraw}. */
    @Nullable AvelDrawBinding stepDraw(int step, AvelDrawKey key, int elementSet);

    /** Returns the effect registered under the effect id of an {@code External} step. */
    AvelGraphEffect effect(int step);

    /** Returns the source registered for the view of a scene step outside the segments. */
    AvelSceneSource sceneSource(int step);

    void close();
}
