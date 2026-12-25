package dev.elifian.avel.common.runtime.coreshader;

import dev.elifian.avel.common.api.shader.AvelProgramFamily;
import dev.elifian.avel.common.api.shader.AvelShaderHook;
import dev.elifian.avel.common.api.shader.AvelShaderInjection;
import dev.elifian.avel.common.api.shader.AvelVaryingType;
import dev.elifian.avel.common.runtime.graph.AvelSlotTable;
import dev.elifian.avel.common.shader.emit.AvelShaderEmitter;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Interpolation;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Resource;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.ResourceKind;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Stage;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.SymbolId;
import dev.elifian.avel.common.shader.ir.AvelShaderModule;
import dev.elifian.avel.common.shader.link.AvelLinkedShader;
import dev.elifian.avel.common.shader.link.AvelShaderLinker;
import dev.elifian.avel.common.shader.link.AvelShaderNames;
import dev.elifian.avel.common.shader.link.AvelShaderSpecialization;
import dev.elifian.avel.common.shader.link.AvelShaderVertexFormat;
import dev.elifian.avel.common.shader.reflect.AvelShaderReflection;
import dev.elifian.avel.common.shader.reflect.AvelShaderReflector;
import dev.elifian.avel.common.shader.reflect.AvelShaderTarget;
import dev.elifian.avel.common.shader.type.AvelShaderType;
import dev.elifian.avel.common.shader.type.AvelShaderType.Numeric;
import dev.elifian.avel.common.shader.type.AvelShaderType.Scalar;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.UnaryOperator;

/**
 * A core shader checked from {@code shaders/core/<path>.avsl}: its uniforms with their std140 layout and defaults, and the
 * vanilla programs and pack injections built from its shader block on demand. Vanilla programs depend on the vertex format
 * and, on the pipeline host, on the uniform blocks and samplers the pipeline binds; both are cached per such key.
 */
public final class AvelCoreProgram {
    /** Name of the uniform block that holds the uniforms a core shader declares, on the pipeline host. */
    public static final String USER_BLOCK = "AvslUniforms";
    private static final AvelShaderTarget TARGET = AvelShaderTarget.GLSL_330;
    private static final String PIPELINE_HEADER = "#version 330\n#extension GL_ARB_separate_shader_objects : require\n";
    private static final String LEGACY_HEADER = "#version 330\n";
    private static final String PACK_SAMPLER = AvelSlotTable.SHADER_TEXTURE_PREFIX;
    private static final String VANILLA_SAMPLER = "Sampler";
    private static final String SHELL = AvelShaderNames.GENERATED_PREFIX + "shell_";
    private static final String COLOR = AvelShaderNames.GENERATED_PREFIX + "color";
    private static final String EMISSION = AvelShaderNames.GENERATED_PREFIX + "emission";
    private static final String FOG_BLOCK = "Fog";
    private static final String LIGHTING_BLOCK = "Lighting";
    private static final int FIRST_BODY_INTERPOLANT = 6;
    private static final String[] ATTRIBUTES = {"Position", "Color", "UV0", "UV1", "UV2", "Normal"};
    private static final String[] ATTRIBUTE_TYPES = {"vec3", "vec4", "vec2", "ivec2", "ivec2", "vec3"};
    /** Prefix of the GLSL name the emitter gives a vertex attribute; vanilla programs read the element under its own name. */
    private static final String ATTRIBUTE_GLSL_PREFIX = AvelShaderNames.GENERATED_PREFIX + "attribute_";
    private static final Map<String, String> PACK_INPUTS = Map.of(ATTRIBUTE_GLSL_PREFIX + "Position", "avel_position", ATTRIBUTE_GLSL_PREFIX + "Color", "avel_color", ATTRIBUTE_GLSL_PREFIX + "UV0", "avel_uv0", ATTRIBUTE_GLSL_PREFIX + "UV2", "ivec2(round(avel_uv2 * 256.0 - 8.0))", ATTRIBUTE_GLSL_PREFIX + "Normal", "avel_normal");
    /** Every vertex format element the shells read, and everything a pipeline can bind: the widest key, checked at load. */
    static final List<String> ALL_ATTRIBUTES = List.of(ATTRIBUTES);
    static final Set<String> ALL_BINDINGS = Set.of("DynamicTransforms", "Projection", "Lighting", "Globals", "Fog", "AvslUniforms", "Sampler0", "Sampler1", "Sampler2");
    private static final Map<String, String> INCLUDES = Map.of("DynamicTransforms", "minecraft:dynamictransforms.glsl", "Projection", "minecraft:projection.glsl", LIGHTING_BLOCK, "minecraft:light.glsl", "Globals", "minecraft:globals.glsl", FOG_BLOCK, "minecraft:fog.glsl");
    /** Names the vanilla shells and the includes they pull in declare; user code must not take them. */
    static final Set<String> SHELL_NAMES = Set.of("Position", "Color", "UV0", "UV1", "UV2", "Normal", "DynamicTransforms", "Projection", LIGHTING_BLOCK, "Globals", FOG_BLOCK, USER_BLOCK, "fog_distance", "linear_fog", "linear_fog_fade", "minecraft_mix_light", "minecraft_sample_lightmap", "apply_fog", "fog_spherical_distance", "fog_cylindrical_distance", "linear_fog_value", "total_fog_value", "projection_from_position", "minecraft_compute_light", "minecraft_mix_light_separate", "MINECRAFT_LIGHT_POWER", "MINECRAFT_AMBIENT_LIGHT", "ALPHA_CUTOUT", "main");

