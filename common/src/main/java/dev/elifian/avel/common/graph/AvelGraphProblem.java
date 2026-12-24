package dev.elifian.avel.common.graph;

/**
 * Reason a pipeline does not compile.
 *
 * @param node id of the node at fault, or null when the problem is not about a node
 * @param resource id of the resource, view or parameter at fault, or null
 */
public record AvelGraphProblem(String node, String resource, String message) {
    @Override
    public String toString() {
        StringBuilder text = new StringBuilder();
        if (this.node != null) text.append("node '").append(this.node).append("': ");
        if (this.resource != null) text.append("'").append(this.resource).append("': ");
        return text.append(this.message).toString();
    }
}
