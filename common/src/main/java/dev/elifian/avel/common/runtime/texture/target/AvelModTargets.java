package dev.elifian.avel.common.runtime.texture.target;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuSampler;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat;
import dev.elifian.avel.common.api.pass.AvelModPass;
import dev.elifian.avel.common.api.pass.AvelModTarget;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class AvelModTargets {
    private static final Map<String, AvelModTarget> SPECS = new ConcurrentHashMap<>();
    private static final float[] BLACK = {0.0f, 0.0f, 0.0f, 0.0f};

    private final ChaosGpuExecutor executor;
    private final AvelFramebuffers framebuffers;
    private final Map<String, Allocated> allocated = new HashMap<>();

    AvelModTargets(ChaosGpuExecutor executor, AvelFramebuffers framebuffers) {
        this.executor = executor;
        this.framebuffers = framebuffers;
    }

    public static void declare(AvelModPass pass) {
        for (AvelModTarget target : pass.targets()) {
            SPECS.put(target.name(), target);
        }
    }

    public static boolean isDeclared(String name) {
        return SPECS.containsKey(name);
    }

    ChaosGpuTexture texture(String name, int screenWidth, int screenHeight) {
        AvelModTarget spec = SPECS.get(name);
        Allocated current = this.allocated.get(name);
        if (current != null && current.spec().equals(spec)) {
            return current.texture();
        }
        if (current != null) {
            current.texture().close();
        }
        int width = Math.max(1, Math.round(screenWidth * spec.scale()));
        int height = Math.max(1, Math.round(screenHeight * spec.scale()));
        ChaosGpuTexture texture = this.executor.createTexture2D("avel mod target " + name, format(spec.format()),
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

    private static ChaosGpuTextureFormat format(AvelModTarget.Format format) {
        return switch (format) {
            case RGBA8 -> ChaosGpuTextureFormat.RGBA8;
            case RGBA16F -> ChaosGpuTextureFormat.RGBA16F;
            case RGBA32F -> ChaosGpuTextureFormat.RGBA32F;
            case R16F -> ChaosGpuTextureFormat.R16F;
            case R32F -> ChaosGpuTextureFormat.R32F;
            case RG16F -> ChaosGpuTextureFormat.RG16F;
        };
    }

    private record Allocated(AvelModTarget spec, ChaosGpuTexture texture) {
    }
}
