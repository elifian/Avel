package dev.elifian.avel.common.graph;

import java.util.List;

/** One step of a frame plan, executed in plan order. */
public sealed interface AvelPlanStep permits AvelPlanStep.Run, AvelPlanStep.Clear {
    List<AvelPlanBarrier> barriers();

    /**
     * Runs a node. When the condition holds, the executor issues the barriers, runs the work and flips flipsAfter.
     *
     * <p>A member of a host segment carries only the barriers of snapshot reads of what an earlier member drew; the
     * rest belong to {@link AvelPlanSegment#barriers()}. The executor issues them before the host's first batch of the
     * reading member: a texture barrier on OpenGL, a render pass split with the layout transition on Vulkan. The
     * compiler admits such a read only when every class of the writer precedes every class of the reader in host
     * order, so the writer's batches are done by then.
     *
     * @param accesses every access of the node, attachments included, in declaration order
     * @param attachments render targets of draw nodes with load and store actions
     * @param flipsAfter resource indices of texture pairs to flip after the node
     */
    record Run(AvelGraphNode node, AvelPlanCondition condition, List<AvelPlanAccess> accesses, List<AvelPlanAttachment> attachments, List<AvelPlanBarrier> barriers, List<Integer> flipsAfter) implements AvelPlanStep {
        public Run {
            accesses = List.copyOf(accesses);
            attachments = List.copyOf(attachments);
            barriers = List.copyOf(barriers);
            flipsAfter = List.copyOf(flipsAfter);
        }
    }

    /**
     * Clears the current texture of each resource to its clear value. One step holds either color textures of equal
     * size, at most as many as a node may attach, or a single depth texture or buffer.
     */
    record Clear(List<Integer> resources, AvelPlanCondition condition, List<AvelPlanBarrier> barriers) implements AvelPlanStep {
        public Clear {
            resources = List.copyOf(resources);
            barriers = List.copyOf(barriers);
        }
    }
}