    /** How the vanilla shell lights the colour the fragment block leaves. */
    public enum Lighting { ENTITY, LIGHTMAP, NONE }

    /** The game version family a core shader is built for: shader instances with JSON definitions, or render pipelines. */
    public enum Host {
        LEGACY_120,
        LEGACY_121,
        PIPELINE;

        public static Host current() {
//#if MC >= 26.3
            //$$ return PIPELINE;
//#elseif MC >= 1.21.1
            return LEGACY_121;
//#else
            //$$ return LEGACY_120;
//#endif
        }

        /** The uniforms the game provides, in block member order on the pipeline host. */
        public List<HostUniform> uniforms() {
            if (this == PIPELINE) {
                return List.of(new HostUniform("ModelViewMat", "mat4", "DynamicTransforms", 0.0f), new HostUniform("TextureMat", "mat4", "DynamicTransforms", 0.0f), new HostUniform("ColorModulator", "vec4", "DynamicTransforms", 1.0f), new HostUniform("ModelOffset", "vec3", "DynamicTransforms", 0.0f), new HostUniform("ProjMat", "mat4", "Projection", 0.0f), new HostUniform("Light0_Direction", "vec3", LIGHTING_BLOCK, 0.0f), new HostUniform("Light1_Direction", "vec3", LIGHTING_BLOCK, 0.0f), new HostUniform("CameraBlockPos", "ivec3", "Globals", 0.0f), new HostUniform("GlintAlpha", "float", "Globals", 0.0f), new HostUniform("CameraOffset", "vec3", "Globals", 0.0f), new HostUniform("GameTime", "float", "Globals", 0.0f), new HostUniform("ScreenSize", "vec2", "Globals", 1.0f), new HostUniform("MenuBlurRadius", "int", "Globals", 0.0f), new HostUniform("UseRgss", "int", "Globals", 0.0f), new HostUniform("FogColor", "vec4", FOG_BLOCK, 0.0f), new HostUniform("FogEnvironmentalStart", "float", FOG_BLOCK, 0.0f), new HostUniform("FogEnvironmentalEnd", "float", FOG_BLOCK, 0.0f), new HostUniform("FogRenderDistanceStart", "float", FOG_BLOCK, 0.0f), new HostUniform("FogRenderDistanceEnd", "float", FOG_BLOCK, 0.0f), new HostUniform("FogSkyEnd", "float", FOG_BLOCK, 0.0f), new HostUniform("FogCloudsEnd", "float", FOG_BLOCK, 0.0f));
            }
            List<HostUniform> uniforms = new ArrayList<>(List.of(new HostUniform("ModelViewMat", "mat4", null, 0.0f), new HostUniform("ProjMat", "mat4", null, 0.0f), new HostUniform("TextureMat", "mat4", null, 0.0f), new HostUniform("ColorModulator", "vec4", null, 1.0f), new HostUniform("FogStart", "float", null, 0.0f), new HostUniform("FogEnd", "float", null, 1.0f), new HostUniform("FogColor", "vec4", null, 0.0f), new HostUniform("FogShape", "int", null, 0.0f), new HostUniform("Light0_Direction", "vec3", null, 0.0f), new HostUniform("Light1_Direction", "vec3", null, 0.0f), new HostUniform("GameTime", "float", null, 0.0f), new HostUniform("ScreenSize", "vec2", null, 1.0f), new HostUniform("LineWidth", "float", null, 1.0f)));
            if (this == LEGACY_120) uniforms.add(new HostUniform("IViewRotMat", "mat3", null, 0.0f));
            return uniforms;
        }

        /** The AvelSL module every core shader imports implicitly: the host uniforms and the vanilla sampler units. */
        public String prelude() {
            StringBuilder prelude = new StringBuilder();
            for (HostUniform uniform : this.uniforms()) prelude.append("uniform ").append(uniform.type()).append(' ').append(uniform.name()).append(";\n");
            return prelude.append("texture gtexture = 0;\ntexture overlay = 1;\ntexture lightmap = 2;\n").toString();
        }
    }

