package dev.elifian.avel.common.graph;

/**
 * One resource a node touches.
 *
 * <p>A free node that samples and writes the same resource (feedback) reads one texture of a pair and writes the
 * other, which becomes current after the node. Every texel it doesn't write keeps what that texture held two flips
 * ago, so the node must write all of them: a fullscreen node with a full viewport and no blending, or a compute node
 * whose dispatch covers the resource. A fragment shader that discards leaves the discarded texels stale; it must
 * write the sampled value there instead of discarding. Scene draws and partial viewports can't take feedback.
 *
 * @param age frames back; 0 for the current frame, above 0 only for reads of a resource with history
 * @param binding name the node's program knows the resource by; the resource id unless {@link AvelGraphOperation.Rebind}
 *        connected the binding, or a replaced node aimed the program's output, at another resource
 */
public record AvelGraphAccess(String resource, AvelGraphUsage usage, int age, String binding) {
    public AvelGraphAccess(String resource, AvelGraphUsage usage, int age) {
        this(resource, usage, age, resource);
    }

    /**
     * The same access of replacement under its binding. A colour texture can't be the depth attachment, so a depth read
     * of one samples it.
     */
    public AvelGraphAccess rebound(AvelGraphResource replacement) {
        boolean isColorNow = this.usage == AvelGraphUsage.DEPTH_READ && replacement instanceof AvelGraphResource.Texture texture && !texture.isDepth();
        AvelGraphUsage fitting = isColorNow ? AvelGraphUsage.SAMPLED : this.usage;
        return new AvelGraphAccess(replacement.id(), fitting, this.age, this.binding);
    }

    public static AvelGraphAccess of(String resource, AvelGraphUsage usage) {
        return new AvelGraphAccess(resource, usage, 0);
    }

    public static AvelGraphAccess sampled(String resource) {
        return new AvelGraphAccess(resource, AvelGraphUsage.SAMPLED, 0);
    }

    public static AvelGraphAccess color(String resource) {
        return new AvelGraphAccess(resource, AvelGraphUsage.COLOR_ATTACHMENT, 0);
    }

    public static AvelGraphAccess depth(String resource) {
        return new AvelGraphAccess(resource, AvelGraphUsage.DEPTH_ATTACHMENT, 0);
    }

    public static AvelGraphAccess previous(String resource, int age) {
        return new AvelGraphAccess(resource, AvelGraphUsage.SAMPLED, age);
    }
}
