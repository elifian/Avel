//#file-if MC < 26.3
package dev.elifian.avel.common.world.hook;

import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.avsl.compile.AvslCoreCompiler;
import dev.elifian.avel.common.avsl.compile.AvslCoreShader;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.avel.common.runtime.coreshader.AvelCoreShaderRenderType;
import dev.elifian.avel.common.runtime.coreshader.AvelCoreUniformValues;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceProvider;

public final class AvelCoreShaderHooks {
    private static final String CORE_FOLDER = "shaders/core/";
    private static final String DEFINITION_EXTENSION = ".json";
    private static final String AVSL_EXTENSION = ".avsl";
    private static final Map<ResourceLocation, GeneratedProgram> GENERATED_PROGRAMS = new ConcurrentHashMap<>();

    private AvelCoreShaderHooks() {
    }

    public static AvslCoreShader compile(ResourceProvider provider, ResourceLocation definition, VertexFormat format) throws IOException {
        String definitionPath = definition.getPath();
        if (!definitionPath.startsWith(CORE_FOLDER) || !definitionPath.endsWith(DEFINITION_EXTENSION) || provider.getResource(definition).isPresent()) {
            return null;
        }
        String name = definitionPath.substring(CORE_FOLDER.length(), definitionPath.length() - DEFINITION_EXTENSION.length());
        ResourceLocation avslLocation = definition.withPath(CORE_FOLDER + name + AVSL_EXTENSION);
        Optional<Resource> avsl = provider.getResource(avslLocation);
        if (avsl.isEmpty()) return null;
        List<String> problems = new ArrayList<>();
        AvslCoreShader shader = AvslCoreCompiler.compile(definition.getNamespace() + ":" + name, avslLocation.getPath(), path -> read(provider, definition.withPath(path)), format.getElementAttributeNames(), problems);
        if (shader == null) {
            Avel.LOGGER.error("Core shader {} has problems:\n{}", avslLocation, String.join("\n", problems));
            throw new IOException("Core shader " + avslLocation + " has problems: " + String.join("; ", problems));
        }
        PackResources source = avsl.get().source();
        GENERATED_PROGRAMS.put(definition.withPath(CORE_FOLDER + shader.programName() + ".vsh"), new GeneratedProgram(source, shader.vertexSource()));
        GENERATED_PROGRAMS.put(definition.withPath(CORE_FOLDER + shader.programName() + ".fsh"), new GeneratedProgram(source, shader.fragmentSource()));
        return shader;
    }

    public static Resource generatedProgram(ResourceLocation location) {
        GeneratedProgram program = GENERATED_PROGRAMS.get(location);
        return program == null ? null : new Resource(program.source(), program::open);
    }

    public static void reload() {
        AvelCoreShaderRenderType.reload();
        AvelRuntimeManager.get().coreShaders().reload();
    }

    public static void applyUniforms(ShaderInstance shader, AvslCoreShader coreShader) {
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

    private static String read(ResourceProvider provider, ResourceLocation location) throws IOException {
        Optional<Resource> resource = provider.getResource(location);
        if (resource.isEmpty()) return null;
        try (InputStream stream = resource.get().open()) {
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private record GeneratedProgram(PackResources source, String text) {
        InputStream open() {
            return new ByteArrayInputStream(this.text.getBytes(StandardCharsets.UTF_8));
        }
    }
}