    /** A uniform the game provides; {@code fill} is the value of every component, matrices default to identity. */
    public record HostUniform(String name, String type, String block, float fill) {
    }

    /** A uniform the core shader declares, at {@code offset} of its std140 block, with one default per component. */
    public record Uniform(String name, Numeric type, int offset, float[] defaults) {
    }

    /** The vanilla program of one vertex format; {@code definition} and {@code programName} exist only on legacy hosts. */
    public record Shell(String vertex, String fragment, String definition, String programName) {
    }

    /** A uniform or, on the pipeline host, a uniform block the pack copy reads under {@code glslName}. */
    public record DrawUniform(String vanillaName, String glslName) {
    }

    /** The core shader as injections into pack programs, and the vanilla values they read. */
    public record PackLink(List<AvelShaderInjection> injections, List<DrawUniform> drawUniforms) {
    }

    private record Key(List<String> attributes, Set<String> bindings) {
    }

    private record Body(AvelShaderReflection reflection, String text, String function) {
    }

    private final String id;
    private final String namespace;
    private final String path;
    private final Host host;
    private final List<AvelShaderModule> modules;
    private final List<String> entries;
    private final Lighting lighting;
    private final AvelProgramFamily family;
    private final List<Uniform> uniforms;
    private final int blockSize;
    private final Map<String, HostUniform> hostUniforms = new HashMap<>();
    private final Map<String, Uniform> uniformsByName = new HashMap<>();
    private final Map<SymbolId, Integer> units = new HashMap<>();
    private final Map<SymbolId, String> declaredNames = new HashMap<>();
    private final String packPrefix;
    private final Map<Key, Shell> shells = new ConcurrentHashMap<>();
    private final Map<Set<String>, PackLink> packLinks = new ConcurrentHashMap<>();

    AvelCoreProgram(String id, Host host, List<AvelShaderModule> modules, List<String> entries, Lighting lighting, AvelProgramFamily family, List<Uniform> uniforms, int blockSize) {
        this.id = id;
        int colon = id.indexOf(':');
        this.namespace = id.substring(0, colon);
        this.path = id.substring(colon + 1);
        this.host = host;
        this.modules = modules;
        this.entries = entries;
        this.lighting = lighting;
        this.family = family;
        this.uniforms = uniforms;
        this.blockSize = blockSize;
        this.packPrefix = new AvelShaderNames().allocate("avsl_" + id) + "_";
        for (HostUniform uniform : host.uniforms()) this.hostUniforms.put(uniform.name(), uniform);
        for (Uniform uniform : uniforms) this.uniformsByName.put(uniform.name(), uniform);
        for (AvelShaderModule module : modules) {
            for (Resource resource : module.resources()) {
                this.declaredNames.put(resource.id(), resource.id().name());
                if (resource.kind() == ResourceKind.TEXTURE) this.units.put(resource.id(), Integer.parseInt(resource.source()));
            }
        }
    }

    public String id() {
        return this.id;
    }

    public AvelProgramFamily family() {
        return this.family;
    }

    public Lighting lighting() {
        return this.lighting;
    }

    public List<Uniform> uniforms() {
        return this.uniforms;
    }

    /** Size in bytes of the std140 block of {@link #uniforms()}, at least 16. */
    public int blockSize() {
        return this.blockSize;
    }

    /**
     * Returns the vanilla program for geometry with vertex format elements {@code attributes}; {@code bindings} names the
     * uniform blocks and samplers a render pipeline binds and is ignored on legacy hosts.
     */
    public Shell shell(List<String> attributes, Set<String> bindings) {
        return this.shells.computeIfAbsent(new Key(List.copyOf(attributes), Set.copyOf(bindings)), this::buildShell);
    }

    /** Returns the injections that run the shader block inside pack programs; {@code bindings} as for {@link #shell}. */
    public PackLink pack(Set<String> bindings) {
        return this.packLinks.computeIfAbsent(Set.copyOf(bindings), this::buildPackLink);
    }

    private Shell buildShell(Key key) {
        Map<Stage, Body> bodies = this.bodies(AvelShaderSpecialization.DEFAULTS.withVertexFormat(AvelShaderVertexFormat.vanilla(key.attributes())), this.vanillaNames(), "", this::vanillaName);
        Set<String> definitionUniforms = new LinkedHashSet<>();
        Set<Integer> definitionUnits = new LinkedHashSet<>();
        String vertex = this.vanillaVertex(bodies.get(Stage.VERTEX), key, definitionUniforms, definitionUnits);
        String fragment = this.vanillaFragment(bodies.get(Stage.FRAGMENT), key.bindings(), definitionUniforms, definitionUnits);
        if (this.host == Host.PIPELINE) return new Shell(vertex, fragment, null, null);
        String programName = this.path + ".avsl_" + Integer.toHexString(key.attributes().hashCode());
        return new Shell(vertex, fragment, this.definition(programName, definitionUniforms, definitionUnits), programName);
    }

