package dev.elifian.avel.common.avsl.compile;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.elifian.avel.common.api.shader.AvelProgramFamily;
import dev.elifian.avel.common.api.shader.AvelShaderHook;
import dev.elifian.avel.common.api.shader.AvelShaderInjection;
import dev.elifian.avel.common.api.shader.AvelVaryingType;
import dev.elifian.avel.common.avsl.parse.AvslModule;
import dev.elifian.avel.common.avsl.parse.AvslModule.Body;
import dev.elifian.avel.common.avsl.parse.AvslModule.Declaration;
import dev.elifian.avel.common.avsl.parse.AvslModule.Location;
import dev.elifian.avel.common.avsl.parse.AvslParser;
import dev.elifian.avel.common.avsl.parse.AvslTokens;
import dev.elifian.avel.common.avsl.parse.AvslTokens.Token;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslLexer;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

public final class AvslCoreCompiler {
    private static final String LIBRARY_FOLDER = "/avel/";
    private static final String PACK_PREFIX = "avsl_";
    private static final String PACK_SAMPLER = "avel_shaderTexture";
    private static final String VANILLA_SAMPLER = "Sampler";
    private static final String TEXCOORD = "texCoord";
    private static final String EMISSION = "emission";
    private static final String POSITION = "Position";
    private static final int ALBEDO_UNIT = 0;
    private static final int OVERLAY_UNIT = 1;
    private static final int LIGHTMAP_UNIT = 2;
    private static final Set<String> BUILT_IN_OBJECTS = Set.of("vertex", "fragment", "avel");
    private static final Set<String> VARYING_QUALIFIERS = Set.of("flat", "smooth", "noperspective");
    private static final Set<String> UNIFORM_TYPES = Set.of("float", "vec2", "vec3", "vec4", "int", "ivec2", "ivec3");
    private static final Map<String, String> VANILLA_VERTEX_MEMBERS = Map.of("position", "avsl_position", "color", "avsl_color", "uv0", "avsl_uv0", "uv2", "avsl_uv2", "normal", "avsl_normal", "id", "gl_VertexID");
    private static final Map<String, String> PIPELINE_VERTEX_MEMBERS = Map.of("position", "avsl_position", "color", "avsl_color", "uv0", "avsl_uv0", "uv2", "avsl_uv2", "normal", "avsl_normal", "id", "gl_VertexIndex");
    private static final Map<String, String> PACK_VERTEX_MEMBERS = Map.of("position", "avel_position", "color", "avel_color", "uv0", "avel_uv0", "uv2", "avel_uv2", "normal", "avel_normal", "id", "gl_VertexID");
    private static final Map<String, String> FRAGMENT_MEMBERS = Map.of("coord", "gl_FragCoord", "front", "gl_FrontFacing");
    private static final Map<String, Integer> BUILT_IN_SAMPLERS = Map.of("gtexture", ALBEDO_UNIT, "overlay", OVERLAY_UNIT, "lightmap", LIGHTMAP_UNIT);
    private static final Map<String, String> ATTRIBUTES = attributes();
    private static final Map<String, Uniform> BUILT_IN_UNIFORMS = builtInUniforms();
    private static final String PIPELINE_HEADER = "#version 330\n#extension GL_ARB_separate_shader_objects : require\n";
    private static final String USER_BLOCK = "AvslUniforms";
    private static final String FOG_BLOCK = "Fog";
    private static final int FIRST_USER_VARYING_LOCATION = 6;
    private static final Map<String, List<Uniform>> PIPELINE_BLOCKS = pipelineBlocks();
    private static final String LIGHTING_BLOCK = "Lighting";
    private static final Map<String, String> PIPELINE_INCLUDES = Map.of("DynamicTransforms", "minecraft:dynamictransforms.glsl", "Projection", "minecraft:projection.glsl", LIGHTING_BLOCK, "minecraft:light.glsl", "Globals", "minecraft:globals.glsl", FOG_BLOCK, "minecraft:fog.glsl");
    private static final List<String> PIPELINE_VERTEX_UNIFORMS = List.of("ModelViewMat", "ProjMat");
    private static final List<String> PIPELINE_FRAGMENT_UNIFORMS = List.of("ColorModulator", "FogColor");
//#if MC >= 1.21.1
    private static final List<String> VERTEX_UNIFORMS = List.of("ModelViewMat", "ProjMat", "FogShape");
    private static final String FOG_DISTANCE = "fog_distance(avsl_position, FogShape)";
//#else
    //$$ private static final List<String> VERTEX_UNIFORMS = List.of("ModelViewMat", "ProjMat", "FogShape", "IViewRotMat");
    //$$ private static final String FOG_DISTANCE = "fog_distance(ModelViewMat, IViewRotMat * avsl_position, FogShape)";
//#endif
    private static final List<String> LIGHT_UNIFORMS = List.of("Light0_Direction", "Light1_Direction");
    private static final List<String> FRAGMENT_UNIFORMS = List.of("ColorModulator", "FogStart", "FogEnd", "FogColor");

    private enum Stage { VERTEX, FRAGMENT }

    private enum Lighting { ENTITY, LIGHTMAP, NONE }

