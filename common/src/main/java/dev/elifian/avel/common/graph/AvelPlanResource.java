package dev.elifian.avel.common.graph;

import java.util.List;

/**
 * Logical resource of a plan and the physical textures behind it.
 *
 * @param textures indices into {@link AvelFramePlan#textures()}: none for a host resource, two for a pair, history
 *     plus one for a ring, one otherwise; a single texture may be shared with other resources whose lifetimes don't
 *     overlap
 */
public record AvelPlanResource(String id, AvelGraphResource definition, Residency residency, List<Integer> textures) {
    public enum Residency {
        HOST, SINGLE, PAIR, HISTORY
    }

    public AvelPlanResource {
        textures = List.copyOf(textures);
    }
}
