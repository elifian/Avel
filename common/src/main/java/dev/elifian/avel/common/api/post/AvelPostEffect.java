package dev.elifian.avel.common.api.post;

import dev.elifian.chaoslib.common.api.ChaosApi;
import dev.elifian.avel.common.api.pass.AvelModPass;
import java.util.List;
import java.util.Objects;
import net.minecraft.resources.ResourceLocation;

/**
 * One entry of the post-effect stack: a GLSL screen shader or a vanilla post chain, applied to the finished frame
 * after the pack's final pass, with a blend and a strength that multiplies the
 * override's fade weight. Effects are immutable; blending/withStrength return copies.
 */
@ChaosApi.Since("0.1.0")
public final class AvelPostEffect {
    private static final float FULL_STRENGTH = 1.0f;

    /** Source of the effect image. */
    public enum Kind {
        /** GLSL fragment shader compiled like a screen pass (avel_screen). */
        SHADER,
        /** Vanilla post chain JSON (PostChain), e.g. minecraft:shaders/post/creeper.json. */
        POST_CHAIN
    }

    private final String id;
    private final Kind kind;
    private final AvelModPass shader;
    private final List<AvelModPass> passesBefore;
    private final ResourceLocation postChain;
    private final AvelPostBlend blend;
    private final float strength;

    private AvelPostEffect(String id, Kind kind, AvelModPass shader, List<AvelModPass> passesBefore,
            ResourceLocation postChain, AvelPostBlend blend, float strength) {
        this.id = id;
        this.kind = kind;
        this.shader = shader;
        this.passesBefore = passesBefore;
        this.postChain = postChain;
        this.blend = blend;
        this.strength = strength;
    }

    /**
     * Shader effect: fragment reads the image below it as avel_screen and writes
     * gl_FragData[0]; every pack sampler and uniform is available like in an AvelModPass.screen pass.
     */
    public static AvelPostEffect shader(String id, String fragment) {
        return new AvelPostEffect(requireId(id), Kind.SHADER, AvelModPass.screen(id, fragment), List.of(), null,
                AvelPostBlend.REPLACE, FULL_STRENGTH);
    }

    /** Shader effect read from assets/<namespace>/<path> of the classpath. */
    public static AvelPostEffect shader(String id, ResourceLocation fragmentFile) {
        return new AvelPostEffect(requireId(id), Kind.SHADER, AvelModPass.screen(id, fragmentFile), List.of(), null,
                AvelPostBlend.REPLACE, FULL_STRENGTH);
    }

    /**
     * Vanilla post chain loaded from the resource manager (minecraft:shaders/post/spider.json or a mod's own
     * chain), run on the main render target at this effect's place in the stack.
     */
    public static AvelPostEffect postChain(String id, ResourceLocation postChain) {
        return new AvelPostEffect(requireId(id), Kind.POST_CHAIN, null, List.of(),
                Objects.requireNonNull(postChain, "postChain"),
                AvelPostBlend.REPLACE, FULL_STRENGTH);
    }

    /** Same effect combined with the image below through blend. */
    public AvelPostEffect blending(AvelPostBlend blend) {
        return new AvelPostEffect(this.id, this.kind, this.shader, this.passesBefore, this.postChain,
                Objects.requireNonNull(blend, "blend"),
                this.strength);
    }

    /**
     * Same shader effect that first runs passes, in order, every frame it is drawn: AvelModPass.intoTargets and
     * compute passes that build intermediate images (blur levels, masks) in AvelModTargets the effect's shader then
     * samples. They see the image below the effect as avel_screen.
     */
    public AvelPostEffect withPassesBefore(AvelModPass... passes) {
        if (this.kind != Kind.SHADER) {
            throw new IllegalStateException("Only shader effects run passes");
        }
        for (AvelModPass pass : passes) {
            boolean isOffscreen = pass.kind() == AvelModPass.Kind.COMPUTE
                    || pass.kind() == AvelModPass.Kind.FULLSCREEN && !pass.targets().isEmpty();
            if (!isOffscreen) {
                throw new IllegalArgumentException("Pass " + pass.id() + " must be a compute or intoTargets pass");
            }
        }
        return new AvelPostEffect(this.id, this.kind, this.shader, List.of(passes), this.postChain, this.blend,
                this.strength);
    }

    /** Same effect with its weight multiplied by strength, clamped to 0..1. */
    public AvelPostEffect withStrength(float strength) {
        float clamped = Math.max(0.0f, Math.min(FULL_STRENGTH, strength));
        return new AvelPostEffect(this.id, this.kind, this.shader, this.passesBefore, this.postChain, this.blend,
                clamped);
    }

    public String id() {
        return this.id;
    }

    public Kind kind() {
        return this.kind;
    }

    /** Screen pass of a Kind.SHADER effect, null otherwise. */
    public AvelModPass shader() {
        return this.shader;
    }

    /** Passes run before the shader of a Kind.SHADER effect. */
    public List<AvelModPass> passesBefore() {
        return this.passesBefore;
    }

    /** Post chain location of a Kind.POST_CHAIN effect, null otherwise. */
    public ResourceLocation postChain() {
        return this.postChain;
    }

    public AvelPostBlend blend() {
        return this.blend;
    }

    public float strength() {
        return this.strength;
    }

    private static String requireId(String id) {
        Objects.requireNonNull(id, "id");
        if (id.isEmpty()) {
            throw new IllegalArgumentException("Post effect id must not be empty");
        }
        return id;
    }
}
