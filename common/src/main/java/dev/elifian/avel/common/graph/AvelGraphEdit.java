package dev.elifian.avel.common.graph;

/**
 * Operation requested by an owner, such as the player's saved edits or a mod.
 *
 * @param priority higher wins a conflict; on equal priority the later edit wins
 */
public record AvelGraphEdit(String owner, int priority, AvelGraphOperation operation) {
}
