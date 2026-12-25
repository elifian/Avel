package dev.elifian.avel.common.runtime.program;

import dev.elifian.avel.common.api.shader.AvelShaderHook;
import dev.elifian.avel.common.api.shader.AvelShaderInjection;
import dev.elifian.avel.common.glsl.directive.AvelAlphaTest;
import dev.elifian.avel.common.glsl.layout.AvelFrameLayout;
import dev.elifian.avel.common.glsl.layout.AvelVertexLayout;
import dev.elifian.avel.common.glsl.layout.AvelVertexLayouts;
import dev.elifian.avel.common.graph.AvelGraphShader;
import dev.elifian.avel.common.graph.AvelGraphValidator;
import dev.elifian.avel.common.pack.compat.AvelElementVariantPlan;
import dev.elifian.avel.common.pack.graph.AvelHostGraphIds;
import dev.elifian.avel.common.pack.graph.AvelNativeGraphLoader;
import dev.elifian.avel.common.pack.graph.AvelNativeSurface;
import dev.elifian.avel.common.runtime.AvelGpuCapabilities;
import dev.elifian.avel.common.runtime.control.override.AvelFamilyInjections;
import dev.elifian.avel.common.runtime.graph.AvelDrawKey;
import dev.elifian.avel.common.runtime.pack.AvelShaderDump;
import dev.elifian.avel.common.runtime.texture.target.AvelTextureFormats;
import dev.elifian.avel.common.shader.emit.AvelEmittedShader;
import dev.elifian.avel.common.shader.emit.AvelShaderEmitter;
import dev.elifian.avel.common.shader.host.AvelHostBlock;
import dev.elifian.avel.common.shader.host.AvelHostUniforms;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Literal;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Option;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.ResourceKind;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Stage;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.SymbolId;
import dev.elifian.avel.common.shader.ir.AvelShaderModule;
import dev.elifian.avel.common.shader.link.AvelLinkedShader;
import dev.elifian.avel.common.shader.link.AvelShaderLinker;
import dev.elifian.avel.common.shader.link.AvelShaderSpecialization;
import dev.elifian.avel.common.shader.link.AvelShaderVertexFormat;
import dev.elifian.avel.common.shader.reflect.AvelShaderBuiltins;
import dev.elifian.avel.common.shader.reflect.AvelShaderReflection;
import dev.elifian.avel.common.shader.reflect.AvelShaderTarget;
import dev.elifian.avel.common.shader.type.AvelShaderType;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBindings;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipelineDescriptor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuResourceBinding;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuShaderSource;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Supplier;
import org.jetbrains.annotations.Nullable;

/**
 * Graph program of a native pack: linked AvelSL entries emitted for the executor's target, GLSL 330 to 450 or Vulkan
 * GLSL, which the Vulkan executor compiles itself. A draw variant is linked per element set and per vertex format of the
 * draw key, shared by the keys whose formats have the same element list; the linker folds inputs a format lacks to their
 * defaults. The family and key injections of mods, which are GLSL text, run around the entries of draw variants on GL, see
 * {@link #applicableInjections}; Vulkan has no host GLSL to put them in.
 */
public final class AvelNativeProgram implements AvelWarmableProgram {
    private static final String SCREEN_COLOR = "screen.color";
    /** AvelVertexLayouts names a vanilla layout by this prefix and its format's element names joined by '_'. */
    private static final String VANILLA_LAYOUT_PREFIX = "vanilla:";
    private static final String UV0_ELEMENT = "UV0";
    private static final String LIGHT_ELEMENT = "UV2";
    private static final AvelShaderBuiltins.Builtin SCREEN_UV = AvelShaderBuiltins.of("screen.uv");
    private static final AvelShaderBuiltins.Builtin VERTEX_ID = AvelShaderBuiltins.of("vertex.id");
    private static final int THIS_FRAME = 0;
    private static final int PREVIOUS_FRAME = 1;
    /** Samplers of mods with this prefix are bound by the caller that draws, not through the plan. */
    private static final String CALLER_BOUND_SAMPLER_PREFIX = "chaos_";

