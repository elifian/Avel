//#file-if MC >= 26.3
package dev.elifian.avel.common.runtime.coreshader;

import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import com.mojang.renderpearl.api.vertex.VertexFormatElement;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;

/** Finds the AvelSL core shader of a render pipeline and builds its program for the vertex format and bindings the pipeline declares. */
public final class AvelCorePipelineShaders {
    private static final String CORE_FOLDER = "core/";
    private static volatile ResourceManager resources;

    private AvelCorePipelineShaders() {
    }

    public static void reload(ResourceManager manager) {
        resources = manager;
        AvelCorePrograms.reload();
        AvelRuntimeManager.get().coreShaders().reload();
    }

    /** Returns the GLSL of {@code id} for {@code pipeline}, or null when no AvelSL file replaces it. */
    public static String source(RenderPipeline pipeline, Identifier id, ShaderType type) {
        AvelCoreProgram program = program(id);
        if (program == null) return null;
        AvelCoreProgram.Shell shell = program.shell(attributes(pipeline), bindings(pipeline));
        return type == ShaderType.VERTEX ? shell.vertex() : shell.fragment();
    }

    public static AvelCoreProgram program(RenderPipeline pipeline) {
        Identifier vertexShader = pipeline.getShaders().get(ShaderType.VERTEX);
        return vertexShader == null ? null : program(vertexShader);
    }

    /** Names of the uniform blocks and samplers {@code pipeline} binds. */
    public static Set<String> bindings(RenderPipeline pipeline) {
        return BindGroupLayout.flattenUniforms(pipeline.getBindGroupLayouts()).stream().map(BindGroupLayout.UniformDescription::name).collect(Collectors.toUnmodifiableSet());
    }

    private static AvelCoreProgram program(Identifier shader) {
        ResourceManager manager = resources;
        if (manager == null || !shader.getPath().startsWith(CORE_FOLDER)) return null;
        Identifier id = shader.withPath(shader.getPath().substring(CORE_FOLDER.length()));
        return AvelCorePrograms.program(id.toString(), AvelCorePrograms.files(manager, id));
    }

    private static List<String> attributes(RenderPipeline pipeline) {
        List<String> attributes = new ArrayList<>();
        for (VertexFormat format : pipeline.getVertexFormatBindings()) {
            if (format == null) continue;
            for (VertexFormatElement element : format.getElements()) attributes.add(element.name());
        }
        return attributes;
    }
}
