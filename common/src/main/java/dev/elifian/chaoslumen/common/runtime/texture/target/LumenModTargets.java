package dev.elifian.chaoslumen.common.runtime.texture.target;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuSampler;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat;
import dev.elifian.chaoslumen.common.api.pass.LumenModPass;
import dev.elifian.chaoslumen.common.api.pass.LumenModTarget;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class LumenModTargets {
    private static final Map<String, LumenModTarget> SPECS = new ConcurrentHashMap<>();
    private static final float[] BLACK = {0.0f, 0.0f, 0.0f, 0.0f};

    private final ChaosGpuExecutor executor;
    private final LumenFramebuffers framebuffers;
    private final Map<String, Allocated> allocated = new HashMap<>();

    LumenModTargets(ChaosGpuExecutor executor, LumenFramebuffers framebuffers) {
        this.executor = executor;
        this.framebuffers = framebuffers;
    }

    public static void declare(LumenModPass pass) {
        for (LumenModTarget target : pass.targets()) {
            SPECS.put(target.name(), target);
        }
    }

    public static boolean isDeclared(String name) {
        return SPECS.containsKey(name);
    }

    ChaosGpuTexture texture(String name, int screenWidth, int screenHeight) {
        LumenModTarget spec = SPECS.get(name);
        Allocated current = this.allocated.get(name);
        if (current != null && current.spec().equals(spec)) {
            return current.texture();
        }
        if (current != null) {
            current.texture().close();
        }
        int width = Math.max(1, Math.round(screenWidth * spec.scale()));
        int height = Math.max(1, Math.round(screenHeight * spec.scale()));
        ChaosGpuTexture texture = this.executor.createTexture2D("lumen mod target " + name, format(spec.format()),
                width, height, 1);
        this.executor.setSampler(texture, spec.linear() ? ChaosGpuSampler.LINEAR_CLAMP : ChaosGpuSampler.NEAREST_CLAMP);
        this.framebuffers.clearColor(texture, BLACK);
        this.allocated.put(name, new Allocated(spec, texture));
        return texture;
    }

    void closeAll() {
        for (Allocated target : this.allocated.values()) {
            target.texture().close();
        }
        this.allocated.clear();
    }

    private static ChaosGpuTextureFormat format(LumenModTarget.Format format) {
        return switch (format) {
            case RGBA8 -> ChaosGpuTextureFormat.RGBA8;
            case RGBA16F -> ChaosGpuTextureFormat.RGBA16F;
            case RGBA32F -> ChaosGpuTextureFormat.RGBA32F;
            case R16F -> ChaosGpuTextureFormat.R16F;
            case R32F -> ChaosGpuTextureFormat.R32F;
            case RG16F -> ChaosGpuTextureFormat.RG16F;
        };
    }

    private record Allocated(LumenModTarget spec, ChaosGpuTexture texture) {
    }
}