    private PackLink buildPackLink(Set<String> bindings) {
        String prefix = this.packPrefix;
        Map<Stage, Body> bodies = this.bodies(AvelShaderSpecialization.DEFAULTS, this.packNames(), prefix, name -> name.startsWith(AvelShaderNames.GENERATED_PREFIX) ? prefix + name : name);
        Set<DrawUniform> drawUniforms = new LinkedHashSet<>();
        String texCoord = prefix + SHELL + "texCoord";
        String color = prefix + COLOR;
        String emission = prefix + EMISSION;
        List<AvelShaderInjection> injections = new ArrayList<>(2);
        Body vertex = bodies.get(Stage.VERTEX);
        StringBuilder vertexDeclarations = new StringBuilder();
        StringBuilder vertexHook = new StringBuilder();
        AvelShaderInjection.Builder vertexInjection = AvelShaderInjection.builder(this.namespace).varying(texCoord, AvelVaryingType.VEC2);
        if (vertex != null) {
            this.declareResources(vertexDeclarations, vertex.reflection(), Set.of(), bindings, prefix + AvelShaderNames.GENERATED_PREFIX, drawUniforms, null, null);
            for (AvelShaderReflection.VertexInput input : vertex.reflection().vertexInputs()) {
                String name = prefix + input.name();
                vertexDeclarations.append(input.type()).append(' ').append(name).append(";\n");
                vertexHook.append(name).append(" = ").append(PACK_INPUTS.get(input.name())).append(";\n");
            }
            vertexDeclarations.append(vertex.text());
            vertexHook.append(vertex.function()).append("();\n");
            for (AvelShaderReflection.Interpolant output : vertex.reflection().outputs()) vertexInjection.varying(prefix + output.name(), varyingType(output.type()));
        }
        vertexHook.append(texCoord).append(" = avel_uv0;\n");
        injections.add(vertexInjection.declarationSource(vertexDeclarations.toString()).hookSource(AvelShaderHook.VERTEX_BEFORE, vertexHook.toString()).build());
        Body fragment = bodies.get(Stage.FRAGMENT);
        StringBuilder fragmentDeclarations = new StringBuilder();
        if (fragment != null) this.declareResources(fragmentDeclarations, fragment.reflection(), Set.of(0), bindings, prefix + AvelShaderNames.GENERATED_PREFIX, drawUniforms, null, null);
        else fragmentDeclarations.append("uniform sampler2D ").append(PACK_SAMPLER).append("0;\n");
        fragmentDeclarations.append("vec4 ").append(color).append(";\nfloat ").append(emission).append(";\n");
        if (fragment != null) fragmentDeclarations.append(fragment.text());
        String fragmentHook = color + " = texture(" + PACK_SAMPLER + "0, " + texCoord + ");\n" + emission + " = " + this.defaultEmission() + ";\n" + (fragment == null ? "" : fragment.function() + "();\n") + "avel_albedo = " + color + ";\n";
        AvelShaderInjection.Builder fragmentInjection = AvelShaderInjection.builder(this.namespace)
                .declarationSource(fragmentDeclarations.toString())
                .replaceAlbedo()
                .hookSource(AvelShaderHook.FRAGMENT_BEFORE, fragmentHook);
        if (this.lighting == Lighting.NONE || fragment != null && writesEmission(fragment.reflection())) {
            fragmentInjection.hookSource(AvelShaderHook.SURFACE, "avel_surface.emission = max(avel_surface.emission, " + emission + ");\n");
        }
        injections.add(fragmentInjection.build());
        return new PackLink(List.copyOf(injections), List.copyOf(drawUniforms));
    }

    /* Links, renames and emits each stage of the shader block; generated names reach the emitter through generatedNames. */
    private Map<Stage, Body> bodies(AvelShaderSpecialization specialization, Map<SymbolId, String> forced, String prefix, UnaryOperator<String> generatedNames) {
        List<AvelLinkedShader> linked = AvelShaderLinker.link(this.modules, this.entries, specialization);
        List<AvelLinkedShader> renamed = new ArrayList<>(linked.size());
        for (AvelLinkedShader shader : linked) renamed.add(rename(shader, forced, prefix));
        List<AvelShaderReflection> reflections = AvelShaderReflector.reflect(renamed, TARGET);
        Map<Stage, Body> bodies = new LinkedHashMap<>();
        for (int i = 0; i < renamed.size(); i++) {
            AvelShaderReflection reflection = reflections.get(i);
            String function = prefix + SHELL + reflection.stage().name().toLowerCase(Locale.ROOT);
            bodies.put(reflection.stage(), new Body(reflection, AvelShaderEmitter.emitEmbedded(renamed.get(i), reflection, function, generatedNames).text(), function));
        }
        return bodies;
    }

