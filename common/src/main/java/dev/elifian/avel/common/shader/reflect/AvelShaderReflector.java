package dev.elifian.avel.common.shader.reflect;

import dev.elifian.avel.common.shader.host.AvelHostBlock;
import dev.elifian.avel.common.shader.host.AvelHostPrelude;
import dev.elifian.avel.common.shader.host.AvelHostUniform;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Assign;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Binary;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Block;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Break;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.BuiltinCall;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.BuiltinRef;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Call;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Case;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Conditional;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Constant;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Construct;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Continue;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Convert;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Declare;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Discard;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.DoWhile;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Entry;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Evaluate;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Expression;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Field;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.For;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Function;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.GlobalRef;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.If;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Index;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Interpolant;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Interpolation;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Literal;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Local;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.LocalRef;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Output;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Qualifier;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Resource;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.ResourceKind;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Return;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Stage;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Statement;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Swizzle;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Switch;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.SymbolId;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Unary;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.UnaryOperator;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.While;
import dev.elifian.avel.common.shader.link.AvelLinkedShader;
import dev.elifian.avel.common.shader.link.AvelOptionMode;
import dev.elifian.avel.common.shader.link.AvelShaderNames;
import dev.elifian.avel.common.shader.link.AvelShaderVertexFormat;
import dev.elifian.avel.common.shader.reflect.AvelShaderReflection.Access;
import dev.elifian.avel.common.shader.reflect.AvelShaderReflection.ResourceUse;
import dev.elifian.avel.common.shader.reflect.AvelShaderReflection.Usage;
import dev.elifian.avel.common.shader.reflect.AvelShaderReflection.View;
import dev.elifian.avel.common.shader.type.AvelShaderType;
import dev.elifian.avel.common.shader.type.AvelShaderType.Array;
import dev.elifian.avel.common.shader.type.AvelShaderType.Dimension;
import dev.elifian.avel.common.shader.type.AvelShaderType.Kind;
import dev.elifian.avel.common.shader.type.AvelShaderType.Numeric;
import dev.elifian.avel.common.shader.type.AvelShaderType.Opaque;
import dev.elifian.avel.common.shader.type.AvelShaderType.Scalar;
import dev.elifian.avel.common.shader.type.AvelShaderType.Struct;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Computes the {@link AvelShaderReflection} of a linked entry from its IR. */
public final class AvelShaderReflector {
    private static final Map<String, AvelShaderFeature> FUNCTION_FEATURES = new HashMap<>();
    /** Indices of the arguments a built-in function writes; other arguments are read. */
    private static final Map<String, int[]> WRITTEN_ARGUMENTS = Map.of("modf", new int[] {1}, "frexp", new int[] {1}, "uaddCarry", new int[] {2}, "usubBorrow", new int[] {2}, "umulExtended", new int[] {2, 3}, "imulExtended", new int[] {2, 3}, "imageStore", new int[] {0});

    static {
        for (String name : List.of("textureGather", "textureGatherOffset", "textureGatherOffsets", "textureQueryLod", "fma", "frexp", "ldexp", "bitfieldExtract", "bitfieldInsert", "bitfieldReverse", "bitCount", "findLSB", "findMSB", "uaddCarry", "usubBorrow", "umulExtended", "imulExtended", "packUnorm4x8", "packSnorm4x8", "unpackUnorm4x8", "unpackSnorm4x8", "packUnorm2x16", "unpackUnorm2x16", "interpolateAtCentroid", "interpolateAtSample", "interpolateAtOffset", "EmitStreamVertex", "EndStreamPrimitive")) {
            FUNCTION_FEATURES.put(name, AvelShaderFeature.SHADER5);
        }
        for (String name : List.of("packHalf2x16", "unpackHalf2x16", "packSnorm2x16", "unpackSnorm2x16")) FUNCTION_FEATURES.put(name, AvelShaderFeature.PACKING);
        for (String name : List.of("dFdxFine", "dFdyFine", "dFdxCoarse", "dFdyCoarse", "fwidthFine", "fwidthCoarse")) FUNCTION_FEATURES.put(name, AvelShaderFeature.DERIVATIVE_CONTROL);
        for (String name : List.of("atomicAdd", "atomicMin", "atomicMax", "atomicAnd", "atomicOr", "atomicXor", "atomicExchange", "atomicCompSwap", "memoryBarrierBuffer")) {
            FUNCTION_FEATURES.put(name, AvelShaderFeature.STORAGE_BUFFER);
        }
        for (String name : List.of("imageLoad", "imageStore", "imageSize", "imageAtomicAdd", "imageAtomicMin", "imageAtomicMax", "imageAtomicAnd", "imageAtomicOr", "imageAtomicXor", "imageAtomicExchange", "imageAtomicCompSwap", "memoryBarrierImage", "memoryBarrier")) {
            FUNCTION_FEATURES.put(name, AvelShaderFeature.IMAGE);
        }
        FUNCTION_FEATURES.put("memoryBarrierShared", AvelShaderFeature.COMPUTE);
        FUNCTION_FEATURES.put("groupMemoryBarrier", AvelShaderFeature.COMPUTE);
        FUNCTION_FEATURES.put("textureQueryLevels", AvelShaderFeature.TEXTURE_QUERY_LEVELS);
        FUNCTION_FEATURES.put("textureSamples", AvelShaderFeature.TEXTURE_SAMPLES);
        FUNCTION_FEATURES.put("imageSamples", AvelShaderFeature.TEXTURE_SAMPLES);
    }

