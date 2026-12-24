package dev.elifian.avel.common.graph;

/**
 * Memory dependency the executor issues before a step's access.
 *
 * @param sourceUsages mask of {@link AvelGraphUsage#mask()} bits of every usage that may have touched the resource
 *     last; several bits when the steps between were conditional, and usages of the previous frame for the first
 *     access of a frame
 * @param isAliasHandoff whether the memory last belonged to another resource sharing the same texture
 */
public record AvelPlanBarrier(AvelPlanAccess access, int sourceUsages, boolean isAliasHandoff) {
    public boolean hasSource(AvelGraphUsage usage) {
        return (this.sourceUsages & usage.mask()) != 0;
    }
}
