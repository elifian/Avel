package dev.elifian.avel.common.shader.reflect;

import dev.elifian.avel.common.shader.host.AvelHostBlock;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Interpolation;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Literal;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.ResourceKind;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Stage;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.SymbolId;
import dev.elifian.avel.common.shader.link.AvelShaderHostCode;
import dev.elifian.avel.common.shader.type.AvelShaderType;
import java.util.List;
import java.util.Set;

/**
 * The interface of one linked entry on one target, derived from the linked IR. Names are the GLSL identifiers of the emitted
 * text. On targets without binding qualifiers ({@link AvelShaderTarget#hasBindingQualifiers()}) the runtime assigns the
 * listed bindings itself, by name: sampler and image units with {@code glUniform1i}, block bindings with
 * {@code glUniformBlockBinding} or {@code glShaderStorageBlockBinding}. {@code features} lists the capabilities the entry
 * needs. Bindings and specialization constant ids are shared by every stage of the program the entry was reflected in.
 * {@code uniforms} are the host uniforms and live options this entry reads and {@code hostBlocks} the blocks of the host
 * that hold them. {@code uses} lists how the entry touches every resource it reaches, host uniforms included;
 * {@link AvelShaderReflector#uses(List)} merges them over a program. {@code vertexInputs} include the attributes the
 * vertex layout's host code declares itself, and {@code hostDeclarations} the other globals of that code, which the host binds
 * by name.
 */
public record AvelShaderReflection(String entry, Stage stage, AvelShaderTarget target, Set<AvelShaderFeature> features, List<Resource> resources, List<ResourceUse> uses, List<Uniform> uniforms, List<HostBlock> hostBlocks, List<Specialization> specializations, List<VertexInput> vertexInputs, List<AvelShaderHostCode.Declaration> hostDeclarations, List<Interpolant> inputs, List<Interpolant> outputs, List<FragmentOutput> fragmentOutputs, int[] localSize) {
    public AvelShaderReflection {
        hostDeclarations = List.copyOf(hostDeclarations);
        features = Set.copyOf(features);
        resources = List.copyOf(resources);
        uses = List.copyOf(uses);
        uniforms = List.copyOf(uniforms);
        hostBlocks = List.copyOf(hostBlocks);
        specializations = List.copyOf(specializations);
        vertexInputs = List.copyOf(vertexInputs);
        inputs = List.copyOf(inputs);
        outputs = List.copyOf(outputs);
        fragmentOutputs = List.copyOf(fragmentOutputs);
        localSize = localSize.clone();
    }

    public enum Access {
        READ,
        WRITE,
        READ_WRITE;

        Access with(Access other) {
            return this == other ? this : READ_WRITE;
        }
    }

    /**
     * The way a resource is bound: {@code SAMPLED} through a sampler, {@code IMAGE} through image load and store,
     * {@code STORAGE} as a storage buffer, {@code UNIFORM} as a uniform block or host uniform, {@code COLOR_OUTPUT} as a
     * fragment output written to a target.
     */
    public enum Usage { SAMPLED, IMAGE, STORAGE, UNIFORM, COLOR_OUTPUT }

    /**
     * One usage of a resource. A target both sampled and written by a pass has two uses, a {@code SAMPLED} read and a
     * {@code COLOR_OUTPUT} write, because the two need separate textures.
     */
    public record ResourceUse(SymbolId id, View view, ResourceKind kind, Usage usage, Access access) {
        /** Frames back the read sees: 1 for {@code previous(target)}, 0 otherwise. */
        public int age() {
            return this.view == View.PREVIOUS ? 1 : 0;
        }
    }

    public Resource resource(SymbolId id) {
        return this.resource(id, View.DECLARED);
    }

    public Resource resource(SymbolId id, View view) {
        for (Resource resource : this.resources) {
            if (resource.id().equals(id) && resource.view() == view) return resource;
        }
        throw new IllegalArgumentException(this.entry + " does not use " + id + " as " + view);
    }

    /**
     * How an entry binds a resource: {@code DECLARED} with its declared type, {@code SAMPLED_IMAGE} for an image read
     * through a sampler ({@code texelFetch(image, ...)}), which GLSL binds as a texture of its own, or {@code PREVIOUS} for
     * a target's contents of the previous frame ({@code previous(target)}), a separate texture from the current one.
     */
    public enum View { DECLARED, SAMPLED_IMAGE, PREVIOUS }

    /**
     * A resource the entry reaches. {@code name} is the sampler, image or block name the runtime looks up; {@code set} is 0
     * on Vulkan and -1 on GL; {@code binding} is the texture unit, image unit or block binding, numbered per kind on GL and
     * shared within the set on Vulkan, and -1 for a target the entry only writes as a fragment output. {@code layout} is set
     * for uniform and storage blocks only. {@code type} is the type of the view: the sampler type for a sampled image.
     */
    public record Resource(SymbolId id, View view, String name, ResourceKind kind, AvelShaderType type, String format, int set, int binding, Access access, AvelShaderBufferLayout layout) {
    }

    /**
     * A {@code UNIFORM} resource, a live option or a host built-in, whose value the host supplies. {@code source} is the
     * resource or option id ({@code module:name}) or the built-in name.
     */
    public record Uniform(String name, AvelShaderType type, String source) {
    }

    /** A block of the host this entry reads a uniform from. */
    public record HostBlock(AvelHostBlock block, int binding) {
    }

    public record Specialization(SymbolId option, String name, int constantId, Literal defaultValue) {
    }

    /**
     * A raw vertex attribute the host binds at {@code location}; {@code attribute} is its name in the drawn layout, such as
     * {@code UV2} or {@code a_Position}, and {@code type} its type as bound, which the shader's decode turns into AvelSL inputs.
     */
    public record VertexInput(String attribute, String name, AvelShaderType type, int location) {
    }

    /**
     * A value passed between stages. {@code source} is the AvelSL name the next stage matches, {@code name} the GLSL
     * identifier, {@code type} the per-vertex type without the stage array of tessellation and geometry, and
     * {@code locationCount} the consecutive locations from {@code location} it fills.
     */
    public record Interpolant(String source, String name, AvelShaderType type, Interpolation interpolation, boolean isPatch, int location, int locationCount) {
    }

    /** A fragment output; {@code source} is the target id ({@code module:name}) or the built-in name such as {@code screen.color}. */
    public record FragmentOutput(String source, String name, AvelShaderType type, int location) {
    }
}
