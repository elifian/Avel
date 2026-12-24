package dev.elifian.avel.common.shader.link;

import dev.elifian.avel.common.shader.check.AvelShaderMaterials;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Option;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.SymbolId;
import dev.elifian.avel.common.shader.ir.AvelShaderModule;
import java.util.List;
import java.util.Map;

/**
 * Identifies the shader text of one linked entry apart from the target. {@code modules} holds {@code path@hash} of every
 * module that contributed a declaration, sorted; {@code options} holds {@code id=value} of each folded option and
 * {@code id=spec} of each specialization constant the entry reaches after dead branches are removed, sorted. Live options
 * and options the entry never reaches are absent, so changing them reuses the same compiled shader. An entry that reads a
 * dimension declaration also holds {@code dimension=<id>}, and one that reads a vertex input holds
 * {@code vertex.uv0=<module>@<hash>:<decode>@<locations>} or {@code vertex.uv0=default} when the layout cannot feed it,
 * followed by {@code +<module>@<hash>} of the scene module when a scene function changes the input; the inputs that function
 * reads are entries of their own.
 * Each material it reads adds {@code #<module>:<name>=<id>}: the id follows from every module of the pack, so a material
 * declared in a module the entry never reads can still move it.
 */
public record AvelShaderVariantKey(String entry, List<String> modules, List<String> options) {
    private static final String DIMENSION = "dimension";
    private static final String MATERIAL = "#";

    public AvelShaderVariantKey {
        modules = List.copyOf(modules);
        options = List.copyOf(options);
    }

    static String optionEntry(Option option, AvelShaderSpecialization specialization) {
        if (specialization.specializationConstants().contains(option.id())) return option.id() + "=spec";
        return option.id() + "=" + AvelShaderLinker.literalText(specialization.values().getOrDefault(option.id(), option.defaultValue()));
    }

    static String dimensionEntry(AvelShaderSpecialization specialization) {
        return DIMENSION + "=" + specialization.dimension();
    }

    static String materialEntry(SymbolId material, int id) {
        return MATERIAL + material + "=" + id;
    }

    /* The decode's and the scene's module hashes stand in for those modules, which are not among the pack's modules. */
    static String vertexInputEntry(String input, AvelShaderSpecialization specialization) {
        AvelShaderVertexFormat format = specialization.vertexFormat();
        AvelShaderVertexInput read = AvelShaderVertexInput.of(input);
        AvelShaderVertexFormat.Decode decode = format.decode(read);
        StringBuilder entry = new StringBuilder(input).append('=');
        if (decode == null) {
            entry.append("default");
        } else {
            entry.append(decode.module().name())
                    .append('@')
                    .append(decode.module().hash())
                    .append(':')
                    .append(decode.function().id().name());
            for (AvelShaderVertexFormat.Attribute argument : decode.arguments()) entry.append('@').append(argument.location());
        }
        if (format.scene().function(read) != null) {
            AvelShaderModule scene = format.scene().modules().get(0);
            entry.append('+').append(scene.name()).append('@').append(scene.hash());
        }
        return entry.toString();
    }

    /**
     * Whether linking the entry again under {@code modules} and {@code specialization} would give the same text: every
     * contributing module keeps its hash and every reached option, specialization constant, dimension, material id and
     * vertex input location keeps its value.
     * Options the entry never reached may change freely.
     */
    public boolean isCurrent(Map<String, AvelShaderModule> modules, AvelShaderSpecialization specialization) {
        Map<SymbolId, Integer> materialIds = null;
        for (String module : this.modules) {
            int at = module.lastIndexOf('@');
            AvelShaderModule current = modules.get(module.substring(0, at));
            if (current == null || !current.hash().equals(module.substring(at + 1))) return false;
        }
        for (String entry : this.options) {
            String id = entry.substring(0, entry.indexOf('='));
            if (id.equals(DIMENSION)) {
                if (!entry.equals(dimensionEntry(specialization))) return false;
                continue;
            }
            if (AvelShaderVertexInput.of(id) != null) {
                if (!entry.equals(vertexInputEntry(id, specialization))) return false;
                continue;
            }
            int colon = id.lastIndexOf(':');
            if (id.startsWith(MATERIAL)) {
                if (materialIds == null) materialIds = AvelShaderMaterials.ids(modules.values());
                SymbolId material = new SymbolId(id.substring(MATERIAL.length(), colon), id.substring(colon + 1));
                Integer current = materialIds.get(material);
                if (current == null || !entry.equals(materialEntry(material, current))) return false;
                continue;
            }
            Option option = modules.get(id.substring(0, colon)).options().stream().filter(candidate -> candidate.id().name().equals(id.substring(colon + 1))).findFirst().orElse(null);
            if (option == null || !entry.equals(optionEntry(option, specialization))) return false;
        }
        return true;
    }

    @Override
    public String toString() {
        return this.entry + "|" + String.join(",", this.modules) + "|" + String.join(",", this.options);
    }
}
