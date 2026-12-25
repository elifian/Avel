package dev.elifian.avel.common.runtime.coreshader;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.api.shader.AvelProgramFamily;
import dev.elifian.avel.common.runtime.uniform.AvelExpression;
import dev.elifian.avel.common.shader.check.AvelShaderSession;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Attribute;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.CoreShader;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Dimension;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Layer;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Material;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Menu;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Option;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Pass;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Resource;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.ResourceKind;
import dev.elifian.avel.common.shader.ir.AvelShaderModule;
import dev.elifian.avel.common.shader.reflect.AvelShaderBufferLayout;
import dev.elifian.avel.common.shader.reflect.AvelShaderLayout;
import dev.elifian.avel.common.shader.syntax.AvelShaderLocation;
import dev.elifian.avel.common.shader.syntax.AvelShaderProblem;
import dev.elifian.avel.common.shader.type.AvelShaderType;
import dev.elifian.avel.common.shader.type.AvelShaderType.Numeric;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceProvider;

/**
 * Loads core shaders written in AvelSL: {@code shaders/core/<path>.avsl} of a namespace replaces the vanilla shader
 * {@code <namespace>:<path>}. A core shader holds uniforms, unit textures, functions and one {@code shader} block; it
 * implicitly imports the host uniforms of the game version and the textures {@code gtexture}, {@code overlay} and
 * {@code lightmap}. Programs are cached by id until {@link #reload()}; a broken file is logged once and stays vanilla.
 */
public final class AvelCorePrograms {
    public static final String CORE_FOLDER = "shaders/core/";
    public static final String EXTENSION = ".avsl";
    static final String PRELUDE = "@avel/core.avsl";
    private static final int UNIT_COUNT = 12;
    private static final Set<String> UNIFORM_TYPES = Set.of("float", "vec2", "vec3", "vec4", "int", "ivec2", "ivec3");
    private static final String PACK_ONLY = " belongs to shader packs; a core shader holds uniforms, unit textures, functions and one shader block";
    private static final Map<String, Optional<AvelCoreProgram>> PROGRAMS = new ConcurrentHashMap<>();

    /** Reads a file of the shader's namespace by path ({@code shaders/core/glow.avsl}); returns null for a missing file. */
    public interface Files {
        String read(String path);
    }

    private AvelCorePrograms() {
    }

    /** Returns the core shader {@code id} ({@code namespace:path}), or null when the namespace has no valid AvelSL file for it. */
    public static AvelCoreProgram program(String id, Files files) {
        return PROGRAMS.computeIfAbsent(id, key -> load(key, files)).orElse(null);
    }

    /** Reads files of {@code provider} in the namespace of {@code sample}. */
    public static Files files(ResourceProvider provider, ResourceLocation sample) {
        return path -> {
            try (InputStream stream = provider.open(sample.withPath(path))) {
                return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            } catch (FileNotFoundException missing) {
                return null;
            } catch (IOException exception) {
                throw new UncheckedIOException(exception);
            }
        };
    }

    public static void reload() {
        PROGRAMS.clear();
    }

    public static String file(String id) {
        return CORE_FOLDER + id.substring(id.indexOf(':') + 1) + EXTENSION;
    }

    private static Optional<AvelCoreProgram> load(String id, Files files) {
        String file = file(id);
        if (files.read(file) == null) return Optional.empty();
        List<String> problems = new ArrayList<>();
        AvelCoreProgram program = compile(id, files, AvelCoreProgram.Host.current(), problems);
        if (program == null) Avel.LOGGER.error("Core shader {} has problems:\n{}", file, String.join("\n", problems));
        return Optional.ofNullable(program);
    }