    private final String id;
    private final String namespace;
    private final String path;
    private final String packPrefix;
    private final AvslModule module;
    private final List<String> problems;
    private final int problemsBefore;
    private final boolean isPipeline;
    private final Set<String> bindings;
    private final Map<String, List<Declaration>> declared = new HashMap<>();
    private final Map<String, Uniform> uniforms;
    private final List<Uniform> userUniforms = new ArrayList<>();
    private final Map<String, Integer> samplers = new HashMap<>(BUILT_IN_SAMPLERS);
    private Lighting lighting = Lighting.ENTITY;
    private AvelProgramFamily family = AvelProgramFamily.ENTITIES;

    private AvslCoreCompiler(String id, AvslModule module, List<String> problems, int problemsBefore, boolean isPipeline, Set<String> bindings) {
        this.id = id;
        int separator = id.indexOf(':');
        this.namespace = id.substring(0, separator);
        this.path = id.substring(separator + 1);
        this.packPrefix = PACK_PREFIX + id.replaceAll("[^A-Za-z0-9]+", "_") + "_";
        this.module = module;
        this.problems = problems;
        this.problemsBefore = problemsBefore;
        this.isPipeline = isPipeline;
        this.bindings = bindings;
        this.uniforms = isPipeline ? pipelineUniforms() : new LinkedHashMap<>(BUILT_IN_UNIFORMS);
    }

    public static AvslCoreShader compile(String id, String file, AvslParser.SourceReader reader, List<String> attributes, List<String> problems) throws IOException {
        return compile(id, file, reader, attributes, false, Set.of(), problems);
    }

    public static AvslCoreShader compilePipeline(String id, String file, AvslParser.SourceReader reader, List<String> attributes, Set<String> bindings, List<String> problems) throws IOException {
        return compile(id, file, reader, attributes, true, bindings, problems);
    }

    private static AvslCoreShader compile(String id, String file, AvslParser.SourceReader reader, List<String> attributes, boolean isPipeline, Set<String> bindings, List<String> problems) throws IOException {
        int problemsBefore = problems.size();
        AvslModule module = AvslParser.parse(file, reader, problems);
        if (problems.size() > problemsBefore) return null;
        AvslCoreCompiler compiler = new AvslCoreCompiler(id, module, problems, problemsBefore, isPipeline, bindings);
        AvslModule.Shader shader = compiler.shader(file);
        return compiler.hasProblems() ? null : compiler.lower(shader, attributes);
    }

    public static AvslCoreShader.UniformBlock uniformBlock(String id, String file, AvslParser.SourceReader reader, List<String> problems) throws IOException {
        int problemsBefore = problems.size();
        AvslModule module = AvslParser.parse(file, reader, problems);
        if (problems.size() > problemsBefore) return null;
        AvslCoreCompiler compiler = new AvslCoreCompiler(id, module, problems, problemsBefore, true, Set.of(USER_BLOCK));
        compiler.shader(file);
        return compiler.hasProblems() ? null : std140(compiler.userUniforms);
    }

    private static AvslCoreShader.UniformBlock std140(List<Uniform> uniforms) {
        List<AvslCoreShader.Member> members = new ArrayList<>(uniforms.size());
        int offset = 0;
        for (Uniform uniform : uniforms) {
            int count = componentCount(uniform.type());
            int alignment = count == 1 ? 4 : count == 2 ? 8 : 16;
            offset = roundUp(offset, alignment);
            List<Float> defaults = new ArrayList<>(count);
            for (int i = 0; i < count; i++) defaults.add(uniform.value(i, count));
            members.add(new AvslCoreShader.Member(uniform.name(), uniform.type(), offset, List.copyOf(defaults)));
            offset += count * Float.BYTES;
        }
        return new AvslCoreShader.UniformBlock(List.copyOf(members), Math.max(16, roundUp(offset, 16)));
    }

    private static int roundUp(int value, int alignment) {
        return (value + alignment - 1) / alignment * alignment;
    }

    private boolean binds(String name) {
        return !this.isPipeline || this.bindings.contains(name);
    }

    private Map<String, Uniform> pipelineUniforms() {
        Map<String, Uniform> uniforms = new LinkedHashMap<>();
        for (Map.Entry<String, List<Uniform>> block : PIPELINE_BLOCKS.entrySet()) {
            boolean isBound = binds(block.getKey());
            for (Uniform member : block.getValue()) uniforms.put(member.name(), isBound ? member : member.constant());
        }
        return uniforms;
    }

    private boolean hasProblems() {
        return this.problems.size() > this.problemsBefore;
    }

    private AvslModule.Shader shader(String file) {
        rejectPackItems(file);
        for (Declaration declaration : this.module.declarations) {
            if (declaration.location().file().startsWith(LIBRARY_FOLDER)) continue;
            for (String name : declaration.names()) {
                this.declared.computeIfAbsent(name, unused -> new ArrayList<>()).add(declaration);
            }
        }
        for (AvslModule.Expression expression : this.module.expressions) declareUniform(expression);
        for (AvslModule.Sampler sampler : this.module.samplers) {
            if (this.samplers.putIfAbsent(sampler.name(), sampler.unit()) != null) {
                problem(sampler.location(), "texture " + sampler.name() + " is already declared");
            }
        }
        if (this.module.shaders.size() != 1) {
            this.problems.add(file + ": a core shader file has exactly one shader { vertex { ... } fragment { ... } } block, found " + this.module.shaders.size());
            return null;
        }
        AvslModule.Shader shader = this.module.shaders.get(0);
        if (shader.lighting() != null) this.lighting = lighting(shader);
        if (shader.family() != null) this.family = family(shader);
        return shader;
    }