    private final AvelGraphShader shader;
    private final List<AvelLinkedShader> stages;
    private final List<AvelShaderModule> modules;
    private final List<String> entries;
    private final AvelShaderSpecialization specialization;
    private final List<Map<String, String>> overridesBySet;
    private final AvelShaderTarget target;
    private final AvelHostUniforms hostUniforms;
    private final @Nullable AvelHostBlock customBlock;
    private final AvelNativeSurface surface;
    private final boolean isVertexAndFragment;
    private final boolean writesSwayMotion;
    private final boolean readsAlphaTest;
    private final ChaosGpuExecutor executor;
    private final Executor background;
    private final @Nullable AvelShaderDump dump;
    private final AvelPrograms owner;
    private final AvelPendingVariant[] passBySet;
    private final List<Map<DrawFormat, AvelPendingVariant>> drawsBySet;
    private final AvelDrawSlots drawSlots;

    /**
     * @param stages the entries linked with {@code specialization}, which the passes of the base set run
     * @param specialization the player's option values; specialization constants take theirs, or the option default
     * @param overridesBySet option values each element set replaces, by bare option name, as the pack's element mapping
     *     names them; the base set replaces none
     * @param hostBlocks the host's uniform blocks; frame resources hold their buffers under the block names
     * @param writesSwayMotion whether scene draws write sway motion, see {@link AvelNativeSway}
     * @param background links and emits the shader text
     * @param dump takes the emitted text; null when the setting is off
     */
    AvelNativeProgram(AvelGraphShader shader, List<AvelLinkedShader> stages, List<AvelShaderModule> modules, AvelShaderSpecialization specialization, List<Map<String, String>> overridesBySet, AvelShaderTarget target, List<AvelHostBlock> hostBlocks, AvelFamilyInjections familyInjections, boolean writesSwayMotion, ChaosGpuExecutor executor, Executor background, @Nullable AvelShaderDump dump, AvelPrograms owner) {
        this.shader = shader;
        this.stages = stages;
        this.modules = modules;
        this.specialization = specialization;
        this.overridesBySet = overridesBySet;
        this.target = target;
        this.hostUniforms = new AvelHostUniforms(hostBlocks, false);
        this.customBlock = hostBlocks.stream().filter(block -> block.name().equals(AvelFrameLayout.CUSTOM_BLOCK_NAME)).findFirst().orElse(null);
        this.surface = AvelNativeSurface.of(modules);
        this.isVertexAndFragment = stages.size() == 2 && stages.get(0).entry().stage() == Stage.VERTEX && stages.get(1).entry().stage() == Stage.FRAGMENT;
        this.writesSwayMotion = writesSwayMotion && this.isVertexAndFragment && !target.isVulkan && stages.get(1).entry().targets().size() < AvelGraphValidator.MAX_COLOR_ATTACHMENTS - 1;
        this.readsAlphaTest = stages.stream().anyMatch(AvelLinkedShader::readsAlphaTest);
        this.executor = executor;
        this.background = background;
        this.dump = dump;
        this.owner = owner;
        List<String> entries = new ArrayList<>(stages.size());
        for (AvelLinkedShader stage : stages) entries.add(stage.entry().name());
        this.entries = List.copyOf(entries);
        int setCount = overridesBySet.size();
        this.passBySet = new AvelPendingVariant[setCount];
        this.drawsBySet = new ArrayList<>(setCount);
        this.drawSlots = new AvelDrawSlots(this, familyInjections, setCount);
        for (int set = 0; set < setCount; set++) {
            Map<String, String> overrides = overridesBySet.get(set);
            this.passBySet[set] = new AvelPendingVariant(owner, this, () -> this.begin(overrides, () -> DrawInput.NONE));
            this.drawsBySet.add(new HashMap<>());
        }
    }

    @Override
    public AvelGraphShader shader() {
        return this.shader;
    }

