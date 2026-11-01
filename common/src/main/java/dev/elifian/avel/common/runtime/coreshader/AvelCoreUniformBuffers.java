//#file-if MC >= 26.3
package dev.elifian.avel.common.runtime.coreshader;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import net.minecraft.client.renderer.DynamicGpuDataStorage;
import net.minecraft.client.renderer.DynamicGpuDataStorageMapped;
import net.minecraft.resources.Identifier;

public final class AvelCoreUniformBuffers {
    public static final String USER_BLOCK = "AvslUniforms";
    private static final String CORE_FOLDER = "core/";
    private static final int INITIAL_CAPACITY = 4;
    private static final Map<AvelCoreUniformValues, Storage> STORAGES = new IdentityHashMap<>();
    private static final Map<RenderPipeline, Optional<AvelCoreUniformValues>> PIPELINES = new WeakHashMap<>();
    private static final List<DynamicGpuDataStorageMapped<Snapshot>> RETIRED = new ArrayList<>();

    private AvelCoreUniformBuffers() {
    }

    public static GpuBufferSlice slice(AvelCoreUniformValues values) {
        int size = values.size();
        Storage storage = STORAGES.get(values);
        if (storage == null || storage.size() != size) {
            if (storage != null) RETIRED.add(storage.buffer());
            storage = new Storage(new DynamicGpuDataStorageMapped<>("Avel core uniforms " + values.shader(), size, GpuBuffer.USAGE_UNIFORM, INITIAL_CAPACITY), size);
            STORAGES.put(values, storage);
        }
        return storage.buffer().writeData(new Snapshot(values, values.version()));
    }

    public static void bind(RenderPass pass, RenderPipeline pipeline) {
        AvelCoreUniformValues values = PIPELINES.computeIfAbsent(pipeline, AvelCoreUniformBuffers::pipelineUniforms).orElse(null);
        if (values != null) pass.setUniform(USER_BLOCK, slice(values));
    }

    public static void endFrame() {
        for (Storage storage : STORAGES.values()) storage.buffer().endFrame();
        for (DynamicGpuDataStorageMapped<Snapshot> buffer : RETIRED) buffer.close();
        RETIRED.clear();
    }

    private static Optional<AvelCoreUniformValues> pipelineUniforms(RenderPipeline pipeline) {
        Identifier vertexShader = pipeline.getShaders().get(ShaderType.VERTEX);
        if (vertexShader == null || !vertexShader.getPath().startsWith(CORE_FOLDER)) return Optional.empty();
        boolean declaresBlock = BindGroupLayout.flattenUniforms(pipeline.getBindGroupLayouts()).stream().anyMatch(uniform -> uniform.name().equals(USER_BLOCK));
        if (!declaresBlock) return Optional.empty();
        Identifier shader = vertexShader.withPath(vertexShader.getPath().substring(CORE_FOLDER.length()));
        return Optional.of(AvelRuntimeManager.get().coreShaders().uniforms(shader));
    }

    private record Storage(DynamicGpuDataStorageMapped<Snapshot> buffer, int size) {
    }

    private record Snapshot(AvelCoreUniformValues values, long version) implements DynamicGpuDataStorage.DynamicGpuData {
        @Override
        public void write(ByteBuffer buffer) {
            this.values.write(buffer);
        }
    }
}
