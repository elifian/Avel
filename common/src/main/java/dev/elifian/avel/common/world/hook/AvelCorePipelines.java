//#file-if MC >= 26.3
package dev.elifian.avel.common.world.hook;

import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import com.mojang.renderpearl.api.vertex.VertexFormatElement;
import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.avsl.compile.AvslCoreCompiler;
import dev.elifian.avel.common.avsl.compile.AvslCoreShader;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

public final class AvelCorePipelines {
    private static final String SHADER_FOLDER = "shaders/";
    private static final String AVSL_EXTENSION = ".avsl";
    private static final Map<Key, Optional<AvslCoreShader>> SHADERS = new ConcurrentHashMap<>();
    private static volatile ResourceManager resources;

    private AvelCorePipelines() {
    }

    public static void reload(ResourceManager manager) {
        resources = manager;
        SHADERS.clear();
        AvelRuntimeManager.get().coreShaders().reload();
    }

    public static String source(RenderPipeline pipeline, Identifier id, ShaderType type) {
        AvslCoreShader shader = SHADERS.computeIfAbsent(key(pipeline, id), AvelCorePipelines::compile).orElse(null);
        if (shader == null) return null;
        return type == ShaderType.VERTEX ? shader.vertexSource() : shader.fragmentSource();
    }

    public static AvslCoreShader shader(RenderPipeline pipeline) {
        Identifier vertexShader = pipeline.getShaders().get(ShaderType.VERTEX);
        if (vertexShader == null) return null;
        Optional<AvslCoreShader> shader = SHADERS.get(key(pipeline, vertexShader));
        return shader == null ? null : shader.orElse(null);
    }

    private static Key key(RenderPipeline pipeline, Identifier id) {
        List<String> attributes = new ArrayList<>();
        for (VertexFormat format : pipeline.getVertexFormatBindings()) {
            if (format == null) continue;
            for (VertexFormatElement element : format.getElements()) attributes.add(element.name());
        }
        Set<String> bindings = BindGroupLayout.flattenUniforms(pipeline.getBindGroupLayouts()).stream().map(BindGroupLayout.UniformDescription::name).collect(Collectors.toUnmodifiableSet());
        return new Key(id, List.copyOf(attributes), bindings);
    }

    private static Optional<AvslCoreShader> compile(Key key) {
        ResourceManager manager = resources;
        Identifier file = key.id().withPath(SHADER_FOLDER + key.id().getPath() + AVSL_EXTENSION);
        if (manager == null || manager.getResource(file).isEmpty()) return Optional.empty();
        List<String> problems = new ArrayList<>();
        try {
            AvslCoreShader shader = AvslCoreCompiler.compilePipeline(key.id().toString(), file.getPath(), path -> read(manager, file.withPath(path)), key.attributes(), key.bindings(), problems);
            if (shader != null) return Optional.of(shader);
        } catch (IOException exception) {
            problems.add(exception.toString());
        }
        Avel.LOGGER.error("Core shader {} has problems:\n{}", file, String.join("\n", problems));
        return Optional.empty();
    }

    private static String read(ResourceManager manager, Identifier location) throws IOException {
        Optional<Resource> resource = manager.getResource(location);
        return resource.isEmpty() ? null : resource.get().readAllAsString();
    }

    private record Key(Identifier id, List<String> attributes, Set<String> bindings) {
    }
}
