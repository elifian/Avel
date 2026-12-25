package dev.elifian.avel.common.runtime.graph;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import org.jetbrains.annotations.Nullable;

/**
 * The normal and specular maps a resource pack ships next to an albedo texture, which scene draws sample as
 * {@code normals} and {@code specular}. Asked per batch on the render thread; an albedo without maps, and null, get the
 * flat defaults.
 */
public interface AvelMaterialMaps {
    ChaosGpuTexture normals(@Nullable ChaosGpuTexture albedo);

    ChaosGpuTexture specular(@Nullable ChaosGpuTexture albedo);
}
