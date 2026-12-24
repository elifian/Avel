package dev.elifian.avel.common.graph;

import java.util.List;

/**
 * Unit of frame work. Declaration order in the pipeline is program order: a read sees the latest earlier write of
 * the same resource.
 *
 * @param isEnabled whether the node exists in the compiled plan at all; condition decides per frame
 */
public record AvelGraphNode(String id, AvelGraphWork work, List<AvelGraphAccess> accesses, AvelGraphCondition condition, AvelGraphPin pin, boolean isEnabled) {
    public AvelGraphNode {
        accesses = List.copyOf(accesses);
    }

    public static AvelGraphNode of(String id, AvelGraphWork work, AvelGraphAccess... accesses) {
        return new AvelGraphNode(id, work, List.of(accesses), AvelGraphCondition.ALWAYS, AvelGraphPin.FREE, true);
    }

    public AvelGraphNode withWork(AvelGraphWork work) {
        return new AvelGraphNode(this.id, work, this.accesses, this.condition, this.pin, this.isEnabled);
    }

    public AvelGraphNode withAccesses(List<AvelGraphAccess> accesses) {
        return new AvelGraphNode(this.id, this.work, accesses, this.condition, this.pin, this.isEnabled);
    }

    public AvelGraphNode withCondition(AvelGraphCondition condition) {
        return new AvelGraphNode(this.id, this.work, this.accesses, condition, this.pin, this.isEnabled);
    }

    public AvelGraphNode withPin(AvelGraphPin pin) {
        return new AvelGraphNode(this.id, this.work, this.accesses, this.condition, pin, this.isEnabled);
    }

    public AvelGraphNode withEnabled(boolean isEnabled) {
        return new AvelGraphNode(this.id, this.work, this.accesses, this.condition, this.pin, isEnabled);
    }
}
