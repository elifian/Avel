package dev.elifian.avel.common.pack.graph;

import dev.elifian.avel.common.graph.AvelGraphAccess;
import dev.elifian.avel.common.graph.AvelGraphNode;
import dev.elifian.avel.common.graph.AvelGraphWork;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Ids of the views, resources and flags the host provides to every pack graph, classic or native. */
public final class AvelHostGraphIds {
    public static final String CAMERA = "camera";
    public static final String SHADOW = "shadow";
    public static final String OUTPUT = "output";
    public static final String MAIN_DEPTH = "depthtex0";
    public static final String DEPTH_WITHOUT_TRANSLUCENTS = "depthtex1";
    public static final String DEPTH_WITHOUT_HAND = "depthtex2";
    public static final String SHADOW_DEPTH = "shadowtex0";
    public static final String SHADOW_DEPTH_WITHOUT_TRANSLUCENTS = "shadowtex1";
    /** Opaque terrain depth the temporal upscaler reads. */
    public static final String OPAQUE_TERRAIN_DEPTH = "avel_opaqueTerrainDepth";
    /** Host flag of the frames that draw the shadow map; shadow work and the clears of shadow map sized resources run on them only. */
    public static final String SHADOW_FRAME = "shadow_frame";
    /** Host flag of the frames that redraw the whole shadow map and clear it first: {@code CacheUpdate.DIRECT}. */
    public static final String SHADOW_REDRAW = "shadow_redraw";
    /** Host flag of the first frame of a pipeline, when setup passes run. */
    public static final String SETUP_FRAME = "setup_frame";
    /** Host flag of frames whose projection is jittered for temporal upscaling. */
    public static final String JITTERED = "jittered";
    public static final String DEPTH_FORMAT = "DEPTH32F";
    public static final String OUTPUT_FORMAT = "RGBA8";

    private AvelHostGraphIds() {
    }

    /**
     * Resources the shadow scene draws render into or store to. Their clears run on {@link #SHADOW_REDRAW} frames only: on
     * the other frames the shadow scene restores them from its caster cache or does not draw, so a cleared image would lose
     * what it stored. Other shadow map sized resources clear on every shadow frame.
     */
    public static Set<String> shadowSceneTargets(List<AvelGraphNode> nodes) {
        Set<String> targets = new HashSet<>();
        for (AvelGraphNode node : nodes) {
            if (!(node.work() instanceof AvelGraphWork.SceneDraw draw) || !draw.view().equals(SHADOW)) continue;
            for (AvelGraphAccess access : node.accesses()) {
                if (access.usage().writes()) targets.add(access.resource());
            }
        }
        return targets;
    }
}