    private enum BindingClass { SAMPLER, IMAGE, UNIFORM_BLOCK, STORAGE_BUFFER }

    private record Binding(SymbolId id, View view) {
    }

    private final AvelLinkedShader shader;
    private final AvelShaderTarget target;
    private final Map<SymbolId, Function> functions = new HashMap<>();
    private final Map<SymbolId, Resource> resources = new HashMap<>();
    private final Map<SymbolId, Access> access = new HashMap<>();
    private final Set<SymbolId> sampledTargets = new HashSet<>();
    /** Images read through a sampler, with the sampler type. */
    private final Map<SymbolId, AvelShaderType> sampledImages = new LinkedHashMap<>();
    /** Targets read as of the previous frame, with the sampler type. */
    private final Map<SymbolId, AvelShaderType> previousTargets = new LinkedHashMap<>();
    private final Map<String, AvelShaderType> builtins = new LinkedHashMap<>();
    private final Set<AvelShaderFeature> features = EnumSet.noneOf(AvelShaderFeature.class);

    private AvelShaderReflector(AvelLinkedShader shader, AvelShaderTarget target) {
        this.shader = shader;
        this.target = target;
        for (Function function : shader.functions()) this.functions.put(function.id(), function);
        for (Resource resource : shader.resources()) this.resources.put(resource.id(), resource);
    }

    /** Reflects a program whose host uniforms the caller supplies in its own way; see {@link #reflect(List, AvelShaderTarget, List)}. */
    public static List<AvelShaderReflection> reflect(List<AvelLinkedShader> program, AvelShaderTarget target) {
        return reflect(program, target, List.of());
    }