    /* Vanilla binds uniforms and samplers by name, and mods set uniforms with safeGetUniform, so resources keep their declared names. */
    private Map<SymbolId, String> vanillaNames() {
        Map<SymbolId, String> names = new HashMap<>(this.declaredNames);
        this.units.forEach((id, unit) -> names.put(id, VANILLA_SAMPLER + unit));
        return names;
    }

    private Map<SymbolId, String> packNames() {
        Map<SymbolId, String> names = new HashMap<>();
        this.declaredNames.forEach((id, name) -> names.put(id, this.packPrefix + AvelShaderNames.GENERATED_PREFIX + name));
        this.units.forEach((id, unit) -> names.put(id, PACK_SAMPLER + unit));
        return names;
    }

    private String vanillaName(String generated) {
        if (generated.startsWith(ATTRIBUTE_GLSL_PREFIX)) return generated.substring(ATTRIBUTE_GLSL_PREFIX.length());
        return this.host == Host.PIPELINE && generated.equals("gl_VertexID") ? "gl_VertexIndex" : generated;
    }

    /*
     * Gives every global of a linked stage its final name: forced names for resources, prefix plus linked name in pack copies,
     * and in vanilla programs the linked name unless a shell name or a forced name already holds it.
     */
    private static AvelLinkedShader rename(AvelLinkedShader shader, Map<SymbolId, String> forced, String prefix) {
        AvelShaderNames names = new AvelShaderNames();
        for (String name : SHELL_NAMES) names.reserve(name);
        for (int unit = 0; unit < 12; unit++) names.reserve(VANILLA_SAMPLER + unit);
        for (String name : forced.values()) names.reserve(name);
        Map<SymbolId, String> symbolNames = new HashMap<>();
        List<Map.Entry<SymbolId, String>> symbols = new ArrayList<>(shader.symbolNames().entrySet());
        symbols.sort(Comparator.comparing(entry -> entry.getKey().toString()));
        for (Map.Entry<SymbolId, String> symbol : symbols) {
            String name = forced.get(symbol.getKey());
            symbolNames.put(symbol.getKey(), name != null ? name : free(names, prefix, symbol.getValue()));
        }
        Map<String, String> structNames = new HashMap<>();
        List<Map.Entry<String, String>> structs = new ArrayList<>(shader.structNames().entrySet());
        structs.sort(Map.Entry.comparingByKey());
        for (Map.Entry<String, String> struct : structs) structNames.put(struct.getKey(), free(names, prefix, struct.getValue()));
        return new AvelLinkedShader(shader.entry(), shader.structs(), shader.constants(), shader.options(), shader.resources(), shader.shared(), shader.functions(), symbolNames, structNames, shader.vertexInputs(), shader.hostCode(), shader.readsAlphaTest(), shader.variantKey());
    }

    private static String free(AvelShaderNames names, String prefix, String linked) {
        if (!prefix.isEmpty()) return prefix + linked;
        if (!names.isTaken(linked)) {
            names.reserve(linked);
            return linked;
        }
        return names.allocate(linked);
    }