    @Override
    public @Nullable AvelProgramVariant draw(AvelDrawKey key, int elementSet, boolean isShadow) {
        return this.drawSlots.draw(key, this.setIndex(elementSet), isShadow);
    }

    @Override
    public @Nullable AvelProgramVariant pass(int elementSet) {
        return this.passBySet[this.setIndex(elementSet)].poll();
    }

    @Override
    public AvelPendingVariant passVariant(int elementSet) {
        return this.passBySet[this.setIndex(elementSet)];
    }

    @Override
    public AvelPendingVariant drawVariant(AvelDrawKey key, int elementSet, boolean isShadow, List<AvelShaderInjection> familyInjections) {
        int set = this.setIndex(elementSet);
        Map<String, String> overrides = this.overridesBySet.get(set);
        AvelVertexLayout layout = key.layout();
        boolean isAlphaTested = this.readsAlphaTest && !key.alphaTest().equals(AvelAlphaTest.OFF);
        View view = isShadow ? View.SHADOW : View.of(key);
        List<AvelShaderInjection> injections = this.applicableInjections(AvelDrawSlots.injections(key, familyInjections), view);
        return this.drawsBySet.get(set).computeIfAbsent(new DrawFormat(layout.name(), elementNames(key), isAlphaTested, view, injections), format -> new AvelPendingVariant(this.owner, this, () -> this.begin(overrides, () -> this.drawInput(layout, format))));
    }

    /**
     * The injections a draw in {@code view} runs: all of them in a program of exactly a vertex and a fragment entry, where
     * values pass between the two stages, and in other programs those that only touch the vertex. Like the GLSL path, sky
     * and shadow draws decode no surface.
     */
    private List<AvelShaderInjection> applicableInjections(List<AvelShaderInjection> injections, View view) {
        if (injections.isEmpty() || this.target.isVulkan) return List.of();
        boolean decodesSurface = view != View.SHADOW && view != View.SKY;
        return injections.stream().filter(injection -> !injection.isEmpty() && (decodesSurface || !injection.hasHook(AvelShaderHook.SURFACE)) && (this.isVertexAndFragment || isVertexOnly(injection))).toList();
    }

    private static boolean isVertexOnly(AvelShaderInjection injection) {
        boolean hasFragmentHook = injection.hasHook(AvelShaderHook.FRAGMENT_BEFORE) || injection.hasHook(AvelShaderHook.FRAGMENT_AFTER) || injection.hasHook(AvelShaderHook.SURFACE);
        return injection.varyings().isEmpty() && !injection.replacesAlbedo() && !hasFragmentHook;
    }

    /**
     * Far geometry of an addon layout shades its colour with the layout's fragment code, which only the hooked fragment
     * text carries, so only on GL and in a program of exactly a vertex and a fragment entry. Runs on the background
     * executor: parsing the hook texts takes tens of ms a variant.
     */
    private DrawInput drawInput(AvelVertexLayout layout, DrawFormat format) {
        boolean shadesFarGeometry = this.isVertexAndFragment && format.view() == View.FAR_GEOMETRY && !this.target.isVulkan;
        String addonFragment = shadesFarGeometry ? AvelVertexLayouts.addonFragment(layout) : "";
        boolean isHooked = !addonFragment.isEmpty() || !format.injections().isEmpty();
        AvelShaderVertexFormat decoded = isHooked ? AvelNativeHooks.format(layout, format.attributes(), format.view(), format.injections(), this.customBlock, this.surface, this.modules, this.isVertexAndFragment, addonFragment, this.owner.hostCodes()) : AvelVertexDecodes.sceneFormat(layout, format.attributes(), format.view());
        boolean sways = this.writesSwayMotion && format.view() == View.SCENE && AvelTransformCompiler.swaysByLayout(layout);
        AvelShaderVertexFormat vertexFormat = sways ? AvelNativeSway.writing(decoded, layout == AvelVertexLayouts.vanillaEntity()) : decoded;
        Map<String, String> samplers = isHooked ? AvelNativeHooks.samplers(format.injections(), addonFragment) : Map.of();
        String name = " " + layout.name() + " " + String.join("_", format.attributes()) + " " + format.view() + (format.isAlphaTested() ? " alpha_test" : "") + (format.injections().isEmpty() ? "" : " hooks " + Integer.toHexString(format.injections().hashCode()));
        return new DrawInput(name, layout, vertexFormat, format.view().frame(), format.isAlphaTested(), samplers);
    }

