package dev.elifian.avel.common.runtime.coreshader;

import dev.elifian.avel.common.api.shader.AvelCoreRenderTypeBuilder;
import dev.elifian.avel.common.api.shader.AvelCoreShaders;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.ResourceLocation;

public final class AvelCoreShaderRegistry implements AvelCoreShaders {
    private final Map<String, AvelCoreUniformValues> uniforms = new ConcurrentHashMap<>();

    @Override
    public AvelCoreUniformValues uniforms(ResourceLocation shader) {
        return this.uniforms.computeIfAbsent(shader.toString(), name -> new AvelCoreUniformValues(shader));
    }

    @Override
    public AvelCoreRenderTypeBuilder renderType(ResourceLocation shader) {
        return new AvelCoreRenderTypeBuilder(shader);
    }

    public AvelCoreUniformValues existing(String shader) {
        return this.uniforms.get(shader);
    }

    public void reload() {
        for (AvelCoreUniformValues values : this.uniforms.values()) values.reload();
    }
}