    private String vanillaVertex(Body body, Key key, Set<String> definitionUniforms, Set<Integer> definitionUnits) {
        boolean isPipeline = this.host == Host.PIPELINE;
        Set<String> bindings = key.bindings();
        List<String> attributes = key.attributes();
        StringBuilder source = new StringBuilder(isPipeline ? PIPELINE_HEADER : LEGACY_HEADER);
        if (!isPipeline && this.lighting == Lighting.ENTITY) source.append("#moj_import <light.glsl>\n");
        if (!isPipeline) source.append("#moj_import <fog.glsl>\n");
        for (int i = 0; i < ATTRIBUTES.length; i++) {
            if (i == 0 || attributes.contains(ATTRIBUTES[i])) source.append(this.location(i)).append("in ").append(ATTRIBUTE_TYPES[i]).append(' ').append(ATTRIBUTES[i]).append(";\n");
        }
        Set<String> shellUniforms = new LinkedHashSet<>(List.of("ModelViewMat", "ProjMat"));
        if (!isPipeline) shellUniforms.add("FogShape");
        if (this.host == Host.LEGACY_120) shellUniforms.add("IViewRotMat");
        if (this.directionalLight(bindings)) shellUniforms.addAll(List.of("Light0_Direction", "Light1_Direction"));
        if (isPipeline && this.binds(bindings, FOG_BLOCK)) shellUniforms.add("FogColor");
        Set<Integer> shellUnits = new LinkedHashSet<>();
        if (this.lightmap(bindings)) shellUnits.add(2);
        boolean hasOverlay = this.overlay(attributes, bindings);
        if (hasOverlay) shellUnits.add(1);
        this.declareResources(source, body == null ? null : body.reflection(), shellUnits, bindings, "", null, definitionUniforms, definitionUnits, shellUniforms);
        this.shellInterpolants(source, "out ");
        if (body != null) {
            for (AvelShaderReflection.Interpolant output : body.reflection().outputs()) this.bodyInterpolant(source, output, "out ");
            source.append(body.text());
        }
        source.append("void main() {\n    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);\n");
        if (body != null) source.append("    ").append(body.function()).append("();\n");
        if (isPipeline && this.binds(bindings, FOG_BLOCK)) {
            source.append("    ").append(SHELL).append("sphericalDistance = fog_spherical_distance(Position);\n    ").append(SHELL).append("cylindricalDistance = fog_cylindrical_distance(Position);\n");
        } else if (isPipeline) {
            source.append("    ").append(SHELL).append("sphericalDistance = 0.0;\n    ").append(SHELL).append("cylindricalDistance = 0.0;\n");
        } else {
            source.append("    ").append(SHELL).append("fogDistance = ").append(this.host == Host.LEGACY_120 ? "fog_distance(ModelViewMat, IViewRotMat * Position, FogShape)" : "fog_distance(Position, FogShape)").append(";\n");
        }
        source.append("    ").append(SHELL).append("texCoord = ").append(attributes.contains("UV0") ? "UV0" : "vec2(0.0)").append(";\n");
        source.append("    ").append(SHELL).append("tint = ").append(attributes.contains("Color") ? "Color" : "vec4(1.0)").append(";\n");
        source.append("    ").append(SHELL).append("light = ").append(this.vertexLight(attributes, bindings)).append(";\n");
        if (this.lighting == Lighting.ENTITY) source.append("    ").append(SHELL).append("overlay = ").append(hasOverlay ? "texelFetch(Sampler1, UV1, 0)" : "vec4(1.0)").append(";\n");
        return source.append("}\n").toString();
    }

    private String vanillaFragment(Body body, Set<String> bindings, Set<String> definitionUniforms, Set<Integer> definitionUnits) {
        boolean isPipeline = this.host == Host.PIPELINE;
        boolean hasFog = !isPipeline || this.binds(bindings, FOG_BLOCK);
        StringBuilder source = new StringBuilder(isPipeline ? PIPELINE_HEADER : LEGACY_HEADER + "#moj_import <fog.glsl>\n");
        Set<String> shellUniforms = new LinkedHashSet<>(List.of("ColorModulator", "FogColor"));
        if (!isPipeline) shellUniforms.addAll(List.of("FogStart", "FogEnd"));
        this.declareResources(source, body == null ? null : body.reflection(), Set.of(0), bindings, "", null, definitionUniforms, definitionUnits, shellUniforms);
        this.shellInterpolants(source, "in ");
        if (body != null) {
            for (AvelShaderReflection.Interpolant input : body.reflection().inputs()) this.bodyInterpolant(source, input, "in ");
        }
        source.append(this.location(0)).append("out vec4 ").append(SHELL).append("fragColor;\n");
        source.append("vec4 ").append(COLOR).append(";\nfloat ").append(EMISSION).append(";\n");
        if (body != null) source.append(body.text());
        source.append("void main() {\n    ").append(COLOR).append(" = texture(Sampler0, ").append(SHELL).append("texCoord);\n    ").append(EMISSION).append(" = ").append(this.defaultEmission()).append(";\n");
        if (body != null) source.append("    ").append(body.function()).append("();\n");
        source.append("    vec4 color = ").append(COLOR).append(" * ").append(SHELL).append("tint * ColorModulator;\n");
        source.append(isPipeline ? "#ifdef ALPHA_CUTOUT\n    if (color.a < ALPHA_CUTOUT) discard;\n#endif\n" : "    if (color.a < 0.1) discard;\n");
        if (this.lighting == Lighting.ENTITY) source.append("    color.rgb = mix(").append(SHELL).append("overlay.rgb, color.rgb, ").append(SHELL).append("overlay.a);\n");
        source.append("    color *= mix(").append(SHELL).append("light, vec4(1.0), clamp(").append(EMISSION).append(", 0.0, 1.0));\n");
        if (isPipeline && hasFog) {
            source.append("    ").append(SHELL).append("fragColor = apply_fog(color, ").append(SHELL).append("sphericalDistance, ").append(SHELL).append("cylindricalDistance, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, FogColor);\n");
        } else if (isPipeline) {
            source.append("    ").append(SHELL).append("fragColor = color;\n");
        } else {
            source.append("    ").append(SHELL).append("fragColor = linear_fog(color, ").append(SHELL).append("fogDistance, FogStart, FogEnd, FogColor);\n");
        }
        return source.append("}\n").toString();
    }