    private int setIndex(int elementSet) {
        return elementSet < this.passBySet.length ? elementSet : AvelElementVariantPlan.BASE_SET;
    }

    /**
     * Elements the key's batches supply, by location; a blank name holds the location of uv0 or light the source does not
     * supply, which the draw disables or sets to full light.
     */
    static List<String> elementNames(AvelDrawKey key) {
        AvelVertexLayout layout = key.layout();
        List<String> attributes = layout.attributes();
        int supplied = attributes.size();
        if (layout.name().startsWith(VANILLA_LAYOUT_PREFIX)) {
            // A vanilla layout appends the extended attributes its format lacks; the host binds nothing there.
            while (!layout.name().equals(VANILLA_LAYOUT_PREFIX + String.join("_", attributes.subList(0, supplied)))) supplied--;
        }
        List<String> names = new ArrayList<>(attributes.subList(0, supplied));
        if (!key.hasUv0()) names.replaceAll(name -> name.equals(UV0_ELEMENT) ? "" : name);
        if (!key.hasLight()) names.replaceAll(name -> name.equals(LIGHT_ELEMENT) ? "" : name);
        return List.copyOf(names);
    }

    /** Live options keep their uniform; the pack's element mapping can only switch the folded ones. */
    private static AvelShaderSpecialization withOverrides(AvelShaderSpecialization specialization, List<AvelShaderModule> modules, Map<String, String> overrides) {
        if (overrides.isEmpty()) return specialization;
        Map<SymbolId, Literal> values = new HashMap<>(specialization.values());
        for (AvelShaderModule module : modules) {
            for (Option option : module.options()) {
                String value = overrides.get(option.id().name());
                if (value != null && !option.isLive()) values.put(option.id(), literal(option, value));
            }
        }
        return new AvelShaderSpecialization(values, specialization.specializationConstants(), specialization.dimension(), specialization.vertexFormat());
    }

    private static Literal literal(Option option, String text) {
        AvelShaderType.Numeric type = (AvelShaderType.Numeric) option.type();
        double value = type.scalar() == AvelShaderType.Scalar.BOOL ? (Boolean.parseBoolean(text) ? 1.0 : 0.0) : Double.parseDouble(text);
        return new Literal(type, value, option.location());
    }

    @Override
    public void close() {
        for (AvelPendingVariant variant : this.passBySet) variant.close();
        for (Map<DrawFormat, AvelPendingVariant> draws : this.drawsBySet) {
            for (AvelPendingVariant variant : draws.values()) variant.close();
        }
    }

    /** Picks the emission target from what the executor runs: Vulkan GLSL on Vulkan, else the highest GL target it has. */
    public static AvelShaderTarget target(ChaosGpuExecutor executor) {
        if (AvelGpuCapabilities.isVulkan(executor)) return AvelShaderTarget.VULKAN_450;
        int glslVersion = AvelGpuCapabilities.glVersion(executor);
        if (glslVersion >= AvelShaderTarget.GLSL_450.version) return AvelShaderTarget.GLSL_450;
        return glslVersion >= AvelShaderTarget.GLSL_410.version ? AvelShaderTarget.GLSL_410 : AvelShaderTarget.GLSL_330;
    }

    /** The variant id is a content hash of the linked entries, too long for a driver log; the program names the pass. */
    private String label() {
        return "avel " + this.shader.program();
    }

    private AvelPipelineCompile<?, AvelProgramVariant.Linked> begin(Map<String, String> overrides, Supplier<DrawInput> input) {
        String label = this.label();
        CompletableFuture<Emitted> text = CompletableFuture.supplyAsync(() -> this.emit(overrides, input.get()), this.background);
        return new AvelPipelineCompile<>(label, text, new Linker(this, label));
    }