    /**
     * Reflects the stages of one program, given in pipeline order, for {@code target}. Stages share bindings and
     * specialization constant ids, because a pipeline layout and a GL program are shared by every stage: a resource and a
     * host block have one binding in the whole program. Each stage's inputs take the locations of the previous stage's
     * outputs; the first stage numbers its inputs in declaration order.
     *
     * @param hostBlocks blocks that hold host uniforms; those a program reads from get bindings after its own resources
     * @throws IllegalArgumentException if the stages are out of pipeline order, a compute entry shares the program, or an
     *         input is missing from the previous stage's outputs
     */
    public static List<AvelShaderReflection> reflect(List<AvelLinkedShader> program, AvelShaderTarget target, List<AvelHostBlock> hostBlocks) {
        List<AvelShaderReflector> stages = new ArrayList<>(program.size());
        for (AvelLinkedShader shader : program) {
            Entry entry = shader.entry();
            if (!stages.isEmpty()) {
                Entry previous = stages.get(stages.size() - 1).shader.entry();
                if (entry.stage() == Stage.COMPUTE || previous.stage() == Stage.COMPUTE || entry.stage().ordinal() <= previous.stage().ordinal()) throw new IllegalArgumentException("Entry " + entry.name() + " cannot follow " + previous.name() + " in one program");
            }
            AvelShaderReflector stage = new AvelShaderReflector(shader, target);
            stage.scan();
            stages.add(stage);
        }
        Map<Binding, Integer> bindings = new HashMap<>();
        Set<SymbolId> storedImages = new HashSet<>();
        Map<BindingClass, Integer> nextBinding = new EnumMap<>(BindingClass.class);
        Map<SymbolId, Integer> constantIds = new HashMap<>();
        for (AvelShaderReflector stage : stages) {
            for (Resource resource : stage.shader.resources()) {
                if (stage.isDescriptor(resource)) bind(bindings, nextBinding, new Binding(resource.id(), View.DECLARED), target.isVulkan ? BindingClass.SAMPLER : bindingClass(resource));
                if (stage.sampledImages.containsKey(resource.id())) bind(bindings, nextBinding, new Binding(resource.id(), View.SAMPLED_IMAGE), BindingClass.SAMPLER);
                if (stage.previousTargets.containsKey(resource.id())) bind(bindings, nextBinding, new Binding(resource.id(), View.PREVIOUS), BindingClass.SAMPLER);
                if (resource.kind() == ResourceKind.IMAGE && stage.access.containsKey(resource.id())) storedImages.add(resource.id());
            }
            for (AvelLinkedShader.LinkedOption option : stage.shader.options()) {
                if (option.mode() == AvelOptionMode.SPECIALIZATION) constantIds.putIfAbsent(option.option().id(), constantIds.size());
            }
        }
        BindingClass blockClass = target.isVulkan ? BindingClass.SAMPLER : BindingClass.UNIFORM_BLOCK;
        int blockBinding = nextBinding.getOrDefault(blockClass, 0);
        List<AvelShaderReflection.HostBlock> readBlocks = new ArrayList<>();
        for (AvelHostBlock block : hostBlocks) {
            if (stages.stream().anyMatch(stage -> stage.reads(block))) readBlocks.add(new AvelShaderReflection.HostBlock(block, blockBinding++));
        }
        List<AvelShaderReflection> reflections = new ArrayList<>(stages.size());
        List<AvelShaderReflection.Interpolant> upstream = List.of();
        for (AvelShaderReflector stage : stages) {
            AvelShaderReflection reflection = stage.reflect(bindings, storedImages, readBlocks, constantIds, upstream);
            reflections.add(reflection);
            upstream = reflection.outputs();
        }
        return reflections;
    }

    private boolean writesStorage() {
        for (Resource resource : this.shader.resources()) {
            boolean isStorage = resource.kind() == ResourceKind.STORAGE_BUFFER || resource.kind() == ResourceKind.IMAGE;
            Access access = this.access.get(resource.id());
            if (isStorage && access != null && access != Access.READ) return true;
        }
        return false;
    }

    private static void bind(Map<Binding, Integer> bindings, Map<BindingClass, Integer> nextBinding, Binding key, BindingClass bindingClass) {
        if (bindings.containsKey(key)) return;
        int binding = nextBinding.getOrDefault(bindingClass, 0);
        nextBinding.put(bindingClass, binding + 1);
        bindings.put(key, binding);
    }

    /** A sampled image keeps the image's name unless some stage of the program also binds it as an image. */
    private AvelShaderReflection reflect(Map<Binding, Integer> bindings, Set<SymbolId> storedImages, List<AvelShaderReflection.HostBlock> programBlocks, Map<SymbolId, Integer> constantIds, List<AvelShaderReflection.Interpolant> upstream) {
        Entry entry = this.shader.entry();
        List<AvelShaderReflection.Resource> resourceList = new ArrayList<>();
        for (Resource resource : this.shader.resources()) {
            if (isHostUniform(resource)) continue;
            String name = this.shader.name(resource.id());
            boolean isViewOnly = resource.kind() == ResourceKind.IMAGE || resource.kind() == ResourceKind.TARGET;
            if (!isViewOnly || this.access.containsKey(resource.id())) resourceList.add(this.resource(resource, View.DECLARED, name, resource.type(), this.isDescriptor(resource) ? bindings.get(new Binding(resource.id(), View.DECLARED)) : -1));
            AvelShaderType sampler = this.sampledImages.get(resource.id());
            if (sampler != null) resourceList.add(this.resource(resource, View.SAMPLED_IMAGE, storedImages.contains(resource.id()) ? AvelShaderNames.GENERATED_PREFIX + "sampled_" + name : name, sampler, bindings.get(new Binding(resource.id(), View.SAMPLED_IMAGE))));
            AvelShaderType previous = this.previousTargets.get(resource.id());
            if (previous != null) resourceList.add(this.resource(resource, View.PREVIOUS, AvelShaderNames.GENERATED_PREFIX + "previous_" + name, previous, bindings.get(new Binding(resource.id(), View.PREVIOUS))));
        }
        List<AvelShaderReflection.Specialization> specializations = new ArrayList<>();
        for (AvelLinkedShader.LinkedOption option : this.shader.options()) {
            SymbolId id = option.option().id();
            if (option.mode() == AvelOptionMode.SPECIALIZATION) specializations.add(new AvelShaderReflection.Specialization(id, this.shader.name(id), constantIds.get(id), option.option().defaultValue()));
        }
        List<AvelShaderReflection.HostBlock> hostBlocks = programBlocks.stream().filter(read -> this.reads(read.block())).toList();
        List<AvelShaderReflection.Interpolant> inputs = this.inputs(entry, upstream);
        List<AvelShaderReflection.Interpolant> outputs = this.interpolants(entry.outputs(), entry.stage() == Stage.TESS_CONTROL, 0);
        if (entry.stage() != Stage.COMPUTE && this.writesStorage()) this.features.add(entry.stage() == Stage.FRAGMENT ? AvelShaderFeature.FRAGMENT_STORES : AvelShaderFeature.VERTEX_STORES);
        return new AvelShaderReflection(entry.name(), entry.stage(), this.target, this.features, resourceList, this.uses(), this.uniforms(), hostBlocks, specializations, this.vertexInputs(), this.shader.hostCode().declarations(), inputs, outputs, this.fragmentOutputs(entry), entry.localSize());
    }

