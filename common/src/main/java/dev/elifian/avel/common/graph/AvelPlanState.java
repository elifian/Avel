package dev.elifian.avel.common.graph;

import java.util.List;

/**
 * Per-frame state of one plan: which texture of each pair is read, the frame counter that rotates history rings,
 * host flags and live parameter values. Owned by the render thread; no method allocates.
 */
public final class AvelPlanState implements AvelPlanInputs {
    /** Texture index of a host resource; the executor binds the host's own target. */
    public static final int HOST_TEXTURE = -1;

    private final List<AvelPlanResource> resources;
    private final boolean[] isAlternate;
    private final boolean[] flags;
    private final float[] parameters;
    private long frame;

    AvelPlanState(AvelFramePlan plan) {
        this.resources = plan.resources();
        this.isAlternate = new boolean[this.resources.size()];
        this.flags = new boolean[plan.flags().size()];
        this.parameters = new float[plan.parameters().size()];
        for (int i = 0; i < this.parameters.length; i++) this.parameters[i] = (float) plan.parameters().get(i).value();
    }

    /** Physical texture an access touches this frame, or {@link #HOST_TEXTURE}. */
    public int texture(AvelPlanAccess access) {
        return texture(access.resource(), access.side(), access.age());
    }

    public int texture(int resource, AvelPlanAccess.Side side, int age) {
        AvelPlanResource planResource = this.resources.get(resource);
        List<Integer> textures = planResource.textures();
        return switch (planResource.residency()) {
            case HOST -> HOST_TEXTURE;
            case PAIR -> textures.get(this.isAlternate[resource] != (side == AvelPlanAccess.Side.NEXT) ? 1 : 0);
            case HISTORY -> textures.get((int) Math.floorMod(this.frame - age, (long) textures.size()));
            case SINGLE -> textures.get(0);
        };
    }

    public void flip(List<Integer> resources) {
        for (int i = 0; i < resources.size(); i++) {
            int resource = resources.get(i);
            this.isAlternate[resource] = !this.isAlternate[resource];
        }
    }

    /**
     * Continues the previous plan's frame counter, so history rings keep their position, and the pair side of each
     * resource that carries over.
     *
     * @param previousResources index in the previous plan of each resource of this plan, or -1 for a new resource
     */
    public void continueFrom(AvelPlanState previous, int[] previousResources) {
        this.frame = previous.frame;
        for (int i = 0; i < previousResources.length; i++) {
            if (previousResources[i] >= 0) this.isAlternate[i] = previous.isAlternate[previousResources[i]];
        }
    }

    /** Rotates history rings; call once after the last step of a frame. */
    public void endFrame() {
        this.frame++;
    }

    public void setFlag(int index, boolean value) {
        this.flags[index] = value;
    }

    /** Live parameter values by input index, written in place by live edits each frame. */
    public float[] parameters() {
        return this.parameters;
    }

    @Override
    public boolean flag(int index) {
        return this.flags[index];
    }

    @Override
    public float parameter(int index) {
        return this.parameters[index];
    }
}
