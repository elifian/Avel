package dev.elifian.avel.common.graph;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Immutable compiled frame. The executor walks {@link #steps()} every frame; between steps it hands each
 * {@link #segment(AvelGraphAnchor) segment} to the host, which issues that geometry through the segment's draw steps.
 * Per-frame state lives in {@link AvelPlanState}, so running a plan allocates nothing. The executor clears every
 * texture whose contents carry over between frames to its clear value when it creates it, both textures of a pair.
 */
public final class AvelFramePlan {
    private final String dimension;
    private final List<AvelPlanStep> steps;
    private final List<AvelPlanResource> resources;
    private final List<AvelPlanTexture> textures;
    private final List<AvelPlanSegment> segments;
    private final List<String> flags;
    private final List<AvelGraphParameter> parameters;
    private final Map<String, Integer> resourceIndex = new HashMap<>();
    private final Map<String, Integer> flagIndex = new HashMap<>();
    private final Map<String, Integer> parameterIndex = new HashMap<>();
    private final Map<String, Integer> nodeStep = new HashMap<>();

    /**
     * @param segments one per {@link AvelGraphAnchor}, in anchor order
     * @param parameters live parameters with their values when compiled
     */
    AvelFramePlan(String dimension, List<AvelPlanStep> steps, List<AvelPlanResource> resources, List<AvelPlanTexture> textures, List<AvelPlanSegment> segments, List<String> flags, List<AvelGraphParameter> parameters) {
        this.dimension = dimension;
        this.steps = List.copyOf(steps);
        this.resources = List.copyOf(resources);
        this.textures = List.copyOf(textures);
        this.segments = List.copyOf(segments);
        this.flags = List.copyOf(flags);
        this.parameters = List.copyOf(parameters);
        for (int i = 0; i < this.resources.size(); i++) this.resourceIndex.put(this.resources.get(i).id(), i);
        for (int i = 0; i < this.flags.size(); i++) this.flagIndex.put(this.flags.get(i), i);
        for (int i = 0; i < this.parameters.size(); i++) this.parameterIndex.put(this.parameters.get(i).id(), i);
        for (int i = 0; i < this.steps.size(); i++) {
            if (this.steps.get(i) instanceof AvelPlanStep.Run run) this.nodeStep.put(run.node().id(), i);
        }
    }

    public String dimension() {
        return this.dimension;
    }

    public List<AvelPlanStep> steps() {
        return this.steps;
    }

    public List<AvelPlanResource> resources() {
        return this.resources;
    }

    public List<AvelPlanTexture> textures() {
        return this.textures;
    }

    public AvelPlanSegment segment(AvelGraphAnchor anchor) {
        return this.segments.get(anchor.ordinal());
    }

    /** Host flags the runtime conditions test, by input index. */
    public List<String> flags() {
        return this.flags;
    }

    /** Live parameters by input index, with the values they had when compiled. */
    public List<AvelGraphParameter> parameters() {
        return this.parameters;
    }

    /** Returns the index of the resource, or -1 when the plan doesn't use it. */
    public int resourceIndex(String id) {
        return this.resourceIndex.getOrDefault(id, -1);
    }

    /** Returns the input index of the host flag, or -1 when no condition tests it. */
    public int flagIndex(String name) {
        return this.flagIndex.getOrDefault(name, -1);
    }

    /** Returns the input index of the live parameter, or -1 when the parameter is not live. */
    public int parameterIndex(String id) {
        return this.parameterIndex.getOrDefault(id, -1);
    }

    /** Returns the step that runs the node, or -1 when the node was disabled, folded away or culled. */
    public int stepOf(String node) {
        return this.nodeStep.getOrDefault(node, -1);
    }

    public AvelPlanState newState() {
        return new AvelPlanState(this);
    }
}