    private Emitted emit(Map<String, String> overrides, DrawInput input) {
        AvelShaderSpecialization specialization = withOverrides(this.specialization, this.modules, overrides);
        AvelShaderVertexFormat vertexFormat = input.vertexFormat();
        List<AvelLinkedShader> stages;
        if (vertexFormat != null) stages = AvelShaderLinker.link(this.modules, this.entries, specialization.withVertexFormat(vertexFormat));
        else if (overrides.isEmpty()) stages = this.stages;
        else stages = AvelShaderLinker.link(this.modules, this.entries, specialization);
        AvelHostUniforms uniforms = this.hostUniforms.with(input.frame()).withAlphaTest(input.isAlphaTested());
        List<AvelEmittedShader> emitted = AvelShaderEmitter.emit(stages, this.target, uniforms);
        if (this.dump != null) this.writeDump(overrides, input, emitted);
        return new Emitted(specialization.values(), emitted, input);
    }

    private void writeDump(Map<String, String> overrides, DrawInput input, List<AvelEmittedShader> emitted) {
        String variant = this.label() + input.name() + (overrides.isEmpty() ? "" : " set " + this.overridesBySet.indexOf(overrides));
        for (AvelEmittedShader shader : emitted) this.dump.write(variant, extension(shader.reflection().stage()), shader.text());
    }

    private AvelPipelineCompile.Link<AvelProgramVariant.Linked> link(Emitted text, String label) {
        List<AvelEmittedShader> emitted = text.shaders();
        DrawInput input = text.input();
        Map<Stage, AvelEmittedShader> byStage = new EnumMap<>(Stage.class);
        for (AvelEmittedShader shader : emitted) byStage.put(shader.reflection().stage(), shader);
        ChaosGpuPipelineDescriptor descriptor = descriptor(byStage, label);
        Map<String, AvelShaderReflection.Resource> resources = resources(emitted);
        Map<String, Integer> hostBlocks = hostBlocks(emitted);
        if (!this.target.hasBindingQualifiers()) bindResources(descriptor, resources.values(), hostBlocks);
        if (this.target.isVulkan) specialize(descriptor, text);
        return new AvelPipelineCompile.Link<>(this.executor.beginPipeline(descriptor), pipeline -> linked(pipeline, emitted.get(emitted.size() - 1).reflection(), slots(pipeline, resources.values(), hostBlocks, input)));
    }

    private static ChaosGpuPipelineDescriptor descriptor(Map<Stage, AvelEmittedShader> byStage, String label) {
        AvelEmittedShader compute = byStage.get(Stage.COMPUTE);
        if (compute != null) return ChaosGpuPipelineDescriptor.compute(label, ChaosGpuShaderSource.raw(label + " " + extension(Stage.COMPUTE), compute.text()));
        ChaosGpuShaderSource vertex = byStage.containsKey(Stage.VERTEX) ? source(byStage, Stage.VERTEX, label) : ChaosGpuShaderSource.raw(label + " " + extension(Stage.VERTEX), fullscreenVertex(byStage.get(Stage.FRAGMENT).reflection().target()));
        ChaosGpuPipelineDescriptor descriptor = ChaosGpuPipelineDescriptor.draw(label, vertex, source(byStage, Stage.FRAGMENT, label));
        if (byStage.containsKey(Stage.TESS_EVALUATION)) descriptor.tessellation(byStage.containsKey(Stage.TESS_CONTROL) ? source(byStage, Stage.TESS_CONTROL, label) : null, source(byStage, Stage.TESS_EVALUATION, label));
        if (byStage.containsKey(Stage.GEOMETRY)) descriptor.geometry(source(byStage, Stage.GEOMETRY, label));
        return descriptor;
    }