    /** Checks and builds core shader {@code id} for {@code host}; returns null after adding at least one line to {@code problems}. */
    static AvelCoreProgram compile(String id, Files files, AvelCoreProgram.Host host, List<String> problems) {
        String root = file(id);
        String prelude = host.prelude();
        AvelShaderSession.Result checked;
        try {
            checked = new AvelShaderSession(path -> path.equals(PRELUDE) ? prelude : files.read(path), List.of(new AvelShaderSession.ImplicitImport(PRELUDE, null))).check(root);
        } catch (UncheckedIOException exception) {
            problems.add(root + ": " + exception.getCause());
            return null;
        }
        for (AvelShaderProblem problem : checked.problems()) problems.add(problem.toString());
        if (!checked.isClean()) return null;
        List<AvelShaderModule> modules = List.copyOf(checked.modules().values());
        CoreShader shader = null;
        List<Resource> declared = new ArrayList<>();
        for (AvelShaderModule module : modules) {
            if (module.name().equals(PRELUDE)) continue;
            rejectPackItems(module, problems);
            if (module.name().equals(root) && module.shaders().size() == 1) shader = module.shaders().get(0);
            else if (module.name().equals(root)) problems.add(root + ": a core shader file holds exactly one shader { vertex { ... } fragment { ... } } block");
            for (CoreShader imported : module.name().equals(root) ? List.<CoreShader>of() : module.shaders()) problems.add(problem(imported.location(), "only the core shader file itself holds a shader block"));
            for (Resource resource : module.resources()) {
                if (checkResource(resource, host, problems) && resource.kind() == ResourceKind.UNIFORM) declared.add(resource);
            }
        }
        if (shader == null) return null;
        AvelCoreProgram.Lighting lighting = AvelCoreProgram.Lighting.ENTITY;
        AvelProgramFamily family = AvelProgramFamily.ENTITIES;
        for (Attribute attribute : shader.attributes()) {
            String value = attribute.arguments().isEmpty() ? "" : attribute.arguments().get(0).toUpperCase(Locale.ROOT);
            switch (attribute.name()) {
                case "lighting" -> lighting = constant(AvelCoreProgram.Lighting.class, value, attribute, problems, AvelCoreProgram.Lighting.ENTITY);
                case "family" -> family = constant(AvelProgramFamily.class, value, attribute, problems, AvelProgramFamily.ENTITIES);
                default -> problems.add(problem(attribute.location(), "core shaders take lighting(entity | lightmap | none) and family(...), not " + attribute.name()));
            }
        }
        List<AvelCoreProgram.Uniform> uniforms = uniforms(declared, problems);
        if (!problems.isEmpty()) return null;
        AvelShaderBufferLayout layout = AvelShaderLayout.STD140.layout(uniforms.stream().map(uniform -> new AvelShaderType.Field(uniform.name(), uniform.type())).toList());
        AvelCoreProgram program = new AvelCoreProgram(id, host, modules, shader.entries(), lighting, family, uniforms, Math.max(16, layout.size()));
        try {
            program.shell(AvelCoreProgram.ALL_ATTRIBUTES, AvelCoreProgram.ALL_BINDINGS);
            program.pack(AvelCoreProgram.ALL_BINDINGS);
        } catch (RuntimeException exception) {
            problems.add(root + ": " + exception.getMessage());
            return null;
        }
        return program;
    }

    private static void rejectPackItems(AvelShaderModule module, List<String> problems) {
        for (Option option : module.options()) problems.add(problem(option.location(), "option " + option.id().name() + PACK_ONLY));
        for (Dimension declared : module.dimensions()) problems.add(problem(declared.location(), "dimension " + declared.id().name() + PACK_ONLY));
        for (Material material : module.materials()) problems.add(problem(material.location(), material.kind().name().toLowerCase(Locale.ROOT) + " " + material.id().name() + PACK_ONLY));
        for (Pass pass : module.passes()) problems.add(problem(pass.location(), "pass " + pass.name() + PACK_ONLY));
        for (Layer layer : module.layers()) problems.add(problem(layer.location(), "layer " + layer.name() + PACK_ONLY));
        for (Attribute setting : module.settings()) problems.add(problem(setting.location(), "setting " + setting.name() + PACK_ONLY));
        if (!module.menu().equals(Menu.EMPTY)) problems.add(problem(new AvelShaderLocation(module.name(), 1), "the menu" + PACK_ONLY));
    }

