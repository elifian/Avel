package dev.elifian.chaoslumen.common.api.post;

import dev.elifian.chaoslumen.common.api.pass.LumenModPass;
import java.util.Objects;
import net.minecraft.resources.ResourceLocation;

/**
 * One entry of the post-effect stack: a GLSL screen shader or a vanilla post chain, applied to the finished frame
 * after the pack's {@code final} pass, with a {@link LumenPostBlend blend} and a strength that multiplies the
 * override's fade weight. Effects are immutable; {@code blending}/{@code withStrength} return copies.
 */
public final class LumenPostEffect {
    private static final float FULL_STRENGTH = 1.0f;

    /** Source of the effect image. */
    public enum Kind {
        /** GLSL fragment shader compiled like a {@link LumenModPass#screen screen pass} ({@code lumen_screen}). */
        SHADER,
        /** Vanilla post chain JSON ({@code PostChain}), e.g. {@code minecraft:shaders/post/creeper.json}. */
        POST_CHAIN
    }

    private final String id;
    private final Kind kind;
    private final LumenModPass shader;
    private final ResourceLocation postChain;
    private final LumenPostBlend blend;
    private final float strength;

    private LumenPostEffect(String id, Kind kind, LumenModPass shader, ResourceLocation postChain, LumenPostBlend blend,
            float strength) {
        this.id = id;
        this.kind = kind;
        this.shader = shader;
        this.postChain = postChain;
        this.blend = blend;
        this.strength = strength;
    }

    /**
     * Shader effect: {@code fragment} reads the image below it as {@code lumen_screen} and writes
     * {@code gl_FragData[0]}; every pack sampler and uniform is available like in a {@link LumenModPass#screen} pass.
     */
    public static LumenPostEffect shader(String id, String fragment) {
        return new LumenPostEffect(requireId(id), Kind.SHADER, LumenModPass.screen(id, fragment), null,
                LumenPostBlend.REPLACE, FULL_STRENGTH);
    }

    /** {@link #shader(String, String) Shader effect} read from {@code assets/<namespace>/<path>} of the classpath. */
    public static LumenPostEffect shader(String id, ResourceLocation fragmentFile) {
        return new LumenPostEffect(requireId(id), Kind.SHADER, LumenModPass.screen(id, fragmentFile), null,
                LumenPostBlend.REPLACE, FULL_STRENGTH);
    }

    /**
     * Vanilla post chain loaded from the resource manager ({@code minecraft:shaders/post/spider.json} or a mod's own
     * chain), run on the main render target at this effect's place in the stack.
     */
    public static LumenPostEffect postChain(String id, ResourceLocation postChain) {
        return new LumenPostEffect(requireId(id), Kind.POST_CHAIN, null, Objects.requireNonNull(postChain, "postChain"),
                LumenPostBlend.REPLACE, FULL_STRENGTH);
    }

    /** Same effect combined with the image below through {@code blend}. */
    public LumenPostEffect blending(LumenPostBlend blend) {
        return new LumenPostEffect(this.id, this.kind, this.shader, this.postChain, Objects.requireNonNull(blend, "blend"),
                this.strength);
    }

    /** Same effect with its weight multiplied by {@code strength}, clamped to 0..1. */
    public LumenPostEffect withStrength(float strength) {
        float clamped = Math.max(0.0f, Math.min(FULL_STRENGTH, strength));
        return new LumenPostEffect(this.id, this.kind, this.shader, this.postChain, this.blend, clamped);
    }

    public String id() {
        return this.id;
    }

    public Kind kind() {
        return this.kind;
    }

    /** Screen pass of a {@link Kind#SHADER} effect, {@code null} otherwise. */
    public LumenModPass shader() {
        return this.shader;
    }

    /** Post chain location of a {@link Kind#POST_CHAIN} effect, {@code null} otherwise. */
    public ResourceLocation postChain() {
        return this.postChain;
    }

    public LumenPostBlend blend() {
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