    private void declareResources(StringBuilder source, AvelShaderReflection reflection, Set<Integer> shellUnits, Set<String> bindings, String prefix, Set<DrawUniform> drawUniforms, Set<String> definitionUniforms, Set<Integer> definitionUnits) {
        this.declareResources(source, reflection, shellUnits, bindings, prefix, drawUniforms, definitionUniforms, definitionUnits, Set.of());
    }

    /*
     * Declares the samplers and uniforms one stage reads. Uniforms of an unbound pipeline block become constants holding their
     * defaults; a bound block is pulled in whole, by include in vanilla programs and as a prefixed copy in pack programs.
     */
    private void declareResources(StringBuilder source, AvelShaderReflection reflection, Set<Integer> shellUnits, Set<String> bindings, String prefix, Set<DrawUniform> drawUniforms, Set<String> definitionUniforms, Set<Integer> definitionUnits, Set<String> shellUniforms) {
        Set<Integer> units = new LinkedHashSet<>(shellUnits);
        Set<String> uniformNames = new LinkedHashSet<>(shellUniforms);
        if (reflection != null) {
            for (AvelShaderReflection.Resource resource : reflection.resources()) {
                Integer unit = this.units.get(resource.id());
                if (unit != null) units.add(unit);
            }
            for (AvelShaderReflection.Uniform uniform : reflection.uniforms()) uniformNames.add(uniform.source().substring(uniform.source().lastIndexOf(':') + 1));
        }
        String sampler = prefix.isEmpty() ? VANILLA_SAMPLER : PACK_SAMPLER;
        for (int unit : units) source.append("uniform sampler2D ").append(sampler).append(unit).append(";\n");
        if (definitionUnits != null) definitionUnits.addAll(units);
        Set<String> blocks = new LinkedHashSet<>();
        for (String name : uniformNames) {
            HostUniform host = this.hostUniforms.get(name);
            String type = host != null ? host.type() : this.uniformsByName.get(name).type().toString();
            String block = host != null ? host.block() : this.host == Host.PIPELINE ? USER_BLOCK : null;
            if (block != null && this.binds(bindings, block)) {
                blocks.add(block);
            } else if (block != null) {
                source.append("const ").append(type).append(' ').append(prefix).append(name).append(" = ").append(this.literal(name)).append(";\n");
            } else {
                source.append("uniform ").append(type).append(' ').append(prefix).append(name).append(";\n");
                if (drawUniforms != null) drawUniforms.add(new DrawUniform(name, prefix + name));
                if (definitionUniforms != null) definitionUniforms.add(name);
            }
        }
        for (String block : blocks) {
            if (drawUniforms != null) drawUniforms.add(new DrawUniform(block, prefix + block));
            if (prefix.isEmpty() && !block.equals(USER_BLOCK)) {
                source.append("#include <").append(INCLUDES.get(block)).append(">\n");
                continue;
            }
            source.append("layout(std140) uniform ").append(prefix).append(block).append(" {\n");
            if (block.equals(USER_BLOCK)) {
                for (Uniform uniform : this.uniforms) source.append("    ").append(uniform.type()).append(' ').append(prefix).append(uniform.name()).append(";\n");
            } else {
                for (HostUniform uniform : this.host.uniforms()) {
                    if (block.equals(uniform.block())) source.append("    ").append(uniform.type()).append(' ').append(prefix).append(uniform.name()).append(";\n");
                }
            }
            source.append("};\n");
        }
    }

    private void shellInterpolants(StringBuilder source, String direction) {
        if (this.host == Host.PIPELINE) {
            source.append(this.location(0)).append(direction).append("float ").append(SHELL).append("sphericalDistance;\n");
            source.append(this.location(1)).append(direction).append("float ").append(SHELL).append("cylindricalDistance;\n");
        } else {
            source.append(direction).append("float ").append(SHELL).append("fogDistance;\n");
        }
        source.append(this.location(2)).append(direction).append("vec2 ").append(SHELL).append("texCoord;\n");
        source.append(this.location(3)).append(direction).append("vec4 ").append(SHELL).append("tint;\n");
        source.append(this.location(4)).append(direction).append("vec4 ").append(SHELL).append("light;\n");
        if (this.lighting == Lighting.ENTITY) source.append(this.location(5)).append(direction).append("vec4 ").append(SHELL).append("overlay;\n");
    }

    private void bodyInterpolant(StringBuilder source, AvelShaderReflection.Interpolant interpolant, String direction) {
        source.append(this.location(FIRST_BODY_INTERPOLANT + interpolant.location()));
        if (interpolant.interpolation() == Interpolation.FLAT) source.append("flat ");
        if (interpolant.interpolation() == Interpolation.NO_PERSPECTIVE) source.append("noperspective ");
        source.append(direction).append(interpolant.type()).append(' ').append(interpolant.name()).append(";\n");
    }

    private String location(int location) {
        return this.host == Host.PIPELINE ? "layout(location = " + location + ") " : "";
    }

