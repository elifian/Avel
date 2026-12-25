package dev.elifian.avel.common.runtime.graph;

import dev.elifian.avel.common.graph.AvelFramePlan;
import dev.elifian.avel.common.graph.AvelPlanResource;
import java.util.Arrays;
import java.util.List;

/**
 * What a plan takes over from the plan it replaces, matched by resource id: the textures of every pair, history ring
 * and kept resource whose residency, allocation and history length are unchanged, and with them the pair side and the
 * history position. Textures are matched in order, so pair sides and ring slots stay where the continued
 * {@link dev.elifian.avel.common.graph.AvelPlanState} expects them. Everything else starts cleared in new textures.
 */
public final class AvelPlanCarryOver {
    private static final int NONE = -1;

    private final int[] previousResources;
    private final int[] previousTextures;

    private AvelPlanCarryOver(int[] previousResources, int[] previousTextures) {
        this.previousResources = previousResources;
        this.previousTextures = previousTextures;
    }

    public static AvelPlanCarryOver between(AvelFramePlan before, AvelFramePlan after) {
        List<AvelPlanResource> resources = after.resources();
        int[] previousResources = new int[resources.size()];
        int[] previousTextures = new int[after.textures().size()];
        Arrays.fill(previousResources, NONE);
        Arrays.fill(previousTextures, NONE);
        for (int i = 0; i < resources.size(); i++) {
            AvelPlanResource resource = resources.get(i);
            int previous = before.resourceIndex(resource.id());
            if (previous < 0 || !carries(resource) || !isSameAllocation(before.resources().get(previous), resource)) continue;
            List<Integer> textures = resource.textures();
            List<Integer> oldTextures = before.resources().get(previous).textures();
            previousResources[i] = previous;
            for (int k = 0; k < textures.size(); k++) previousTextures[textures.get(k)] = oldTextures.get(k);
        }
        return new AvelPlanCarryOver(previousResources, previousTextures);
    }

    /** Index in the previous plan of each resource of the new one, or -1 for a resource that starts fresh. */
    public int[] previousResources() {
        return this.previousResources;
    }

    /** Index in the previous plan's textures of each texture of the new one, or -1 for a texture created anew. */
    public int[] previousTextures() {
        return this.previousTextures;
    }

    private static boolean carries(AvelPlanResource resource) {
        return switch (resource.residency()) {
            case PAIR, HISTORY -> true;
            case SINGLE -> resource.definition().isPersistent();
            case HOST -> false;
        };
    }

    /** {@code allocation()} drops the id, origin, history and clear, so history length is compared on its own. */
    private static boolean isSameAllocation(AvelPlanResource before, AvelPlanResource after) {
        return before.residency() == after.residency() && before.definition().history() == after.definition().history() && before.textures().size() == after.textures().size() && before.definition().allocation().equals(after.definition().allocation());
    }
}