    private List<ResourceUse> uses() {
        List<ResourceUse> uses = new ArrayList<>();
        for (Resource resource : this.shader.resources()) {
            Access resourceAccess = this.access.getOrDefault(resource.id(), Access.READ);
            if (resource.kind() == ResourceKind.TARGET) {
                if (this.sampledTargets.contains(resource.id())) uses.add(new ResourceUse(resource.id(), View.DECLARED, resource.kind(), Usage.SAMPLED, Access.READ));
                if (this.access.containsKey(resource.id()) && resourceAccess != Access.READ) uses.add(new ResourceUse(resource.id(), View.DECLARED, resource.kind(), Usage.COLOR_OUTPUT, Access.WRITE));
                if (this.previousTargets.containsKey(resource.id())) uses.add(new ResourceUse(resource.id(), View.PREVIOUS, resource.kind(), Usage.SAMPLED, Access.READ));
                continue;
            }
            if (resource.kind() == ResourceKind.IMAGE) {
                if (this.access.containsKey(resource.id())) uses.add(new ResourceUse(resource.id(), View.DECLARED, resource.kind(), Usage.IMAGE, resourceAccess));
                if (this.sampledImages.containsKey(resource.id())) uses.add(new ResourceUse(resource.id(), View.SAMPLED_IMAGE, resource.kind(), Usage.SAMPLED, Access.READ));
                continue;
            }
            uses.add(new ResourceUse(resource.id(), View.DECLARED, resource.kind(), usage(resource), resourceAccess));
        }
        return uses;
    }

    private static Usage usage(Resource resource) {
        if (resource.kind() == ResourceKind.STORAGE_BUFFER) return Usage.STORAGE;
        if (resource.kind() == ResourceKind.UNIFORM_BLOCK || isHostUniform(resource)) return Usage.UNIFORM;
        if (resource.type() instanceof Opaque opaque && opaque.kind() == Kind.IMAGE) return Usage.IMAGE;
        return Usage.SAMPLED;
    }

    /**
     * Merges the uses of a program's stages, given in pipeline order: one use per resource, view and usage, in order of first use,
     * with the accesses of all stages combined. This is the complete list of what the program reads and writes.
     */
    public static List<ResourceUse> uses(List<AvelShaderReflection> program) {
        Map<String, ResourceUse> merged = new LinkedHashMap<>();
        for (AvelShaderReflection stage : program) {
            for (ResourceUse use : stage.uses()) merged.merge(use.id() + "/" + use.view() + "/" + use.usage(), use, (first, next) -> new ResourceUse(first.id(), first.view(), first.kind(), first.usage(), first.access().with(next.access())));
        }
        return List.copyOf(merged.values());
    }

