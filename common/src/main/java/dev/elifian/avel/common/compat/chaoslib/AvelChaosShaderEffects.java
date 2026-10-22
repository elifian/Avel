package dev.elifian.avel.common.compat.chaoslib;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.api.shader.AvelShaderHook;
import dev.elifian.avel.common.api.shader.AvelShaderInjection;
import dev.elifian.avel.common.api.shader.AvelVaryingType;
import dev.elifian.avel.common.api.surface.AvelGbufferLayout;
import dev.elifian.avel.common.api.surface.AvelSurfaceField;
import dev.elifian.chaoslib.common.ChaosLib;
import dev.elifian.chaoslib.common.api.shader.ChaosShaderEffect;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuLayout;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

final class AvelChaosShaderEffects {
    private static final String CHAOSLIB_ID = "chaoslib";
    private static final String SHADER_FOLDER = "shaders/compat/chaoslib/shader_effect/";
    private static final ResourceLocation EFFECT_API = ChaosLib.id("shaders/internal/engine/effect_api.glsl");
    private static final ResourceLocation EFFECT_INSTANCES = ChaosLib.id("shaders/internal/shaderpack_inject/effect_instances.glsl");
    private static final String VERTEX_HOOK_STUB = "void chaosEffectVertex(inout ChaosEffectVertex v, vec4 params, float time) {}\n";
    private static final String MASK_SAMPLER = "avel_shaderTexture" + ChaosGpuLayout.UNIT_ENGINE_EFFECT_MASK;

    private final AvelShaderInjection engineInputs = varyings(AvelShaderInjection.builder(CHAOSLIB_ID)).hook(AvelShaderHook.VERTEX_BEFORE, shaderFile("engine_vertex_before.glsl")).build();
    private final Map<ChaosShaderEffect, List<AvelShaderInjection>> engineInjections = new IdentityHashMap<>();
    private final Map<ChaosShaderEffect, List<AvelShaderInjection>> instanceInjections = new IdentityHashMap<>();
    private final Map<ChaosShaderEffect, AvelShaderInjection> fragmentInjections = new IdentityHashMap<>();
    private boolean doInjectionsStoreEmission;

    List<AvelShaderInjection> engineInjections(@Nullable ChaosShaderEffect effect, AvelGbufferLayout layout) {
        if (effect == null || effect.fragmentSource() == null) return List.of();
        forgetOnLayoutChange(layout);
        return this.engineInjections.computeIfAbsent(effect, key -> List.of(this.engineInputs, fragmentHook(key)));
    }

    List<AvelShaderInjection> instanceInjections(ChaosShaderEffect effect, AvelGbufferLayout layout) {
        forgetOnLayoutChange(layout);
        return this.instanceInjections.computeIfAbsent(effect, key -> {
            AvelShaderInjection vertex = varyings(AvelShaderInjection.builder(CHAOSLIB_ID))
                    .declarations(EFFECT_API)
                    .declarationSource(key.vertexSource() == null ? VERTEX_HOOK_STUB : key.vertexSource())
                    .declarations(EFFECT_INSTANCES)
                    .hook(AvelShaderHook.VERTEX_BEFORE, shaderFile("instance_vertex_before.glsl"))
                    .build();
            return key.fragmentSource() == null ? List.of(vertex) : List.of(vertex, fragmentHook(key));
        });
    }

    private void forgetOnLayoutChange(AvelGbufferLayout layout) {
        boolean storesEmission = layout.isForwardLit() || layout.channel(AvelSurfaceField.EMISSION) != null;
        if (storesEmission != this.doInjectionsStoreEmission) {
            this.engineInjections.clear();
            this.instanceInjections.clear();
            this.fragmentInjections.clear();
            this.doInjectionsStoreEmission = storesEmission;
        }
    }

    private AvelShaderInjection fragmentHook(ChaosShaderEffect effect) {
        return this.fragmentInjections.computeIfAbsent(effect,
                key -> AvelShaderInjection.builder(CHAOSLIB_ID)
                        .define("chaoslib_effectHasMask", Boolean.toString(key.maskTexture() != null))
                        .define("chaoslib_effectStoresEmission", Boolean.toString(this.doInjectionsStoreEmission))
                        .define("chaoslib_effectMask", MASK_SAMPLER)
                        .declarationSource("uniform sampler2D " + MASK_SAMPLER + ";\n")
                        .declarations(EFFECT_API)
                        .declarations(shaderFile("declarations.glsl"))
                        .declarationSource(key.fragmentSource())
                        .hook(AvelShaderHook.SURFACE, shaderFile("surface.glsl"))
                        .build());
    }

    private static AvelShaderInjection.Builder varyings(AvelShaderInjection.Builder builder) {
        return builder.varying("chaoslib_effectUv", AvelVaryingType.VEC2)
                .varying("chaoslib_effectNormal", AvelVaryingType.VEC3)
                .varying("chaoslib_effectParams", AvelVaryingType.VEC4)
                .varying("chaoslib_effectBone", AvelVaryingType.INT)
                .varying("chaoslib_effectTime", AvelVaryingType.FLOAT);
    }

    private static ResourceLocation shaderFile(String name) {
        return Avel.id(SHADER_FOLDER + name);
    }
}
