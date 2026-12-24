package dev.elifian.avel.common.shader.link;

import dev.elifian.avel.common.shader.ir.AvelShaderIr.Literal;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.SymbolId;
import java.util.Map;
import java.util.Set;

/**
 * The player's option choices and the drawn geometry for one link. {@code values} holds the chosen value of specialized
 * options; an option missing there takes its default. {@code specializationConstants} names options that become Vulkan
 * specialization constants instead of being folded. Live options ignore both. The linker rejects ids that name no option,
 * values of another type and values outside the option's {@code values} list. {@code dimension} is the id of the world's
 * dimension ({@code minecraft:the_nether}) that dimension declarations fold against; null is a dimension no declaration
 * names. {@code vertexFormat} decodes the vertex inputs from the attributes of the drawn layout.
 */
public record AvelShaderSpecialization(Map<SymbolId, Literal> values, Set<SymbolId> specializationConstants, String dimension, AvelShaderVertexFormat vertexFormat) {
    public static final AvelShaderSpecialization DEFAULTS = new AvelShaderSpecialization(Map.of(), Set.of(), null);

    public AvelShaderSpecialization {
        values = Map.copyOf(values);
        specializationConstants = Set.copyOf(specializationConstants);
    }

    /** Links that draw no host geometry, such as fullscreen passes, compute and folds, read every input from a canonical layout. */
    public AvelShaderSpecialization(Map<SymbolId, Literal> values, Set<SymbolId> specializationConstants, String dimension) {
        this(values, specializationConstants, dimension, AvelShaderVertexFormat.CANONICAL);
    }

    public AvelShaderSpecialization withVertexFormat(AvelShaderVertexFormat format) {
        return new AvelShaderSpecialization(this.values, this.specializationConstants, this.dimension, format);
    }
}
