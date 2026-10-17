package dev.elifian.avel.common.runtime.texture;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuResource;

public final class AvelGpuResources {
    private AvelGpuResources() {
    }

    public static void closeIfOpen(ChaosGpuResource resource) {
        if (resource != null && !resource.isClosed()) {
            resource.close();
        }
    }
}