    /* Vanilla binds samplers by unit and uniforms by name, so a texture names its unit and a uniform must not shadow a shell name. */
    private static boolean checkResource(Resource resource, AvelCoreProgram.Host host, List<String> problems) {
        String name = resource.id().name();
        if (resource.kind() == ResourceKind.TEXTURE && isUnit(resource.source())) return true;
        if (resource.kind() == ResourceKind.TEXTURE) {
            problems.add(problem(resource.location(), "texture " + name + " binds a vanilla sampler unit, like texture " + name + " = 3; paths" + PACK_ONLY));
            return false;
        }
        if (resource.kind() != ResourceKind.UNIFORM) {
            problems.add(problem(resource.location(), resource.kind().name().toLowerCase(Locale.ROOT).replace('_', ' ') + " " + name + PACK_ONLY));
            return false;
        }
        if (!(resource.type() instanceof Numeric numeric) || !UNIFORM_TYPES.contains(numeric.toString())) {
            problems.add(problem(resource.location(), "uniform " + name + " is " + resource.type() + "; core shader uniforms are float, vec2, vec3, vec4, int, ivec2 or ivec3"));
            return false;
        }
        boolean isHostName = host.uniforms().stream().anyMatch(uniform -> uniform.name().equals(name));
        if (isHostName || AvelCoreProgram.SHELL_NAMES.contains(name) || name.matches("Sampler\\d+")) {
            problems.add(problem(resource.location(), "uniform " + name + " takes a name of the vanilla shader; rename it"));
            return false;
        }
        return true;
    }

    private static boolean isUnit(String source) {
        if (source == null || !source.matches("\\d{1,2}")) return false;
        return Integer.parseInt(source) < UNIT_COUNT;
    }

    /* A uniform default is a CPU expression and may read the defaults of uniforms declared before it. */
    private static List<AvelCoreProgram.Uniform> uniforms(List<Resource> declared, List<String> problems) {
        List<AvelCoreProgram.Uniform> uniforms = new ArrayList<>(declared.size());
        Map<String, float[]> values = new HashMap<>();
        Set<String> names = new HashSet<>();
        for (Resource resource : declared) {
            String name = resource.id().name();
            Numeric type = (Numeric) resource.type();
            if (!names.add(name)) {
                problems.add(problem(resource.location(), "uniform " + name + " is declared by two modules of this core shader"));
                continue;
            }
            float[] defaults = new float[type.componentCount()];
            if (resource.source() != null && !resource.source().isBlank()) {
                try {
                    float[] value = AvelExpression.parse(resource.source()).evaluate(values::get, 0.0f);
                    if (value.length == 1) Arrays.fill(defaults, value[0]);
                    else if (value.length == defaults.length) defaults = value.clone();
                    else problems.add(problem(resource.location(), "uniform " + name + " is " + type + ", its default has " + value.length + " components"));
                } catch (RuntimeException exception) {
                    problems.add(problem(resource.location(), "uniform " + name + ": " + exception.getMessage()));
                }
            }
            values.put(name, defaults);
            uniforms.add(new AvelCoreProgram.Uniform(name, type, 0, defaults));
        }
        AvelShaderBufferLayout layout = AvelShaderLayout.STD140.layout(uniforms.stream().map(uniform -> new AvelShaderType.Field(uniform.name(), uniform.type())).toList());
        List<AvelCoreProgram.Uniform> placed = new ArrayList<>(uniforms.size());
        for (int i = 0; i < uniforms.size(); i++) {
            AvelCoreProgram.Uniform uniform = uniforms.get(i);
            placed.add(new AvelCoreProgram.Uniform(uniform.name(), uniform.type(), layout.members().get(i).offset(), uniform.defaults()));
        }
        return List.copyOf(placed);
    }

    private static <E extends Enum<E>> E constant(Class<E> type, String value, Attribute attribute, List<String> problems, E fallback) {
        for (E constant : type.getEnumConstants()) {
            if (constant.name().equals(value)) return constant;
        }
        List<String> names = Arrays.stream(type.getEnumConstants()).map(constant -> constant.name().toLowerCase(Locale.ROOT)).toList();
        problems.add(problem(attribute.location(), attribute.name() + " is one of " + String.join(", ", names) + ", got " + value.toLowerCase(Locale.ROOT)));
        return fallback;
    }

    private static String problem(AvelShaderLocation location, String message) {
        return new AvelShaderProblem(location, message).toString();
    }
}