    /** In declaration order: uniform resources, live options, host built-ins. */
    private List<AvelShaderReflection.Uniform> uniforms() {
        List<AvelShaderReflection.Uniform> uniforms = new ArrayList<>();
        for (Resource resource : this.shader.resources()) {
            if (isHostUniform(resource)) uniforms.add(new AvelShaderReflection.Uniform(this.shader.name(resource.id()), storedType(resource), resource.id().toString()));
        }
        for (AvelLinkedShader.LinkedOption option : this.shader.options()) {
            SymbolId id = option.option().id();
            if (option.mode() == AvelOptionMode.LIVE) uniforms.add(new AvelShaderReflection.Uniform(this.shader.name(id), option.option().type(), id.toString()));
        }
        this.builtins.forEach((builtinName, type) -> {
            AvelShaderBuiltins.Builtin builtin = AvelShaderBuiltins.of(builtinName);
            if (builtin.kind() == AvelShaderBuiltins.Kind.UNIFORM) uniforms.add(new AvelShaderReflection.Uniform(builtin.glslName(this.target), type, builtinName));
        });
        return uniforms;
    }

    private boolean reads(AvelHostBlock block) {
        return this.uniforms().stream().anyMatch(uniform -> block.members().containsKey(uniform.source()));
    }

    /** A host uniform is declared as the host stores it; the emitter converts each read to the type the pack sees. */
    private static AvelShaderType storedType(Resource resource) {
        AvelHostUniform host = AvelHostPrelude.frameUniform(resource.id().module(), resource.id().name());
        return host == null ? resource.type() : host.storage().numeric();
    }

    private static boolean isHostUniform(Resource resource) {
        return resource.kind() == ResourceKind.UNIFORM && !(resource.type() instanceof Opaque);
    }

    /** A target only written by this stage is a fragment output and an image only read through a sampler is a texture, not a declared descriptor. */
    private boolean isDescriptor(Resource resource) {
        if (isHostUniform(resource)) return false;
        if (resource.kind() == ResourceKind.IMAGE) return this.access.containsKey(resource.id());
        return resource.kind() != ResourceKind.TARGET || this.sampledTargets.contains(resource.id());
    }

    private AvelShaderReflection.Resource resource(Resource resource, View view, String name, AvelShaderType type, int binding) {
        Access resourceAccess = view == View.DECLARED ? this.access.getOrDefault(resource.id(), Access.READ) : Access.READ;
        int set = this.target.isVulkan ? 0 : -1;
        AvelShaderBufferLayout layout = null;
        if (resource.kind() == ResourceKind.UNIFORM_BLOCK) layout = AvelShaderLayout.STD140.layout(((Struct) resource.type()).fields());
        if (resource.kind() == ResourceKind.STORAGE_BUFFER) layout = AvelShaderLayout.STD430.layout(((Struct) resource.type()).fields());
        return new AvelShaderReflection.Resource(resource.id(), view, name, resource.kind(), type, resource.format(), set, binding, resourceAccess, layout);
    }

    private static BindingClass bindingClass(Resource resource) {
        if (resource.kind() == ResourceKind.UNIFORM_BLOCK) return BindingClass.UNIFORM_BLOCK;
        if (resource.kind() == ResourceKind.STORAGE_BUFFER) return BindingClass.STORAGE_BUFFER;
        if (resource.type() instanceof Opaque opaque && opaque.kind() == Kind.IMAGE) return BindingClass.IMAGE;
        return BindingClass.SAMPLER;
    }

    private List<AvelShaderReflection.Interpolant> inputs(Entry entry, List<AvelShaderReflection.Interpolant> upstream) {
        List<AvelShaderReflection.Interpolant> inputs = new ArrayList<>();
        int firstLocation = 0;
        for (Map.Entry<String, AvelShaderType> used : this.builtins.entrySet()) {
            AvelShaderBuiltins.Builtin builtin = AvelShaderBuiltins.of(used.getKey());
            if (builtin.kind() != AvelShaderBuiltins.Kind.INPUT) continue;
            int count = locationCount(used.getValue());
            inputs.add(new AvelShaderReflection.Interpolant(builtin.name(), builtin.glslName(this.target), used.getValue(), Interpolation.SMOOTH, false, builtin.location(), count));
            firstLocation = Math.max(firstLocation, builtin.location() + count);
        }
        boolean isStageArrayed = entry.stage() == Stage.TESS_CONTROL || entry.stage() == Stage.TESS_EVALUATION || entry.stage() == Stage.GEOMETRY;
        if (upstream.isEmpty()) {
            inputs.addAll(this.interpolants(entry.inputs(), isStageArrayed, firstLocation));
            return inputs;
        }
        Map<String, AvelShaderReflection.Interpolant> produced = new HashMap<>();
        for (AvelShaderReflection.Interpolant output : upstream) produced.put(output.source(), output);
        for (AvelShaderReflection.Interpolant own : this.interpolants(entry.inputs(), isStageArrayed, firstLocation)) {
            AvelShaderReflection.Interpolant output = produced.get(own.source());
            if (output == null) throw new IllegalArgumentException("Entry " + entry.name() + " reads " + own.source() + ", which the stage before does not write");
            inputs.add(new AvelShaderReflection.Interpolant(own.source(), own.name(), own.type(), own.interpolation(), own.isPatch(), output.location(), own.locationCount()));
        }
        return inputs;
    }