    /**
     * Vertex stage the host runs under a fullscreen pass, which has no vertex block: one triangle over the screen from
     * three vertices without a buffer, as {@code layout/fullscreen_init.glsl} draws it, feeding {@code screen.uv}.
     */
    static String fullscreenVertex(AvelShaderTarget target) {
        String vertexIndex = VERTEX_ID.glslName(target);
        String screenUv = SCREEN_UV.glslName(target);
        String location = target.hasInterpolantLocations() ? "layout(location = " + SCREEN_UV.location() + ") " : "";
        return """
                %s
                %sout vec2 %s;
                void main() {
                    vec2 corner = vec2(float((%s & 1) << 1), float(%s & 2));
                    %s = corner;
                    gl_Position = vec4(corner * 2.0 - 1.0, 0.0, 1.0);
                }
                """.formatted(target.versionLine(), location, screenUv, vertexIndex, vertexIndex, screenUv);
    }

    private static ChaosGpuShaderSource source(Map<Stage, AvelEmittedShader> byStage, Stage stage, String label) {
        return ChaosGpuShaderSource.raw(label + " " + extension(stage), byStage.get(stage).text());
    }

    private static String extension(Stage stage) {
        return switch (stage) {
            case VERTEX -> "vsh";
            case TESS_CONTROL -> "tcs";
            case TESS_EVALUATION -> "tes";
            case GEOMETRY -> "gsh";
            case FRAGMENT -> "fsh";
            case COMPUTE -> "csh";
        };
    }

    /** Bound resources of all stages by GLSL name; a resource several stages use keeps the strongest access. */
    private static Map<String, AvelShaderReflection.Resource> resources(List<AvelEmittedShader> emitted) {
        Map<String, AvelShaderReflection.Resource> resources = new LinkedHashMap<>();
        for (AvelEmittedShader shader : emitted) {
            for (AvelShaderReflection.Resource resource : shader.reflection().resources()) {
                if (resource.binding() < 0 || resource.kind() == ResourceKind.UNIFORM) continue;
                AvelShaderReflection.Resource known = resources.putIfAbsent(resource.name(), resource);
                if (known != null && known.access() != resource.access()) resources.put(resource.name(), withAccess(known, AvelShaderReflection.Access.READ_WRITE));
            }
        }
        return resources;
    }

    private static AvelShaderReflection.Resource withAccess(AvelShaderReflection.Resource resource, AvelShaderReflection.Access access) {
        return new AvelShaderReflection.Resource(resource.id(), resource.view(), resource.name(), resource.kind(), resource.type(), resource.format(), resource.set(), resource.binding(), access, resource.layout());
    }

    /** Binding of each host block some stage reads, by block name. */
    private static Map<String, Integer> hostBlocks(List<AvelEmittedShader> emitted) {
        Map<String, Integer> bindings = new LinkedHashMap<>();
        for (AvelEmittedShader shader : emitted) {
            for (AvelShaderReflection.HostBlock read : shader.reflection().hostBlocks()) bindings.put(read.block().name(), read.binding());
        }
        return bindings;
    }

    /** GL below 4.2 has no binding qualifiers; the backend sets the reflected bindings by name after linking. */
    private static void bindResources(ChaosGpuPipelineDescriptor descriptor, Iterable<AvelShaderReflection.Resource> resources, Map<String, Integer> hostBlocks) {
        for (AvelShaderReflection.Resource resource : resources) descriptor.resourceBinding(resource.name(), resourceBindingKind(resource), resource.binding());
        hostBlocks.forEach((name, binding) -> descriptor.resourceBinding(name, ChaosGpuResourceBinding.Kind.UNIFORM_BLOCK, binding));
    }

    private static ChaosGpuResourceBinding.Kind resourceBindingKind(AvelShaderReflection.Resource resource) {
        if (resource.type() instanceof AvelShaderType.Opaque opaque) return opaque.kind() == AvelShaderType.Kind.IMAGE ? ChaosGpuResourceBinding.Kind.IMAGE : ChaosGpuResourceBinding.Kind.TEXTURE;
        return resource.kind() == ResourceKind.STORAGE_BUFFER ? ChaosGpuResourceBinding.Kind.STORAGE_BLOCK : ChaosGpuResourceBinding.Kind.UNIFORM_BLOCK;
    }

