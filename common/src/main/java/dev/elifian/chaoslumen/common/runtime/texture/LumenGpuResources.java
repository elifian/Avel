package dev.elifian.chaoslumen.common.runtime.texture;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuResource;

public final class LumenGpuResources {
    private LumenGpuResources() {
    }

    public static void closeIfOpen(ChaosGpuResource resource) {
        if (resource != null && !resource.isClosed()) {
            resource.close();
        }
    }
}
