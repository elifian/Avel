package dev.elifian.avel.common.shader.link;

import dev.elifian.avel.common.shader.ir.AvelShaderIr.Constant;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Entry;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Function;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Option;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Resource;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.SymbolId;
import dev.elifian.avel.common.shader.type.AvelShaderType.Struct;
import java.util.List;
import java.util.Map;

/**
 * One entry linked into a closed program, ready for reflection and emission. Every list holds only what the entry reaches
 * after folding, in declaration order: {@code structs} before their users, {@code constants} after the constants they read,
 * {@code functions} callees first, without {@code entry.main()}. Functions are monomorphic: generic functions appear once per
 * distinct type argument list under an instance id {@code name(signature)<args>}, and interface calls name the implementing function.
 * Folded options are gone; {@code options} keeps the specialization constants and live uniforms the entry reads.
 * {@code symbolNames} and {@code structNames} give the GLSL identifier of every global declaration; resources and options
 * keep their source names whenever they are unique, because low targets bind them by name. {@code vertexInputs} lists the raw
 * attributes the entry reads by location; reads of inputs the drawn layout cannot feed are folded away and read none.
 * {@code hostCode} is the host GLSL that defines the extern functions in {@code functions}, {@link AvelShaderHostCode#NONE}
 * when there are none. {@code readsAlphaTest} tells whether the text differs between alpha tested draws and others.
 * {@code shared} are the work group variables a compute entry reaches; nothing binds them, so they are not resources.
 */
public record AvelLinkedShader(Entry entry, List<Struct> structs, List<Constant> constants, List<LinkedOption> options, List<Resource> resources, List<Resource> shared, List<Function> functions, Map<SymbolId, String> symbolNames, Map<String, String> structNames, List<AvelShaderVertexFormat.Attribute> vertexInputs, AvelShaderHostCode hostCode, boolean readsAlphaTest, AvelShaderVariantKey variantKey) {
    public AvelLinkedShader {
        structs = List.copyOf(structs);
        constants = List.copyOf(constants);
        options = List.copyOf(options);
        resources = List.copyOf(resources);
        shared = List.copyOf(shared);
        functions = List.copyOf(functions);
        symbolNames = Map.copyOf(symbolNames);
        structNames = Map.copyOf(structNames);
        vertexInputs = List.copyOf(vertexInputs);
    }

    /** An option the linked text still reads; {@code mode} is {@link AvelOptionMode#SPECIALIZATION} or {@link AvelOptionMode#LIVE}. */
    public record LinkedOption(Option option, AvelOptionMode mode) {
    }

    public String name(SymbolId id) {
        String name = this.symbolNames.get(id);
        if (name == null) throw new IllegalArgumentException(id + " is not part of linked entry " + this.entry.name());
        return name;
    }

    public String name(Struct struct) {
        String name = this.structNames.get(struct.qualifiedName());
        if (name == null) throw new IllegalArgumentException(struct.qualifiedName() + " is not part of linked entry " + this.entry.name());
        return name;
    }
}