    private List<AvelShaderReflection.Interpolant> interpolants(List<Interpolant> declared, boolean isStageArrayed, int firstLocation) {
        List<AvelShaderReflection.Interpolant> interpolants = new ArrayList<>(declared.size());
        int location = firstLocation;
        for (Interpolant interpolant : declared) {
            Local local = interpolant.local();
            AvelShaderType type = isStageArrayed && !interpolant.isPatch() ? ((Array) local.type()).element() : local.type();
            int count = locationCount(type);
            interpolants.add(new AvelShaderReflection.Interpolant(local.name(), AvelShaderBuiltins.interpolantName(local.name()), type, interpolant.interpolation(), interpolant.isPatch(), location, count));
            location += count;
        }
        return interpolants;
    }

    private static int locationCount(AvelShaderType type) {
        if (type instanceof Numeric numeric) return numeric.isMatrix() ? numeric.columns() : 1;
        if (type instanceof Array array) return array.length() * locationCount(array.element());
        if (type instanceof Struct struct) {
            int count = 0;
            for (AvelShaderType.Field field : struct.fields()) count += locationCount(field.type());
            return count;
        }
        throw new IllegalArgumentException(type + " cannot pass between stages");
    }

    private List<AvelShaderReflection.VertexInput> vertexInputs() {
        List<AvelShaderReflection.VertexInput> inputs = new ArrayList<>();
        for (AvelShaderVertexFormat.Attribute attribute : this.shader.vertexInputs()) {
            String glslName = AvelShaderBuiltins.of(AvelShaderVertexFormat.ATTRIBUTE_PREFIX + attribute.name()).glslName(this.target);
            inputs.add(new AvelShaderReflection.VertexInput(attribute.name(), glslName, attribute.type(), attribute.location()));
        }
        for (AvelShaderVertexFormat.Attribute attribute : this.shader.hostCode().attributes()) inputs.add(new AvelShaderReflection.VertexInput(attribute.name(), attribute.name(), attribute.type(), attribute.location()));
        return inputs;
    }

    /* Built-in outputs follow the targets in a fixed order, so equal entries get equal locations whatever the use order. */
    private List<AvelShaderReflection.FragmentOutput> fragmentOutputs(Entry entry) {
        List<AvelShaderReflection.FragmentOutput> outputs = new ArrayList<>();
        int nextLocation = 0;
        for (Output output : entry.targets()) {
            outputs.add(new AvelShaderReflection.FragmentOutput(output.target().toString(), AvelShaderBuiltins.targetOutputName(this.shader.name(output.target())), output.type(), output.location()));
            nextLocation = Math.max(nextLocation, output.location() + 1);
        }
        for (String name : List.of("color", "emission", "screen.color")) {
            AvelShaderType type = this.builtins.get(name);
            if (type == null) continue;
            outputs.add(new AvelShaderReflection.FragmentOutput(name, AvelShaderBuiltins.of(name).glslName(this.target), type, nextLocation++));
        }
        for (String name : this.shader.hostCode().outputs()) outputs.add(new AvelShaderReflection.FragmentOutput(name, name, Numeric.vector(Scalar.FLOAT, 4), nextLocation++));
        return outputs;
    }

