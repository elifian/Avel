package dev.elifian.chaoslumen.common.runtime.shadercache;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuFeature;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipelineDescriptor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuProgramBinary;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuProgramCache;
import dev.elifian.chaoslumen.common.ChaosLumen;
import java.io.IOException;
import java.nio.file.Path;

public final class LumenShaderCache implements ChaosGpuProgramCache {
    private static final long CAPACITY_BYTES = 512L * 1024 * 1024;
    private static final long EVICTION_TARGET_BYTES = 384L * 1024 * 1024;

    private final LumenShaderCacheStore store;
    private final String device;
    private boolean isWriteFailureReported;

    private LumenShaderCache(Path directory, String device) {
        this.store = new LumenShaderCacheStore(directory, CAPACITY_BYTES, EVICTION_TARGET_BYTES);
        this.device = device;
    }

    public static LumenShaderCache open(ChaosGpuExecutor executor, Path gameDirectory) {
        if (!executor.supports(ChaosGpuFeature.PROGRAM_BINARY)) {
            return null;
        }
        String device = executor.renderer() + '\n' + executor.version();
        return new LumenShaderCache(gameDirectory.resolve("chaoslumen").resolve("shadercache"), device);
    }

    @Override
    public String keyOf(ChaosGpuPipelineDescriptor descriptor) {
        return LumenShaderCacheKey.of(descriptor, this.device);
    }

    @Override
    public ChaosGpuProgramBinary load(String key) {
        return this.store.read(key);
    }

    @Override
    public void store(String key, ChaosGpuProgramBinary binary) {
        try {
            this.store.write(key, binary);
        } catch (IOException exception) {
            if (!this.isWriteFailureReported) {
                this.isWriteFailureReported = true;
                ChaosLumen.LOGGER.warn("Could not write the shader cache", exception);
            }
        }
    }

    @Override
    public void discard(String key) {
        this.store.delete(key);
    }
}
