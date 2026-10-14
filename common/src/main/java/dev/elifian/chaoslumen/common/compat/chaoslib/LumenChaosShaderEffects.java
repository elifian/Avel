package dev.elifian.chaoslumen.common.compat.chaoslib;

import dev.elifian.chaoslib.common.ChaosLib;
import dev.elifian.chaoslib.common.api.shader.ChaosShaderEffect;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuLayout;
import dev.elifian.chaoslumen.common.ChaosLumen;
import dev.elifian.chaoslumen.common.api.shader.LumenShaderHook;
import dev.elifian.chaoslumen.common.api.shader.LumenShaderInjection;
import dev.elifian.chaoslumen.common.api.shader.LumenVaryingType;
import dev.elifian.chaoslumen.common.api.surface.LumenGbufferLayout;
import dev.elifian.chaoslumen.common.api.surface.LumenSurfaceField;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

final class LumenChaosShaderEffects {
    private static final String CHAOSLIB_ID = "chaoslib";
    private static final String SHADER_FOLDER = "shaders/compat/chaoslib/shader_effect/";
    private static final ResourceLocation EFFECT_API = ChaosLib.id("shaders/internal/engine/effect_api.glsl");
    private static final ResourceLocation EFFECT_INSTANCES =
            ChaosLib.id("shaders/internal/shaderpack_inject/effect_instances.glsl");
    private static final String VERTEX_HOOK_STUB =
            "void chaosEffectVertex(inout ChaosEffectVertex v, vec4 params, float time) {}\n";
    private static final String MASK_SAMPLER = "lumen_shaderTexture" + ChaosGpuLayout.UNIT_ENGINE_EFFECT_MASK;

    private final LumenShaderInjection engineInputs = varyings(LumenShaderInjection.builder(CHAOSLIB_ID))
            .hook(LumenShaderHook.VERTEX_BEFORE, shaderFile("engine_vertex_before.glsl"))
            .build();
    private final Map<ChaosShaderEffect, List<LumenShaderInjection>> engineInjections = new IdentityHashMap<>();
    private final Map<ChaosShaderEffect, List<LumenShaderInjection>> instanceInjections = new IdentityHashMap<>();
    private final Map<ChaosShaderEffect, LumenShaderInjection> fragmentInjections = new IdentityHashMap<>();
    private boolean doInjectionsStoreEmission;

    List<LumenShaderInjection> engineInjections(@Nullable ChaosShaderEffect effect, LumenGbufferLayout layout) {
        if (effect == null || effect.fragmentSource() == null) {
            return List.of();
        }
        forgetOnLayoutChange(layout);
        return this.engineInjections.computeIfAbsent(effect, key -> List.of(this.engineInputs, fragmentHook(key)));
    }

    List<LumenShaderInjection> instanceInjections(ChaosShaderEffect effect, LumenGbufferLayout layout) {
        forgetOnLayoutChange(layout);
        return this.instanceInjections.computeIfAbsent(effect, key -> {
            LumenShaderInjection vertex = varyings(LumenShaderInjection.builder(CHAOSLIB_ID))
                    .declarations(EFFECT_API)
                    .declarationSource(key.vertexSource() == null ? VERTEX_HOOK_STUB : key.vertexSource())
                    .declarations(EFFECT_INSTANCES)
                    .hook(LumenShaderHook.VERTEX_BEFORE, shaderFile("instance_vertex_before.glsl"))
                    .build();
            return key.fragmentSource() == null ? List.of(vertex) : List.of(vertex, fragmentHook(key));
        });
    }

    private void forgetOnLayoutChange(LumenGbufferLayout layout) {
        boolean storesEmission = layout.isForwardLit() || layout.channel(LumenSurfaceField.EMISSION) != null;
        if (storesEmission != this.doInjectionsStoreEmission) {
            this.engineInjections.clear();
            this.instanceInjections.clear();
            this.fragmentInjections.clear();
            this.doInjectionsStoreEmission = storesEmission;
        }
    }

    private LumenShaderInjection fragmentHook(ChaosShaderEffect effect) {
        return this.fragmentInjections.computeIfAbsent(effect, key -> LumenShaderInjection.builder(CHAOSLIB_ID)
                .define("chaoslib_effectHasMask", Boolean.toString(key.maskTexture() != null))
                .define("chaoslib_effectStoresEmission", Boolean.toString(this.doInjectionsStoreEmission))
                .define("chaoslib_effectMask", MASK_SAMPLER)
                .declarationSource("uniform sampler2D " + MASK_SAMPLER + ";\n")
                .declarations(EFFECT_API)
                .declarations(shaderFile("declarations.glsl"))
                .declarationSource(key.fragmentSource())
                .hook(LumenShaderHook.SURFACE, shaderFile("surface.glsl"))
                .build());
    }

    private static LumenShaderInjection.Builder varyings(LumenShaderInjection.Builder builder) {
        return builder.varying("chaoslib_effectUv", LumenVaryingType.VEC2)
                .varying("chaoslib_effectNormal", LumenVaryingType.VEC3)
                .varying("chaoslib_effectParams", LumenVaryingType.VEC4)
                .varying("chaoslib_effectBone", LumenVaryingType.INT)
                .varying("chaoslib_effectTime", LumenVaryingType.FLOAT);
    }

    private static ResourceLocation shaderFile(String name) {
        return ChaosLumen.id(SHADER_FOLDER + name);
    }
}