    private void scan() {
        Entry entry = this.shader.entry();
        if (entry.stage() == Stage.COMPUTE) this.features.add(AvelShaderFeature.COMPUTE);
        if (entry.stage() == Stage.TESS_CONTROL || entry.stage() == Stage.TESS_EVALUATION) this.features.add(AvelShaderFeature.TESSELLATION);
        for (Output output : entry.targets()) this.record(output.target(), Access.WRITE);
        for (Resource resource : this.shader.resources()) {
            if (resource.kind() == ResourceKind.STORAGE_BUFFER) this.features.add(AvelShaderFeature.STORAGE_BUFFER);
            if (resource.kind() != ResourceKind.IMAGE) this.type(resource.type());
        }
        for (AvelLinkedShader.LinkedOption option : this.shader.options()) {
            if (option.mode() == AvelOptionMode.SPECIALIZATION) this.features.add(AvelShaderFeature.SPECIALIZATION_CONSTANT);
        }
        for (Struct struct : this.shader.structs()) {
            for (AvelShaderType.Field field : struct.fields()) this.type(field.type());
        }
        Scanner scanner = new Scanner();
        for (Constant constant : this.shader.constants()) {
            this.type(constant.type());
            scanner.expression(constant.value(), Access.READ);
        }
        for (Function function : this.shader.functions()) {
            for (Local parameter : function.parameters()) this.type(parameter.type());
            this.type(function.returnType());
            if (function.body() != null) scanner.visitBlock(function.body());
        }
        scanner.visitBlock(entry.main().body());
    }

    private void type(AvelShaderType type) {
        if (type instanceof Array array) {
            if (array.element() instanceof Array) this.features.add(AvelShaderFeature.ARRAYS_OF_ARRAYS);
            this.type(array.element());
        }
        if (type instanceof Opaque opaque) {
            if (opaque.kind() == Kind.IMAGE) this.features.add(AvelShaderFeature.IMAGE);
            if (opaque.dimension() == Dimension.CUBE && opaque.isArrayed()) this.features.add(AvelShaderFeature.CUBE_ARRAY);
        }
    }

    private void record(SymbolId id, Access mode) {
        this.access.merge(id, mode, Access::with);
    }

    private final class Scanner implements Expression.Visitor<Void>, Statement.Visitor<Void> {
        /** Access of the lvalue chain being visited; READ outside assignment targets and written arguments. */
        private Access mode = Access.READ;

        private void expression(Expression expression, Access access) {
            if (expression == null) return;
            Access saved = this.mode;
            this.mode = access;
            expression.accept(this);
            this.mode = saved;
        }

        private void statement(Statement statement) {
            if (statement != null) statement.accept(this);
        }

        @Override
        public Void visitLiteral(Literal expression) {
            return null;
        }

        @Override
        public Void visitLocalRef(LocalRef expression) {
            return null;
        }

        @Override
        public Void visitGlobalRef(GlobalRef expression) {
            Resource resource = AvelShaderReflector.this.resources.get(expression.id());
            if (resource == null) return null;
            if (resource.kind() == ResourceKind.IMAGE) {
                AvelShaderReflector.this.type(expression.type());
                if (expression.type() instanceof Opaque opaque && opaque.kind() == Kind.SAMPLER) {
                    AvelShaderReflector.this.sampledImages.putIfAbsent(resource.id(), expression.type());
                } else {
                    AvelShaderReflector.this.record(resource.id(), this.mode);
                }
                return null;
            }
            if (resource.kind() != ResourceKind.TARGET) {
                AvelShaderReflector.this.record(resource.id(), this.mode);
                return null;
            }
            if (expression.age() > 0) {
                AvelShaderReflector.this.type(expression.type());
                AvelShaderReflector.this.previousTargets.putIfAbsent(resource.id(), expression.type());
            } else if (expression.type() instanceof Opaque) {
                AvelShaderReflector.this.sampledTargets.add(resource.id());
                AvelShaderReflector.this.record(resource.id(), Access.READ);
            } else {
                AvelShaderReflector.this.record(resource.id(), Access.WRITE);
            }
            return null;
        }

        @Override
        public Void visitBuiltinRef(BuiltinRef expression) {
            AvelShaderBuiltins.of(expression.name());
            AvelShaderReflector.this.builtins.putIfAbsent(expression.name(), expression.type());
            return null;
        }

        @Override
        public Void visitUnary(Unary expression) {
            boolean writes = expression.operator() != UnaryOperator.NEGATE && expression.operator() != UnaryOperator.NOT && expression.operator() != UnaryOperator.BIT_NOT;
            this.expression(expression.operand(), writes ? Access.READ_WRITE : Access.READ);
            return null;
        }

        @Override
        public Void visitBinary(Binary expression) {
            this.expression(expression.left(), Access.READ);
            this.expression(expression.right(), Access.READ);
            return null;
        }

        @Override
        public Void visitAssign(Assign expression) {
            this.expression(expression.target(), expression.operator() == null ? Access.WRITE : Access.READ_WRITE);
            this.expression(expression.value(), Access.READ);
            return null;
        }

