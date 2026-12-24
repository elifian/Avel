package dev.elifian.avel.common.graph;

import java.util.List;

/**
 * Physical texture or buffer the executor allocates.
 *
 * @param allocation descriptor with neutral id, see {@link AvelGraphResource#allocation()}
 * @param resources ids of the resources living in it, in order of first use
 */
public record AvelPlanTexture(AvelGraphResource allocation, List<String> resources) {
    public AvelPlanTexture {
        resources = List.copyOf(resources);
    }
}