    private static void specialize(ChaosGpuPipelineDescriptor descriptor, Emitted text) {
        Set<Integer> specialized = new HashSet<>();
        for (AvelEmittedShader shader : text.shaders()) {
            for (AvelShaderReflection.Specialization constant : shader.reflection().specializations()) {
                if (!specialized.add(constant.constantId())) continue;
                Literal value = text.optionValues().getOrDefault(constant.option(), constant.defaultValue());
                switch (value.type().scalar()) {
                    case BOOL -> descriptor.specialize(constant.constantId(), value.booleanValue());
                    case INT, UINT -> descriptor.specialize(constant.constantId(), (int) value.value());
                    case FLOAT -> descriptor.specialize(constant.constantId(), (float) value.value());
                }
            }
        }
    }

    private static AvelProgramVariant.Linked linked(ChaosGpuPipeline pipeline, AvelShaderReflection last, List<AvelSlotDeclaration> slots) {
        if (last.stage() != Stage.COMPUTE) return AvelProgramVariant.Linked.draw(pipeline, colorOutputs(last), slots);
        int[] localSize = last.localSize();
        return new AvelProgramVariant.Linked(pipeline, List.of(), slots, localSize[0], localSize[1], localSize[2]);
    }

    /**
     * Slots of the reflected resources at their fixed bindings and of the samplers of hook texts at units the binder assigns,
     * which it picks around every fixed unit of the same slot list.
     */
    private static List<AvelSlotDeclaration> slots(ChaosGpuPipeline pipeline, Iterable<AvelShaderReflection.Resource> resources, Map<String, Integer> hostBlocks, DrawInput input) {
        AvelVertexLayout layout = input.layout();
        List<AvelSlotDeclaration> slots = new ArrayList<>();
        for (AvelShaderReflection.Resource resource : resources) {
            String id = AvelNativeGraphLoader.resourceId(resource.id(), resource.kind());
            if (id == null) id = resource.id().name();
            if (layout != null) id = AvelIrisFacts.drawResource(layout, id);
            ChaosGpuBindings.Kind kind = slotKind(resource);
            boolean isImage = kind == ChaosGpuBindings.Kind.IMAGE;
            boolean isShadow = resource.type() instanceof AvelShaderType.Opaque opaque && opaque.isShadow();
            boolean writes = resource.access() != AvelShaderReflection.Access.READ;
            int age = resource.view() == AvelShaderReflection.View.PREVIOUS ? PREVIOUS_FRAME : THIS_FRAME;
            slots.add(new AvelSlotDeclaration(id, kind, resource.binding(), -1, isShadow, writes, isImage ? AvelTextureFormats.parse(resource.format(), null) : null, age));
        }
        hostBlocks.forEach((name, binding) -> slots.add(new AvelSlotDeclaration(name, ChaosGpuBindings.Kind.UNIFORM, binding, -1, false, false, null, THIS_FRAME)));
        input.samplers().forEach((sampler, type) -> {
            int location = pipeline.uniform(sampler);
            if (location < 0 || sampler.startsWith(CALLER_BOUND_SAMPLER_PREFIX)) return;
            String generated = AvelIrisFacts.generatedSampler(sampler);
            String resource = generated == null ? sampler : generated;
            slots.add(new AvelSlotDeclaration(layout == null ? resource : AvelIrisFacts.drawResource(layout, resource), AvelTransformedProgram.slotKind(type), AvelSlotDeclaration.ASSIGNED, location, type.endsWith("Shadow"), false, null, THIS_FRAME));
        });
        return List.copyOf(slots);
    }