        @Override
        public Void visitConditional(Conditional expression) {
            this.expression(expression.condition(), Access.READ);
            this.expression(expression.whenTrue(), Access.READ);
            this.expression(expression.whenFalse(), Access.READ);
            return null;
        }

        @Override
        public Void visitCall(Call expression) {
            List<Local> parameters = AvelShaderReflector.this.functions.get(expression.function()).parameters();
            for (int i = 0; i < expression.arguments().size(); i++) {
                Qualifier qualifier = parameters.get(i).qualifier();
                Access access = qualifier == Qualifier.OUT ? Access.WRITE : qualifier == Qualifier.INOUT ? Access.READ_WRITE : Access.READ;
                this.expression(expression.arguments().get(i), access);
            }
            return null;
        }

        @Override
        public Void visitBuiltinCall(BuiltinCall expression) {
            String name = expression.name();
            AvelShaderFeature feature = FUNCTION_FEATURES.get(name);
            if (feature != null) AvelShaderReflector.this.features.add(feature);
            if (name.equals("barrier")) AvelShaderReflector.this.features.add(AvelShaderReflector.this.shader.entry().stage() == Stage.COMPUTE ? AvelShaderFeature.COMPUTE : AvelShaderFeature.TESSELLATION);
            boolean isAtomic = name.startsWith("atomic") || name.startsWith("imageAtomic");
            int[] written = WRITTEN_ARGUMENTS.getOrDefault(name, new int[0]);
            for (int i = 0; i < expression.arguments().size(); i++) {
                Access access = isAtomic && i == 0 ? Access.READ_WRITE : Access.READ;
                for (int index : written) {
                    if (index == i) access = Access.WRITE;
                }
                this.expression(expression.arguments().get(i), access);
            }
            return null;
        }

        @Override
        public Void visitConstruct(Construct expression) {
            AvelShaderReflector.this.type(expression.type());
            for (Expression argument : expression.arguments()) this.expression(argument, Access.READ);
            return null;
        }

        @Override
        public Void visitConvert(Convert expression) {
            this.expression(expression.value(), Access.READ);
            return null;
        }

        @Override
        public Void visitIndex(Index expression) {
            this.expression(expression.base(), this.mode);
            this.expression(expression.index(), Access.READ);
            return null;
        }

        @Override
        public Void visitField(Field expression) {
            this.expression(expression.base(), this.mode);
            return null;
        }

        @Override
        public Void visitSwizzle(Swizzle expression) {
            this.expression(expression.base(), this.mode);
            return null;
        }

        @Override
        public Void visitBlock(Block statement) {
            for (Statement child : statement.statements()) child.accept(this);
            return null;
        }

        @Override
        public Void visitDeclare(Declare statement) {
            AvelShaderReflector.this.type(statement.local().type());
            this.expression(statement.initializer(), Access.READ);
            return null;
        }

        @Override
        public Void visitEvaluate(Evaluate statement) {
            this.expression(statement.expression(), Access.READ);
            return null;
        }

        @Override
        public Void visitIf(If statement) {
            this.expression(statement.condition(), Access.READ);
            this.statement(statement.then());
            this.statement(statement.otherwise());
            return null;
        }

        @Override
        public Void visitFor(For statement) {
            for (Statement init : statement.init()) init.accept(this);
            this.expression(statement.condition(), Access.READ);
            this.expression(statement.update(), Access.READ);
            this.statement(statement.body());
            return null;
        }

        @Override
        public Void visitWhile(While statement) {
            this.expression(statement.condition(), Access.READ);
            this.statement(statement.body());
            return null;
        }

        @Override
        public Void visitDoWhile(DoWhile statement) {
            this.statement(statement.body());
            this.expression(statement.condition(), Access.READ);
            return null;
        }

        @Override
        public Void visitSwitch(Switch statement) {
            this.expression(statement.selector(), Access.READ);
            for (Case group : statement.cases()) {
                for (Statement child : group.statements()) child.accept(this);
            }
            return null;
        }

        @Override
        public Void visitReturn(Return statement) {
            this.expression(statement.value(), Access.READ);
            return null;
        }

        @Override
        public Void visitDiscard(Discard statement) {
            return null;
        }

        @Override
        public Void visitBreak(Break statement) {
            return null;
        }

        @Override
        public Void visitContinue(Continue statement) {
            return null;
        }
    }
}
