package dev.elifian.chaoslumen.common.runtime.texture;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuResource;

final class LumenGpuResources {
    private LumenGpuResources() {
    }

    static void closeIfOpen(ChaosGpuResource resource) {
        if (resource != null && !resource.isClosed()) {
            resource.close();
        }
    }
}
