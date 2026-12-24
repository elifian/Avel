package dev.elifian.avel.common.shader.link;

import dev.elifian.avel.common.shader.ir.AvelShaderIr.Construct;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Expression;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Literal;
import dev.elifian.avel.common.shader.syntax.AvelShaderLocation;
import dev.elifian.avel.common.shader.type.AvelShaderType.Numeric;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The AvelSL vertex inputs ({@code vertex.uv0}). An {@link AvelShaderVertexFormat} decodes each from raw attributes through
 * the function named {@code decoder}; an input the drawn layout cannot feed reads {@link #defaultValue} instead, folded at
 * link time. {@link #OVERLAY}, {@link #ENTITY_COLOR} and {@link #ALBEDO_LOD_BIAS} are host only: the checker's stage
 * built-ins leave them out, so no pack names them; the linker reads them for scene functions and forwarded values.
 */
public enum AvelShaderVertexInput {
    POSITION("vertex.position", 0.0, 0.0, 0.0, 1.0),
    COLOR("vertex.color", 1.0, 1.0, 1.0, 1.0),
    UV0("vertex.uv0", 0.0, 0.0),
    /** The lightmap coordinate; the default is full block and sky light, the texel centre of light level 15. */
    UV2("vertex.uv2", 248.0 / 256.0, 248.0 / 256.0),
    NORMAL("vertex.normal", 0.0, 1.0, 0.0),
    ENTITY("vertex.entity", 0.0, 0.0),
    MID_TEX("vertex.midTex", 0.0, 0.0),
    MID_BLOCK("vertex.midBlock", 0.0, 0.0, 0.0, 0.0),
    DH_MATERIAL("vertex.dhMaterial", 0.0),
    TANGENT("vertex.tangent", 1.0, 0.0, 0.0, 1.0),
    /** The overlay coordinate of entities; the default is no hurt flash and no white flash. */
    OVERLAY("vertex.overlay", 0.0, 10.0),
    /** The overlay colour of the entity, which only the scene function computes from {@link #OVERLAY}. */
    ENTITY_COLOR("vertex.entityColor", 0.0, 0.0, 0.0, 0.0),
    /** Bias of the albedo lookups of the vertex's fragments, which Sodium picks per material. */
    ALBEDO_LOD_BIAS("vertex.albedoLodBias", 0.0);

    private static final Map<String, AvelShaderVertexInput> BY_NAME = new HashMap<>();

    static {
        for (AvelShaderVertexInput input : values()) BY_NAME.put(input.builtin, input);
    }

    public final String builtin;
    /** Name of the decode function: {@code vertex.midTex} is decoded by {@code vertexMidTex}. */
    public final String decoder;
    /** Name of the scene function: {@code vertex.uv2} is changed by {@code sceneUv2}. */
    final String scene;
    private final double[] defaultValue;

    AvelShaderVertexInput(String builtin, double... defaultValue) {
        this.builtin = builtin;
        String member = builtin.substring("vertex.".length());
        String capitalised = Character.toUpperCase(member.charAt(0)) + member.substring(1);
        this.decoder = "vertex" + capitalised;
        this.scene = "scene" + capitalised;
        this.defaultValue = defaultValue;
    }

    /** Returns the input named {@code member}, such as {@code uv2}, or null for no input. */
    static AvelShaderVertexInput member(String member) {
        return BY_NAME.get("vertex." + member);
    }

    /** Returns the input a {@code BuiltinRef} name reads, or null for any other built-in. */
    public static AvelShaderVertexInput of(String builtin) {
        return BY_NAME.get(builtin);
    }

    /** Returns the value a read of this input becomes when the layout cannot feed it; {@code type} is the AvelSL type of the read. */
    Expression defaultValue(Numeric type, AvelShaderLocation location) {
        Numeric component = type.element();
        if (type.isScalar()) return new Literal(component, this.defaultValue[0], location);
        List<Expression> components = new ArrayList<>(this.defaultValue.length);
        for (double value : this.defaultValue) components.add(new Literal(component, value, location));
        return new Construct(type, components, location);
    }
}