    private static ChaosGpuBindings.Kind slotKind(AvelShaderReflection.Resource resource) {
        if (!(resource.type() instanceof AvelShaderType.Opaque opaque)) return resource.kind() == ResourceKind.STORAGE_BUFFER ? ChaosGpuBindings.Kind.STORAGE : ChaosGpuBindings.Kind.UNIFORM;
        if (opaque.kind() == AvelShaderType.Kind.IMAGE) return ChaosGpuBindings.Kind.IMAGE;
        if (opaque.isArrayed()) return ChaosGpuBindings.Kind.TEXTURE_2D_ARRAY;
        return switch (opaque.dimension()) {
            case D1 -> ChaosGpuBindings.Kind.TEXTURE_1D;
            case D3 -> ChaosGpuBindings.Kind.TEXTURE_3D;
            case CUBE -> ChaosGpuBindings.Kind.TEXTURE_CUBE;
            case BUFFER -> ChaosGpuBindings.Kind.TEXTURE_BUFFER;
            default -> ChaosGpuBindings.Kind.TEXTURE_2D;
        };
    }

    private static List<String> colorOutputs(AvelShaderReflection fragment) {
        List<AvelShaderReflection.FragmentOutput> outputs = new ArrayList<>(fragment.fragmentOutputs());
        outputs.sort(Comparator.comparingInt(AvelShaderReflection.FragmentOutput::location));
        List<String> ids = new ArrayList<>(outputs.size());
        for (AvelShaderReflection.FragmentOutput output : outputs) ids.add(output.source().equals(SCREEN_COLOR) ? AvelHostGraphIds.OUTPUT : output.source().substring(output.source().lastIndexOf(':') + 1));
        return List.copyOf(ids);
    }

    /** What a draw variant looks at, which picks its fragment guard and the frame values it reads. */
    enum View {
        SHADOW, SCENE, SKY, WEATHER, FAR_GEOMETRY;

        static View of(AvelDrawKey key) {
            if (AvelVertexLayouts.isAddon(key.layout())) return FAR_GEOMETRY;
            return switch (key.geometry()) {
                case SKY, CELESTIAL, CLOUDS -> SKY;
                case WEATHER -> WEATHER;
                default -> SCENE;
            };
        }

        AvelHostBlock frame() {
            return switch (this) {
                case SHADOW, SCENE, WEATHER -> AvelHostBlock.FRAME;
                case SKY -> AvelHostBlock.FRAME_OF_SKY;
                case FAR_GEOMETRY -> AvelHostBlock.FRAME_OF_FAR_GEOMETRY;
            };
        }
    }

    /** A draw variant's key: the layout picks the decode, the attributes the locations it reads. */
    private record DrawFormat(String layout, List<String> attributes, boolean isAlphaTested, View view, List<AvelShaderInjection> injections) {
    }

    /**
     * What a variant is emitted for; layout and vertex format are null for a pass variant, which draws no geometry.
     *
     * @param name tells the variants of a program apart in the shader dump
     * @param samplers the samplers hook and layout texts declare, GLSL name to GLSL type
     */
    private record DrawInput(String name, @Nullable AvelVertexLayout layout, @Nullable AvelShaderVertexFormat vertexFormat, AvelHostBlock frame, boolean isAlphaTested, Map<String, String> samplers) {
        static final DrawInput NONE = new DrawInput("", null, null, AvelHostBlock.FRAME_OF_SCREEN, false, Map.of());
    }

    /** Emitted text of one variant's stages, the option values they were linked with and what they were emitted for. */
    private record Emitted(Map<SymbolId, Literal> optionValues, List<AvelEmittedShader> shaders, DrawInput input) {
    }

    private record Linker(AvelNativeProgram program, String label) implements AvelPipelineCompile.Linker<Emitted, AvelProgramVariant.Linked> {
        @Override
        public AvelPipelineCompile.Link<AvelProgramVariant.Linked> begin(Emitted text) {
            return this.program.link(text, this.label);
        }

        @Override
        public String explain(Emitted text, String message) {
            for (AvelEmittedShader shader : text.shaders()) {
                if (message.contains(this.label + " " + extension(shader.reflection().stage()))) return shader.sourceMap().annotate(message);
            }
            return message;
        }
    }
}