    private void rejectPackItems(String file) {
        for (AvslModule.Option option : this.module.options) {
            rejectPackItem(option.location(), "option " + option.name());
        }
        for (AvslModule.Target target : this.module.targets) {
            rejectPackItem(target.location(), "target " + target.name());
        }
        for (AvslModule.Image image : this.module.images) rejectPackItem(image.location(), "image " + image.name());
        for (AvslModule.Buffer buffer : this.module.buffers) {
            rejectPackItem(buffer.location(), "buffer " + buffer.name());
        }
        for (AvslModule.Texture texture : this.module.textures) {
            rejectPackItem(texture.location(), "texture " + texture.name() + " with a path");
        }
        for (AvslModule.Dimension declared : this.module.dimensions) {
            rejectPackItem(declared.location(), "dimension " + declared.name());
        }
        for (AvslModule.Pass pass : this.module.passes) rejectPackItem(pass.location(), "pass " + pass.name());
        for (AvslModule.Layer layer : this.module.layers) rejectPackItem(layer.location(), "layer " + layer.name());
        for (AvslModule.Setting setting : this.module.world.values()) {
            rejectPackItem(setting.location(), "the world section");
        }
        for (AvslModule.Setting setting : this.module.shadow.values()) {
            rejectPackItem(setting.location(), "the shadow section");
        }
        for (AvslModule.Setting setting : this.module.menu.values()) {
            rejectPackItem(setting.location(), "the menu section");
        }
        if (!this.module.rawBlocks.isEmpty()) this.problems.add(file + ": raw blocks belong to shader packs");
    }

    private void rejectPackItem(Location location, String item) {
        problem(location, item + " belongs to shader packs; a core shader has uniforms, textures, functions and one shader block");
    }

    private void declareUniform(AvslModule.Expression expression) {
        String name = expression.name();
        if (!expression.isUniform()) {
            problem(expression.location(), "variable " + name + " belongs to shader packs; core shaders read values from uniforms");
        } else if (!UNIFORM_TYPES.contains(expression.type())) {
            problem(expression.location(), "uniform " + name + " is " + expression.type() + "; core shader uniforms are float, vec2, vec3, vec4, int, ivec2 or ivec3");
        } else if (this.uniforms.containsKey(name)) {
            problem(expression.location(), name + " is already a uniform of core shaders");
        } else {
            Uniform uniform = new Uniform(name, expression.type(), defaultValues(expression), this.isPipeline && binds(USER_BLOCK) ? USER_BLOCK : null);
            this.uniforms.put(name, uniform);
            this.userUniforms.add(uniform);
        }
    }

    private List<Float> defaultValues(AvslModule.Expression expression) {
        List<Float> values = new ArrayList<>();
        List<Token> tokens = AvslTokens.tokenize(expression.value());
        for (int i = 0; i < tokens.size(); i++) {
            Token token = tokens.get(i);
            if (token.kind() != AvelGlslLexer.Kind.NUMBER) continue;
            int previous = AvslTokens.previousSignificant(tokens, i);
            boolean isNegative = previous >= 0 && tokens.get(previous).is("-");
            try {
                float value = Float.parseFloat(token.text());
                values.add(isNegative ? -value : value);
            } catch (NumberFormatException notDecimal) {
                problem(expression.location(), "uniform " + expression.name() + " defaults to plain decimals, got " + token.text());
            }
        }
        int components = componentCount(expression.type());
        if (values.size() != 1 && values.size() != components) {
            problem(expression.location(), "uniform " + expression.name() + " needs 1 or " + components + " default values, like " + expression.type() + "(0.0)");
        }
        return values;
    }

