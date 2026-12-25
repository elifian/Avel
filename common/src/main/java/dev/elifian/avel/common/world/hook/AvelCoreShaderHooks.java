//#file-if MC < 26.3
package dev.elifian.avel.common.world.hook;

import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.avel.common.runtime.coreshader.AvelCoreProgram;
import dev.elifian.avel.common.runtime.coreshader.AvelCorePrograms;
import dev.elifian.avel.common.runtime.coreshader.AvelCoreShaderRenderType;
import dev.elifian.avel.common.runtime.coreshader.AvelCoreUniformValues;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceProvider;

public final class AvelCoreShaderHooks {
    private static final String CORE_FOLDER = "shaders/core/";
    private static final String DEFINITION_EXTENSION = ".json";
    private static final Map<ResourceLocation, GeneratedProgram> GENERATED_PROGRAMS = new ConcurrentHashMap<>();

    private AvelCoreShaderHooks() {
    }

    /** Returns the core shader of {@code definition} with the vanilla shader definition JSON for {@code format}, or null when no AvelSL file replaces it. */
    public static Compiled compile(ResourceProvider provider, ResourceLocation definition, VertexFormat format) throws IOException {
        String definitionPath = definition.getPath();
        if (!definitionPath.startsWith(CORE_FOLDER) || !definitionPath.endsWith(DEFINITION_EXTENSION) || provider.getResource(definition).isPresent()) {
            return null;
        }
        String name = definitionPath.substring(CORE_FOLDER.length(), definitionPath.length() - DEFINITION_EXTENSION.length());
        String id = definition.getNamespace() + ":" + name;
        Optional<Resource> avsl = provider.getResource(definition.withPath(AvelCorePrograms.file(id)));
        if (avsl.isEmpty()) return null;
        AvelCoreProgram program = AvelCorePrograms.program(id, AvelCorePrograms.files(provider, definition));
        if (program == null) throw new IOException("Core shader " + id + " has problems, see the log");
        AvelCoreProgram.Shell shell = program.shell(format.getElementAttributeNames(), Set.of());
        PackResources source = avsl.get().source();
        GENERATED_PROGRAMS.put(definition.withPath(CORE_FOLDER + shell.programName() + ".vsh"), new GeneratedProgram(source, shell.vertex()));
        GENERATED_PROGRAMS.put(definition.withPath(CORE_FOLDER + shell.programName() + ".fsh"), new GeneratedProgram(source, shell.fragment()));
        return new Compiled(program, shell.definition());
    }

    public static Resource generatedProgram(ResourceLocation location) {
        GeneratedProgram program = GENERATED_PROGRAMS.get(location);
        return program == null ? null : new Resource(program.source(), program::open);
    }

    public static void reload() {
        AvelCorePrograms.reload();
        AvelCoreShaderRenderType.reload();
        AvelRuntimeManager.get().coreShaders().reload();
    }

    public static void applyUniforms(ShaderInstance shader, AvelCoreProgram coreShader) {
        AvelCoreUniformValues values = AvelRuntimeManager.get().coreShaders().existing(coreShader.id());
        if (values == null) return;
        for (Map.Entry<String, float[]> value : values.floatValues().entrySet()) {
            Uniform uniform = shader.getUniform(value.getKey());
            if (uniform != null) uniform.set(value.getValue());
        }
        for (Map.Entry<String, int[]> value : values.intValues().entrySet()) {
            Uniform uniform = shader.getUniform(value.getKey());
            if (uniform != null) setInts(uniform, value.getValue());
        }
    }

    private static void setInts(Uniform uniform, int[] values) {
        int[] padded = Arrays.copyOf(values, 4);
        uniform.setSafe(padded[0], padded[1], padded[2], padded[3]);
    }

    public record Compiled(AvelCoreProgram program, String definition) {
    }

    private record GeneratedProgram(PackResources source, String text) {
        InputStream open() {
            return new ByteArrayInputStream(this.text.getBytes(StandardCharsets.UTF_8));
        }
    }
}
