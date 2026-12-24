package dev.elifian.avel.common.graph;

import java.util.List;

/** Immutable description of a frame: views, resources, nodes in program order and parameters, all with stable ids. */
public record AvelGraphPipeline(List<AvelGraphView> views, List<AvelGraphResource> resources, List<AvelGraphNode> nodes, List<AvelGraphParameter> parameters) {
    public AvelGraphPipeline {
        views = List.copyOf(views);
        resources = List.copyOf(resources);
        nodes = List.copyOf(nodes);
        parameters = List.copyOf(parameters);
    }

    /** Returns the view with this id, or null. */
    public AvelGraphView view(String id) {
        for (AvelGraphView view : this.views) {
            if (view.id().equals(id)) return view;
        }
        return null;
    }

    /** Segment a node belongs to: that of the first class of a main-view scene draw, null for every other node. */
    public AvelGraphAnchor anchorOf(AvelGraphNode node) {
        if (!(node.work() instanceof AvelGraphWork.SceneDraw draw)) return null;
        if (!(view(draw.view()) instanceof AvelGraphView.Camera)) return null;
        return draw.filter().first().anchor();
    }

    /** Returns the resource with this id, or null. */
    public AvelGraphResource resource(String id) {
        for (AvelGraphResource resource : this.resources) {
            if (resource.id().equals(id)) return resource;
        }
        return null;
    }

    /** Returns the node with this id, or null. */
    public AvelGraphNode node(String id) {
        int index = nodeIndex(id);
        return index < 0 ? null : this.nodes.get(index);
    }

    /** Returns the program position of the node with this id, or -1. */
    public int nodeIndex(String id) {
        for (int i = 0; i < this.nodes.size(); i++) {
            if (this.nodes.get(i).id().equals(id)) return i;
        }
        return -1;
    }

    /** Returns the parameter with this id, or null. */
    public AvelGraphParameter parameter(String id) {
        for (AvelGraphParameter parameter : this.parameters) {
            if (parameter.id().equals(id)) return parameter;
        }
        return null;
    }

    public AvelGraphPipeline withResources(List<AvelGraphResource> resources) {
        return new AvelGraphPipeline(this.views, resources, this.nodes, this.parameters);
    }

    public AvelGraphPipeline withNodes(List<AvelGraphNode> nodes) {
        return new AvelGraphPipeline(this.views, this.resources, nodes, this.parameters);
    }

    public AvelGraphPipeline withParameters(List<AvelGraphParameter> parameters) {
        return new AvelGraphPipeline(this.views, this.resources, this.nodes, parameters);
    }
}
