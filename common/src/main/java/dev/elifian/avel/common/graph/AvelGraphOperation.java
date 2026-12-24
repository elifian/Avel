package dev.elifian.avel.common.graph;

import java.util.List;

/** Change an edit makes to a pipeline. */
public sealed interface AvelGraphOperation permits AvelGraphOperation.SetParameter, AvelGraphOperation.Enable, AvelGraphOperation.Disable, AvelGraphOperation.Insert, AvelGraphOperation.Replace, AvelGraphOperation.Remove, AvelGraphOperation.Move, AvelGraphOperation.Connect, AvelGraphOperation.Rebind, AvelGraphOperation.ChangeResource {
    /** Key of what the operation changes; edits of different owners with equal keys conflict. */
    String target();

    enum Placement {
        BEFORE, AFTER
    }

    record SetParameter(String parameter, double value) implements AvelGraphOperation {
        @Override
        public String target() {
            return "parameter:" + this.parameter;
        }
    }

    record Enable(String node) implements AvelGraphOperation {
        @Override
        public String target() {
            return "enabled:" + this.node;
        }
    }

    record Disable(String node) implements AvelGraphOperation {
        @Override
        public String target() {
            return "enabled:" + this.node;
        }
    }

    /**
     * Adds node at a position in program order, together with the resources it brings; a brought resource that
     * already exists must be identical. Existing nodes gain accesses to brought resources through {@link Connect}.
     */
    record Insert(AvelGraphPosition position, AvelGraphNode node, List<AvelGraphResource> resources) implements AvelGraphOperation {
        public Insert {
            resources = List.copyOf(resources);
        }

        @Override
        public String target() {
            return "node:" + this.node.id();
        }
    }

    /** Puts node in place of the node with the same id. */
    record Replace(AvelGraphNode node) implements AvelGraphOperation {
        @Override
        public String target() {
            return "node:" + this.node.id();
        }
    }

    record Remove(String node) implements AvelGraphOperation {
        @Override
        public String target() {
            return "node:" + this.node;
        }
    }

    /**
     * Takes node out of program order and puts it back at position, found in the pipeline without it. Keyed apart from
     * node, so it combines with a Replace or Disable of the same node.
     */
    record Move(String node, AvelGraphPosition position) implements AvelGraphOperation {
        @Override
        public String target() {
            return "order:" + this.node;
        }
    }

    /** Adds an access to an existing node. */
    record Connect(String node, AvelGraphAccess access) implements AvelGraphOperation {
        @Override
        public String target() {
            return "connect:" + this.node + ":" + this.access.resource();
        }
    }

    /**
     * Connects the shader bindings of node that read resource to replacement instead; the program keeps the name it
     * knows them by. Attachments and copies stay on resource.
     */
    record Rebind(String node, String resource, String replacement) implements AvelGraphOperation {
        @Override
        public String target() {
            return "rebind:" + this.node + ":" + this.resource;
        }
    }

    /** Puts resource in place of the resource with the same id. */
    record ChangeResource(AvelGraphResource resource) implements AvelGraphOperation {
        @Override
        public String target() {
            return "resource:" + this.resource.id();
        }
    }
}