    private boolean binds(Set<String> bindings, String name) {
        return this.host != Host.PIPELINE || bindings.contains(name);
    }

    private boolean directionalLight(Set<String> bindings) {
        return this.lighting == Lighting.ENTITY && this.binds(bindings, LIGHTING_BLOCK);
    }

    private boolean lightmap(Set<String> bindings) {
        return this.lighting != Lighting.NONE && this.binds(bindings, VANILLA_SAMPLER + 2);
    }

    private boolean overlay(List<String> attributes, Set<String> bindings) {
        return this.lighting == Lighting.ENTITY && attributes.contains("UV1") && this.binds(bindings, VANILLA_SAMPLER + 1);
    }

    private String vertexLight(List<String> attributes, Set<String> bindings) {
        String normal = attributes.contains("Normal") ? "Normal" : "vec3(0.0, 1.0, 0.0)";
        String uv2 = attributes.contains("UV2") ? "(vec2(UV2) + 8.0) / 256.0" : "vec2(248.0 / 256.0)";
        List<String> factors = new ArrayList<>(2);
        if (this.directionalLight(bindings)) factors.add("minecraft_mix_light(Light0_Direction, Light1_Direction, " + normal + ", vec4(1.0))");
        if (this.lightmap(bindings)) factors.add("texture(Sampler2, " + uv2 + ")");
        return factors.isEmpty() ? "vec4(1.0)" : String.join(" * ", factors);
    }

    private String defaultEmission() {
        return this.lighting == Lighting.NONE ? "1.0" : "0.0";
    }

    private static boolean writesEmission(AvelShaderReflection reflection) {
        for (AvelShaderReflection.FragmentOutput output : reflection.fragmentOutputs()) {
            if (output.name().equals(EMISSION)) return true;
        }
        return false;
    }

    private static AvelVaryingType varyingType(AvelShaderType type) {
        return AvelVaryingType.valueOf(type.toString().toUpperCase(Locale.ROOT));
    }

    private String literal(String name) {
        HostUniform host = this.hostUniforms.get(name);
        if (host != null && host.type().startsWith("mat")) return host.type() + "(1.0)";
        if (host != null) return host.type().startsWith("i") ? host.type() + "(" + (int) host.fill() + ")" : host.type() + "(" + host.fill() + ")";
        Uniform uniform = this.uniformsByName.get(name);
        boolean isInteger = uniform.type().scalar() != Scalar.FLOAT;
        StringBuilder literal = new StringBuilder(uniform.type().toString()).append('(');
        for (int i = 0; i < uniform.defaults().length; i++) {
            if (i > 0) literal.append(", ");
            literal.append(isInteger ? Integer.toString((int) uniform.defaults()[i]) : Float.toString(uniform.defaults()[i]));
        }
        return literal.append(')').toString();
    }

    private String definition(String programName, Set<String> uniformNames, Set<Integer> units) {
        StringBuilder json = new StringBuilder("{\"vertex\":\"").append(this.namespace).append(':').append(programName).append("\",\"fragment\":\"").append(this.namespace).append(':').append(programName).append("\",\"samplers\":[");
        int index = 0;
        for (int unit : units) json.append(index++ > 0 ? "," : "").append("{\"name\":\"").append(VANILLA_SAMPLER).append(unit).append("\"}");
        json.append("],\"uniforms\":[");
        index = 0;
        for (String name : uniformNames) {
            HostUniform host = this.hostUniforms.get(name);
            String type = host != null ? host.type() : this.uniformsByName.get(name).type().toString();
            json.append(index++ > 0 ? "," : "").append("{\"name\":\"").append(name).append("\",\"type\":\"").append(jsonType(type)).append("\",\"count\":").append(componentCount(type)).append(",\"values\":[");
            float[] values = host != null ? hostValues(host) : this.uniformsByName.get(name).defaults();
            for (int i = 0; i < values.length; i++) json.append(i > 0 ? "," : "").append(values[i]);
            json.append("]}");
        }
        return json.append("]}").toString();
    }

    private static float[] hostValues(HostUniform uniform) {
        int count = componentCount(uniform.type());
        float[] values = new float[count];
        int size = uniform.type().equals("mat4") ? 4 : 3;
        for (int i = 0; i < count; i++) values[i] = uniform.type().startsWith("mat") ? i % size == i / size ? 1.0f : 0.0f : uniform.fill();
        return values;
    }

    private static String jsonType(String type) {
        if (type.equals("mat4")) return "matrix4x4";
        if (type.equals("mat3")) return "matrix3x3";
        return type.startsWith("int") || type.startsWith("ivec") ? "int" : "float";
    }

    private static int componentCount(String type) {
        return switch (type) {
            case "mat4" -> 16;
            case "mat3" -> 9;
            case "float", "int" -> 1;
            default -> type.charAt(type.length() - 1) - '0';
        };
    }
}