    private Lighting lighting(AvslModule.Shader shader) {
        try {
            return Lighting.valueOf(shader.lighting().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException unknown) {
            problem(shader.location(), "lighting is entity, lightmap or none, got " + shader.lighting());
            return Lighting.ENTITY;
        }
    }

    private AvelProgramFamily family(AvslModule.Shader shader) {
        try {
            return AvelProgramFamily.valueOf(shader.family().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException unknown) {
            List<String> families = Arrays.stream(AvelProgramFamily.values()).map(family -> family.name().toLowerCase(Locale.ROOT)).toList();
            problem(shader.location(), "unknown family " + shader.family() + "; families are " + String.join(", ", families));
            return AvelProgramFamily.ENTITIES;
        }
    }

    private AvslCoreShader lower(AvslModule.Shader shader, List<String> attributes) {
        Writer vertex = new Writer(false, new ArrayList<>());
        String vertexMain = vertex.main(Stage.VERTEX, shader.vertex());
        Writer fragment = new Writer(false, vertex.varyings);
        String fragmentMain = fragment.main(Stage.FRAGMENT, shader.fragment());
        Writer pack = new Writer(true, new ArrayList<>());
        String packVertexMain = pack.main(Stage.VERTEX, shader.vertex());
        String packFragmentMain = pack.main(Stage.FRAGMENT, shader.fragment());
        if (hasProblems()) return null;
        Set<Uniform> definitionUniforms = new LinkedHashSet<>();
        Set<Integer> definitionSamplers = new TreeSet<>();
        String vertexSource = vanillaVertex(vertex, vertexMain, attributes, definitionUniforms, definitionSamplers);
        String fragmentSource = vanillaFragment(fragment, fragmentMain, definitionUniforms, definitionSamplers);
        AvelShaderInjection injection = injection(pack, packVertexMain, packFragmentMain);
        if (this.isPipeline) {
            List<AvslCoreShader.DrawUniform> drawBlocks = blocks(pack.uniformsUsed).stream().map(block -> new AvslCoreShader.DrawUniform(block, this.packPrefix + block)).toList();
            return new AvslCoreShader(this.id, null, null, vertexSource, fragmentSource, this.family, injection, drawBlocks);
        }
        String programName = this.path + ".avsl_" + Integer.toHexString(attributes.hashCode());
        String definition = definition(programName, definitionUniforms, definitionSamplers);
        List<AvslCoreShader.DrawUniform> drawUniforms = pack.uniformsUsed.stream().map(name -> new AvslCoreShader.DrawUniform(name, this.packPrefix + name)).toList();
        return new AvslCoreShader(this.id, programName, definition, vertexSource, fragmentSource, this.family, injection, drawUniforms);
    }

    private String vanillaVertex(Writer writer, String main, List<String> attributes, Set<Uniform> definitionUniforms, Set<Integer> definitionSamplers) {
        StringBuilder source = new StringBuilder(this.isPipeline ? PIPELINE_HEADER : "#version 150\n");
        if (!this.isPipeline && this.lighting == Lighting.ENTITY) source.append("#moj_import <light.glsl>\n");
        if (!this.isPipeline) source.append("#moj_import <fog.glsl>\n");
        appendDirectives(source);
        int location = 0;
        for (Map.Entry<String, String> attribute : ATTRIBUTES.entrySet()) {
            String name = attribute.getKey();
            if (name.equals(POSITION) || attributes.contains(name)) {
                source.append(layout(location)).append("in ").append(attribute.getValue()).append(' ').append(name).append(";\n");
            }
            location++;
        }
        List<String> shellUniforms = new ArrayList<>(this.isPipeline ? PIPELINE_VERTEX_UNIFORMS : VERTEX_UNIFORMS);
        if (directionalLight()) shellUniforms.addAll(LIGHT_UNIFORMS);
        appendUniforms(source, shellUniforms, writer, definitionUniforms);
        Set<Integer> units = new TreeSet<>(writer.unitsUsed);
        if (this.lighting != Lighting.NONE && binds(VANILLA_SAMPLER + LIGHTMAP_UNIT)) units.add(LIGHTMAP_UNIT);
        if (overlay(attributes)) units.add(OVERLAY_UNIT);
        appendSamplers(source, units, definitionSamplers);
        appendShellVaryings(source, "out ");
        appendVaryings(source, "out ", writer.varyings);
        appendDeclarations(source, writer);
        source.append("void main() {\n    vec3 avsl_position = Position;\n");
        source.append("    vec4 avsl_color = ").append(attributes.contains("Color") ? "Color" : "vec4(1.0)").append(";\n");
        source.append("    vec2 avsl_uv0 = ").append(attributes.contains("UV0") ? "UV0" : "vec2(0.0)").append(";\n");
        source.append("    vec2 avsl_uv2 = ").append(attributes.contains("UV2") ? "(vec2(UV2) + 8.0) / 256.0" : "vec2(248.0 / 256.0)").append(";\n");
        source.append("    vec3 avsl_normal = ").append(attributes.contains("Normal") ? "Normal" : "vec3(0.0, 1.0, 0.0)").append(";\n");
        appendBlock(source, main);
        source.append("    gl_Position = ProjMat * ModelViewMat * vec4(avsl_position, 1.0);\n");
        if (this.isPipeline && binds(FOG_BLOCK)) {
            source.append("    avsl_sphericalDistance = fog_spherical_distance(avsl_position);\n    avsl_cylindricalDistance = fog_cylindrical_distance(avsl_position);\n");
        } else if (this.isPipeline) {
            source.append("    avsl_sphericalDistance = 0.0;\n    avsl_cylindricalDistance = 0.0;\n");
        } else {
            source.append("    avsl_fogDistance = ").append(FOG_DISTANCE).append(";\n");
        }
        source.append("    avsl_texCoord = avsl_uv0;\n    avsl_tint = avsl_color;\n");
        source.append("    avsl_light = ").append(vertexLight()).append(";\n");
        if (this.lighting == Lighting.ENTITY) {
            source.append("    avsl_overlay = ").append(overlay(attributes) ? "texelFetch(Sampler1, UV1, 0)" : "vec4(1.0)").append(";\n");
        }
        return source.append("}\n").toString();
    }

    private boolean directionalLight() {
        return this.lighting == Lighting.ENTITY && binds(LIGHTING_BLOCK);
    }

    private boolean overlay(List<String> attributes) {
        return this.lighting == Lighting.ENTITY && attributes.contains("UV1") && binds(VANILLA_SAMPLER + OVERLAY_UNIT);
    }

    private String vertexLight() {
        List<String> factors = new ArrayList<>();
        if (directionalLight()) {
            factors.add("minecraft_mix_light(Light0_Direction, Light1_Direction, avsl_normal, vec4(1.0))");
        }
        if (this.lighting != Lighting.NONE && binds(VANILLA_SAMPLER + LIGHTMAP_UNIT)) {
            factors.add("texture(Sampler2, avsl_uv2)");
        }
        return factors.isEmpty() ? "vec4(1.0)" : String.join(" * ", factors);
    }

    private String vanillaFragment(Writer writer, String main, Set<Uniform> definitionUniforms, Set<Integer> definitionSamplers) {
        StringBuilder source = new StringBuilder(this.isPipeline ? PIPELINE_HEADER : "#version 150\n#moj_import <fog.glsl>\n");
        appendDirectives(source);
        appendUniforms(source, this.isPipeline ? PIPELINE_FRAGMENT_UNIFORMS : FRAGMENT_UNIFORMS, writer, definitionUniforms);
        Set<Integer> units = new TreeSet<>(writer.unitsUsed);
        units.add(ALBEDO_UNIT);
        appendSamplers(source, units, definitionSamplers);
        appendShellVaryings(source, "in ");
        appendVaryings(source, "in ", writer.varyings);
        source.append(layout(0)).append("out vec4 fragColor;\n");
        appendDeclarations(source, writer);
        source.append("void main() {\n    vec4 color = texture(Sampler0, avsl_texCoord);\n    float emission = ").append(defaultEmission()).append(";\n");
        appendBlock(source, main);
        source.append("    color *= avsl_tint * ColorModulator;\n");
        source.append(this.isPipeline ? "#ifdef ALPHA_CUTOUT\n    if (color.a < ALPHA_CUTOUT) discard;\n#endif\n" : "    if (color.a < 0.1) discard;\n");
        if (this.lighting == Lighting.ENTITY) {
            source.append("    color.rgb = mix(avsl_overlay.rgb, color.rgb, avsl_overlay.a);\n");
        }
        source.append("    color *= mix(avsl_light, vec4(1.0), clamp(emission, 0.0, 1.0));\n");
        if (this.isPipeline && binds(FOG_BLOCK)) {
            source.append("    fragColor = apply_fog(color, avsl_sphericalDistance, avsl_cylindricalDistance, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, FogColor);\n");
        } else if (this.isPipeline) {
            source.append("    fragColor = color;\n");
        } else {
            source.append("    fragColor = linear_fog(color, avsl_fogDistance, FogStart, FogEnd, FogColor);\n");
        }
        return source.append("}\n").toString();
    }

    private void appendShellVaryings(StringBuilder source, String direction) {
        if (this.isPipeline) {
            source.append(layout(0)).append(direction).append("float avsl_sphericalDistance;\n").append(layout(1)).append(direction).append("float avsl_cylindricalDistance;\n");
        } else {
            source.append(direction).append("float avsl_fogDistance;\n");
        }
        source.append(layout(2)).append(direction).append("vec2 avsl_texCoord;\n");
        source.append(layout(3)).append(direction).append("vec4 avsl_tint;\n");
        source.append(layout(4)).append(direction).append("vec4 avsl_light;\n");
        if (this.lighting == Lighting.ENTITY) source.append(layout(5)).append(direction).append("vec4 avsl_overlay;\n");
    }

    private String layout(int location) {
        return this.isPipeline ? "layout(location = " + location + ") " : "";
    }

    private String defaultEmission() {
        return this.lighting == Lighting.NONE ? "1.0" : "0.0";
    }

    private String definition(String programName, Set<Uniform> definitionUniforms, Set<Integer> definitionSamplers) {
        JsonObject definition = new JsonObject();
        String program = this.namespace + ":" + programName;
        definition.addProperty("vertex", program);
        definition.addProperty("fragment", program);
        JsonArray samplerArray = new JsonArray();
        for (int unit : definitionSamplers) {
            JsonObject sampler = new JsonObject();
            sampler.addProperty("name", VANILLA_SAMPLER + unit);
            samplerArray.add(sampler);
        }
        definition.add("samplers", samplerArray);
        JsonArray uniformArray = new JsonArray();
        for (Uniform uniform : definitionUniforms) uniformArray.add(uniform.json());
        definition.add("uniforms", uniformArray);
        return definition.toString();
    }

    private AvelShaderInjection injection(Writer pack, String vertexMain, String fragmentMain) {
        pack.unitsUsed.add(ALBEDO_UNIT);
        boolean emits = pack.writesEmission || this.lighting == Lighting.NONE;
        String texCoord = this.packPrefix + TEXCOORD;
        String emission = this.packPrefix + EMISSION;
        String fragmentHook = "vec4 color = texture(" + PACK_SAMPLER + ALBEDO_UNIT + ", " + texCoord + ");\nfloat emission = " + defaultEmission() + ";\n{" + fragmentMain + "\n}\navel_albedo = color;\n";
        AvelShaderInjection.Builder builder = AvelShaderInjection.builder(this.namespace)
                .declarationSource(packDeclarations(pack, emits))
                .varying(texCoord, AvelVaryingType.VEC2)
                .replaceAlbedo()
                .hookSource(AvelShaderHook.VERTEX_BEFORE, "{" + vertexMain + "\n}\n" + texCoord + " = avel_uv0;\n")
                .hookSource(AvelShaderHook.FRAGMENT_BEFORE, emits ? fragmentHook + emission + " = emission;\n" : fragmentHook);
        for (Varying varying : pack.varyings) builder.varying(this.packPrefix + varying.name(), varying.packType());
        if (emits) {
            builder.hookSource(AvelShaderHook.SURFACE, "avel_surface.emission = max(avel_surface.emission, " + emission + ");\n");
        }
        return builder.build();
    }

    private String packDeclarations(Writer pack, boolean emits) {
        StringBuilder declarations = new StringBuilder();
        appendDirectives(declarations);
        for (int unit : pack.unitsUsed) {
            declarations.append("uniform sampler2D ").append(PACK_SAMPLER).append(unit).append(";\n");
        }
        if (this.isPipeline) {
            for (String block : blocks(pack.uniformsUsed)) appendUniformBlock(declarations, block, this.packPrefix);
            appendConstants(declarations, pack.uniformsUsed, this.packPrefix);
        } else {
            for (String name : pack.uniformsUsed) {
                declarations.append("uniform ").append(this.uniforms.get(name).type()).append(' ').append(this.packPrefix).append(name).append(";\n");
            }
        }
        if (emits) declarations.append("float ").append(this.packPrefix).append(EMISSION).append(";\n");
        appendDeclarations(declarations, pack);
        return declarations.toString();
    }

    private void appendDirectives(StringBuilder source) {
        for (String directive : this.module.directives) source.append(directive).append('\n');
    }

    private void appendUniforms(StringBuilder source, List<String> shellUniforms, Writer writer, Set<Uniform> definitionUniforms) {
        Set<String> names = new LinkedHashSet<>(shellUniforms);
        names.addAll(writer.uniformsUsed);
        if (this.isPipeline) {
            Set<String> blocks = new LinkedHashSet<>();
            if (binds(FOG_BLOCK)) blocks.add(FOG_BLOCK);
            blocks.addAll(blocks(names));
            for (String block : blocks) {
                if (block.equals(USER_BLOCK)) appendUniformBlock(source, block, "");
                else source.append("#include <").append(PIPELINE_INCLUDES.get(block)).append(">\n");
            }
            appendConstants(source, names, "");
            return;
        }
        for (String name : names) {
            Uniform uniform = this.uniforms.get(name);
            source.append("uniform ").append(uniform.type()).append(' ').append(name).append(";\n");
            definitionUniforms.add(uniform);
        }
    }

    private Set<String> blocks(Set<String> names) {
        Set<String> blocks = new LinkedHashSet<>();
        for (String name : names) {
            String block = this.uniforms.get(name).block();
            if (block != null) blocks.add(block);
        }
        return blocks;
    }

    private void appendUniformBlock(StringBuilder source, String block, String prefix) {
        List<Uniform> members = block.equals(USER_BLOCK) ? this.userUniforms : PIPELINE_BLOCKS.get(block);
        source.append("layout(std140) uniform ").append(prefix).append(block).append(" {\n");
        for (Uniform member : members) {
            source.append("    ").append(member.type()).append(' ').append(prefix).append(member.name()).append(";\n");
        }
        source.append("};\n");
    }

    private void appendConstants(StringBuilder source, Set<String> names, String prefix) {
        for (String name : names) {
            Uniform uniform = this.uniforms.get(name);
            if (uniform.block() == null) {
                source.append("const ").append(uniform.type()).append(' ').append(prefix).append(name).append(" = ").append(uniform.literal()).append(";\n");
            }
        }
    }

    private static void appendSamplers(StringBuilder source, Set<Integer> units, Set<Integer> definitionSamplers) {
        for (int unit : units) source.append("uniform sampler2D ").append(VANILLA_SAMPLER).append(unit).append(";\n");
        definitionSamplers.addAll(units);
    }

    private void appendVaryings(StringBuilder source, String direction, List<Varying> varyings) {
        for (int i = 0; i < varyings.size(); i++) {
            Varying varying = varyings.get(i);
            source.append(layout(FIRST_USER_VARYING_LOCATION + i)).append(varying.interpolation()).append(direction).append(varying.type()).append(' ').append(varying.name()).append(";\n");
        }
    }

    private static void appendDeclarations(StringBuilder source, Writer writer) {
        for (Declaration declaration : writer.declarationOrder) {
            source.append(declaration.guard().wrap(writer.declarations.get(declaration).strip())).append('\n');
        }
    }

    private static void appendBlock(StringBuilder source, String main) {
        source.append("    {").append(main.stripTrailing()).append("\n    }\n");
    }

    private void problem(Location location, String message) {
        problem(location.file(), location.line(), message);
    }

    private void problem(String file, int line, String message) {
        String problem = file + ":" + line + ": " + message;
        if (!this.problems.contains(problem)) this.problems.add(problem);
    }

    private static int componentCount(String type) {
        return switch (type) {
            case "mat4" -> 16;
            case "mat3" -> 9;
            case "float", "int" -> 1;
            default -> type.charAt(type.length() - 1) - '0';
        };
    }

    private static Map<String, String> attributes() {
        Map<String, String> attributes = new LinkedHashMap<>();
        attributes.put(POSITION, "vec3");
        attributes.put("Color", "vec4");
        attributes.put("UV0", "vec2");
        attributes.put("UV1", "ivec2");
        attributes.put("UV2", "ivec2");
        attributes.put("Normal", "vec3");
        return attributes;
    }

    private static Map<String, Uniform> builtInUniforms() {
        Map<String, Uniform> uniforms = new LinkedHashMap<>();
        for (Uniform uniform : List.of(new Uniform("ModelViewMat", "mat4", List.of()), new Uniform("ProjMat", "mat4", List.of()), new Uniform("TextureMat", "mat4", List.of()), new Uniform("ColorModulator", "vec4", List.of(1.0f)), new Uniform("FogStart", "float", List.of()), new Uniform("FogEnd", "float", List.of(1.0f)), new Uniform("FogColor", "vec4", List.of()), new Uniform("FogShape", "int", List.of()), new Uniform("Light0_Direction", "vec3", List.of()), new Uniform("Light1_Direction", "vec3", List.of()), new Uniform("GameTime", "float", List.of()), new Uniform("ScreenSize", "vec2", List.of(1.0f)), new Uniform("LineWidth", "float", List.of(1.0f)))) { uniforms.put(uniform.name(), uniform);
        }
//#if MC < 1.21.1
        //$$ uniforms.put("IViewRotMat", new Uniform("IViewRotMat", "mat3", List.of()));
//#endif
        return uniforms;
    }

    private static Map<String, List<Uniform>> pipelineBlocks() {
        Map<String, List<Uniform>> blocks = new LinkedHashMap<>();
        blocks.put("DynamicTransforms", members("DynamicTransforms", "mat4 ModelViewMat", "mat4 TextureMat", "vec4 ColorModulator", "vec3 ModelOffset"));
        blocks.put("Projection", members("Projection", "mat4 ProjMat"));
        blocks.put("Lighting", members("Lighting", "vec3 Light0_Direction", "vec3 Light1_Direction"));
        blocks.put("Globals", members("Globals", "ivec3 CameraBlockPos", "float GlintAlpha", "vec3 CameraOffset", "float GameTime", "vec2 ScreenSize", "int MenuBlurRadius", "int UseRgss"));
        blocks.put(FOG_BLOCK, members(FOG_BLOCK, "vec4 FogColor", "float FogEnvironmentalStart", "float FogEnvironmentalEnd", "float FogRenderDistanceStart", "float FogRenderDistanceEnd", "float FogSkyEnd", "float FogCloudsEnd"));
        return blocks;
    }

    private static List<Uniform> members(String block, String... declarations) {
        List<Uniform> members = new ArrayList<>();
        for (String declaration : declarations) {
            int space = declaration.indexOf(' ');
            String name = declaration.substring(space + 1);
            Uniform builtIn = BUILT_IN_UNIFORMS.get(name);
            members.add(new Uniform(name, declaration.substring(0, space), builtIn == null ? List.of() : builtIn.values(), block));
        }
        return members;
    }

    private record Uniform(String name, String type, List<Float> values, String block) {
        Uniform(String name, String type, List<Float> values) {
            this(name, type, values, null);
        }

        Uniform constant() {
            return new Uniform(this.name, this.type, this.values, null);
        }

        String literal() {
            int count = componentCount(this.type);
            boolean isInteger = jsonType().equals("int");
            List<String> components = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                float value = value(i, count);
                components.add(isInteger ? Integer.toString((int) value) : Float.toString(value));
            }
            return count == 1 ? components.get(0) : this.type + "(" + String.join(", ", components) + ")";
        }

        JsonObject json() {
            int count = componentCount(this.type);
            JsonObject json = new JsonObject();
            json.addProperty("name", this.name);
            json.addProperty("type", jsonType());
            json.addProperty("count", count);
            JsonArray values = new JsonArray();
            for (int i = 0; i < count; i++) values.add(value(i, count));
            json.add("values", values);
            return json;
        }

        private String jsonType() {
            if (this.type.equals("mat4")) return "matrix4x4";
            if (this.type.equals("mat3")) return "matrix3x3";
            return this.type.startsWith("int") || this.type.startsWith("ivec") ? "int" : "float";
        }

        private float value(int index, int count) {
            if (this.values.isEmpty()) {
                int size = this.type.equals("mat4") ? 4 : 3;
                boolean isMatrix = count == 16 || count == 9;
                return isMatrix && index % size == index / size ? 1.0f : 0.0f;
            }
            return this.values.size() == 1 ? this.values.get(0) : this.values.get(index);
        }
    }

    private record Varying(String qualifiers, String type, String name, AvelVaryingType packType) {
        String interpolation() {
            boolean isInteger = this.packType != null && this.packType.isInteger();
            String flat = isInteger && !this.qualifiers.contains("flat") ? "flat " : "";
            return this.qualifiers + flat;
        }
    }

    private final class Writer {
        private final boolean isPack;
        private final List<Varying> varyings;
        private final Set<String> uniformsUsed = new LinkedHashSet<>();
        private final Set<Integer> unitsUsed = new TreeSet<>();
        private final Map<Declaration, String> declarations = new HashMap<>();
        private final List<Declaration> declarationOrder = new ArrayList<>();
        private boolean writesEmission;
        private Stage stage;
        private Location location;

        Writer(boolean isPack, List<Varying> varyings) {
            this.isPack = isPack;
            this.varyings = varyings;
        }

        private Map<String, String> vertexMembers() {
            if (this.isPack) return PACK_VERTEX_MEMBERS;
            return AvslCoreCompiler.this.isPipeline ? PIPELINE_VERTEX_MEMBERS : VANILLA_VERTEX_MEMBERS;
        }

        String main(Stage stage, Body body) {
            if (body == null) return "";
            this.stage = stage;
            this.location = body.location();
            return rewrite(body.tokens(), true);
        }

        private String rewrite(List<Token> tokens, boolean isMain) {
            StringBuilder out = new StringBuilder();
            int depth = 0;
            for (int i = 0; i < tokens.size(); i++) {
                Token token = tokens.get(i);
                if (token.is("{")) depth++;
                if (token.is("}")) depth--;
                if (!token.isIdentifier() || AvslPassCompiler.isMember(tokens, i)) {
                    out.append(token.text());
                    continue;
                }
                String word = token.text();
                int member = AvslPassCompiler.memberAfter(tokens, i);
                if (member >= 0 && BUILT_IN_OBJECTS.contains(word)) {
                    out.append(builtInMember(word, tokens.get(member), isMain));
                    i = member;
                } else if (isMain && depth == 0 && this.stage == Stage.VERTEX && word.equals("out") && AvslPassCompiler.isStatementStart(tokens, i)) {
                    i = output(tokens, i, out);
                } else {
                    out.append(reference(word, isMain));
                }
            }
            return out.toString();
        }

        private String reference(String word, boolean isMain) {
            if (isMain && this.stage == Stage.FRAGMENT && word.equals(EMISSION)) {
                this.writesEmission = true;
                return word;
            }
            List<Declaration> declarations = AvslCoreCompiler.this.declared.get(word);
            if (declarations != null) {
                for (Declaration declaration : declarations) include(declaration);
                return renamed(word);
            }
            if (AvslCoreCompiler.this.uniforms.containsKey(word)) {
                this.uniformsUsed.add(word);
                return renamed(word);
            }
            Integer unit = AvslCoreCompiler.this.samplers.get(word);
            if (unit != null) {
                this.unitsUsed.add(unit);
                return (this.isPack ? PACK_SAMPLER : VANILLA_SAMPLER) + unit;
            }
            for (Varying varying : this.varyings) {
                if (varying.name().equals(word)) return renamed(word);
            }
            return word;
        }

        private String renamed(String word) {
            return this.isPack ? AvslCoreCompiler.this.packPrefix + word : word;
        }

        private void include(Declaration declaration) {
            if (this.declarations.containsKey(declaration)) return;
            this.declarations.put(declaration, "");
            Location previous = this.location;
            this.location = declaration.location();
            this.declarations.put(declaration, rewrite(declaration.tokens(), false));
            this.declarationOrder.add(declaration);
            this.location = previous;
        }

        private String builtInMember(String object, Token member, boolean isMain) {
            String name = member.text();
            String mapped = null;
            if (isMain && object.equals("vertex") && this.stage == Stage.VERTEX) mapped = vertexMembers().get(name);
            if (isMain && object.equals("fragment") && this.stage == Stage.FRAGMENT) {
                mapped = FRAGMENT_MEMBERS.get(name);
            }
            if (mapped != null) return mapped;
            if (object.equals("avel")) {
                problem(member.line(), "the Avel library belongs to shader packs, so core shaders can't call avel." + name);
            } else {
                problem(member.line(), object + "." + name + " is not available here; core shaders have vertex.position, color, uv0, uv2, normal and id in the vertex block and fragment.coord and front in the fragment block");
            }
            return object + "." + name;
        }

        private int output(List<Token> tokens, int start, StringBuilder out) {
            int end = start + 1;
            int nameIndex = -1;
            boolean isArray = false;
            while (end < tokens.size() && !tokens.get(end).is("=") && !tokens.get(end).is(";")) {
                if (tokens.get(end).isIdentifier()) nameIndex = end;
                if (tokens.get(end).is("[")) isArray = true;
                end++;
            }
            if (nameIndex < 0 || end == tokens.size() || isArray) {
                problem(tokens.get(start).line(), "out needs a type and a name, like out vec2 uv = ...;");
                return end;
            }
            List<String> words = new ArrayList<>();
            for (int i = start + 1; i < nameIndex; i++) {
                if (tokens.get(i).isIdentifier()) words.add(tokens.get(i).text());
            }
            String name = tokens.get(nameIndex).text();
            if (words.isEmpty() || !VARYING_QUALIFIERS.containsAll(words.subList(0, words.size() - 1))) {
                problem(tokens.get(start).line(), "out " + name + " needs a type, optionally after flat, smooth or noperspective");
                return end;
            }
            String type = words.get(words.size() - 1);
            AvelVaryingType packType = Arrays.stream(AvelVaryingType.values()).filter(candidate -> candidate.glslName().equals(type)).findFirst().orElse(null);
            if (packType == null) {
                problem(tokens.get(start).line(), "out " + name + " is " + type + "; core shader outputs are float, int or uint scalars and vectors");
            }
            String qualifiers = String.join(" ", words.subList(0, words.size() - 1));
            this.varyings.add(new Varying(qualifiers.isEmpty() ? "" : qualifiers + " ", type, name, packType));
            if (tokens.get(end).is(";")) return end;
            out.append(renamed(name)).append(' ');
            return end - 1;
        }

        private void problem(int line, String message) {
            AvslCoreCompiler.this.problem(this.location.file(), line, message);
        }
    }
}
