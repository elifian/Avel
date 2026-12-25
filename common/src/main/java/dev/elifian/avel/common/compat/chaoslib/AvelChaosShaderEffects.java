package dev.elifian.avel.common.compat.chaoslib;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.api.shader.AvelShaderHook;
import dev.elifian.avel.common.api.shader.AvelShaderInjection;
import dev.elifian.avel.common.api.shader.AvelVaryingType;
import dev.elifian.avel.common.api.surface.AvelGbufferLayout;
import dev.elifian.avel.common.api.surface.AvelSurfaceField;
import dev.elifian.avel.common.runtime.graph.AvelSlotTable;
import dev.elifian.chaoslib.common.ChaosLib;
import dev.elifian.chaoslib.common.api.shader.ChaosShaderEffect;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpu;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuLayout;
import dev.elifian.chaoslib.common.engine.render.ChaosVanillaLooks;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector2f;
import org.joml.Vector4f;
//#if MC >= 26.3
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
//$$ import java.util.function.Supplier;
//#else
import java.util.function.IntSupplier;
//#endif

final class AvelChaosShaderEffects {
    private static final String CHAOSLIB_ID = "chaoslib";
    private static final String SHADER_FOLDER = "shaders/compat/chaoslib/shader_effect/";
    private static final ResourceLocation EFFECT_API = ChaosLib.id("shaders/internal/engine/effect_api.glsl");
    private static final ResourceLocation EFFECT_INSTANCES = ChaosLib.id("shaders/internal/shaderpack_inject/effect_instances.glsl");
    private static final ResourceLocation ENGINE_CHANNELS = ChaosLib.id("shaders/internal/shaderpack_inject/channels.glsl");
    private static final String VERTEX_HOOK_STUB = "void chaosEffectVertex(inout ChaosEffectVertex v, vec4 params, float time) {}\n";
    private static final String MASK_SAMPLER = AvelSlotTable.SHADER_TEXTURE_PREFIX + ChaosGpuLayout.UNIT_ENGINE_EFFECT_MASK;
    private static final ResourceLocation GLINT_API = ChaosLib.id("shaders/internal/engine/glint.glsl");
    // ChaosLib binds the glint textures per run, the overlay being the effect's own.
    private static final String GLINT_SAMPLER = AvelSlotTable.SHADER_TEXTURE_PREFIX + ChaosGpuLayout.UNIT_ENGINE_GLINT;
    private static final String GLINT_OVERLAY_SAMPLER = AvelSlotTable.SHADER_TEXTURE_PREFIX + ChaosGpuLayout.UNIT_ENGINE_GLINT_OVERLAY;
    // Read by uniform suppliers on the render thread only.
    private static final Vector4f GLINT_PARAMS = new Vector4f();
    private static final Vector2f SCREEN_SIZE = new Vector2f();
    /**
     * Values the glint and end gateway hooks read, the same for every effect. A pack program declares and binds an
     * injection's values only through a registered provider, so this one is registered once at bootstrap.
     */
    static final AvelShaderInjection SHARED_INPUTS = AvelShaderInjection.builder(CHAOSLIB_ID)
            .sampler("endSky", texture(ChaosVanillaLooks.END_SKY))
            .uniformVec4("glintParams", () -> ChaosVanillaLooks.glintParams(GLINT_PARAMS))
            .uniformVec2("screenSize", AvelChaosShaderEffects::screenSize)
            .uniformFloat("gameTime", () -> ChaosGpu.executor().hostGlobals().gameTime())
            .build();

    private final AvelShaderInjection engineInputs = varyings(AvelShaderInjection.builder(CHAOSLIB_ID)).hook(AvelShaderHook.VERTEX_BEFORE, shaderFile("engine_vertex_before.glsl")).build();
    private final Map<ChaosShaderEffect, List<AvelShaderInjection>> engineInjections = new IdentityHashMap<>();
    private final Map<ChaosShaderEffect, List<AvelShaderInjection>> instanceInjections = new IdentityHashMap<>();
    private final Map<ChaosShaderEffect, AvelShaderInjection> fragmentInjections = new IdentityHashMap<>();
    private boolean doInjectionsStoreEmission;

    List<AvelShaderInjection> engineInjections(@Nullable ChaosShaderEffect effect, AvelGbufferLayout layout) {
        if (effect == null || effect.vertexSource() == null && effect.fragmentSource() == null) return List.of();
        forgetOnLayoutChange(layout);
        return this.engineInjections.computeIfAbsent(effect, this::engineEffect);
    }

    // The vertex hook runs first so the effect varyings and the fragment hook see the moved vertex.
    private List<AvelShaderInjection> engineEffect(ChaosShaderEffect effect) {
        List<AvelShaderInjection> injections = new ArrayList<>(3);
        if (effect.vertexSource() != null) {
            injections.add(AvelShaderInjection.builder(CHAOSLIB_ID)
                    .declarations(EFFECT_API)
                    .declarations(ENGINE_CHANNELS)
                    .declarationSource(effect.vertexSource())
                    .hook(AvelShaderHook.VERTEX_BEFORE, shaderFile("engine_effect_vertex_before.glsl"))
                    .build());
        }
        if (effect.fragmentSource() != null) {
            injections.add(this.engineInputs);
            injections.addAll(fragmentHooks(effect));
        }
        return List.copyOf(injections);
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
            if (key.fragmentSource() == null) return List.of(vertex);
            List<AvelShaderInjection> injections = new ArrayList<>(3);
            injections.add(vertex);
            injections.addAll(fragmentHooks(key));
            return List.copyOf(injections);
        });
    }

    private void forgetOnLayoutChange(AvelGbufferLayout layout) {
        boolean storesEmission = layout.channel(AvelSurfaceField.EMISSION) != null;
        if (storesEmission != this.doInjectionsStoreEmission) {
            this.engineInjections.clear();
            this.instanceInjections.clear();
            this.fragmentInjections.clear();
            this.doInjectionsStoreEmission = storesEmission;
        }
    }

    private List<AvelShaderInjection> fragmentHooks(ChaosShaderEffect effect) {
        AvelShaderInjection hook = this.fragmentInjections.computeIfAbsent(effect, this::createFragmentHook);
        boolean readsShared = effect.glintTexture() != null || isEndGateway(effect);
        return readsShared ? List.of(SHARED_INPUTS, hook) : List.of(hook);
    }

    // ChaosLib's end gateway look is the one effect masked by the portal texture.
    private static boolean isEndGateway(ChaosShaderEffect effect) {
        return ChaosVanillaLooks.END_PORTAL.equals(effect.maskTexture());
    }

    private AvelShaderInjection createFragmentHook(ChaosShaderEffect effect) {
        AvelShaderInjection.Builder builder = AvelShaderInjection.builder(CHAOSLIB_ID)
                .define("chaoslib_effectHasMask", Boolean.toString(effect.maskTexture() != null))
                .define("chaoslib_effectStoresEmission", Boolean.toString(this.doInjectionsStoreEmission))
                .define("chaoslib_effectMask", MASK_SAMPLER)
                .declarationSource("uniform sampler2D " + MASK_SAMPLER + ";\n")
                .declarations(EFFECT_API)
                .declarations(shaderFile("declarations.glsl"));
        if (effect.glintTexture() != null) glint(builder);
        if (isEndGateway(effect)) endGateway(builder);
        return builder.declarationSource(effect.fragmentSource())
                .hook(AvelShaderHook.SURFACE, shaderFile("surface.glsl"))
                .build();
    }

    // surface.glsl reads chaoslib_glintParams from SHARED_INPUTS.
    private static void glint(AvelShaderInjection.Builder builder) {
        builder.define("chaoslib_effectGlint")
                .define("chaoslib_glint", GLINT_SAMPLER)
                .define("chaoslib_glintOverlay", GLINT_OVERLAY_SAMPLER)
                .declarationSource("uniform sampler2D " + GLINT_SAMPLER + ";\nuniform sampler2D " + GLINT_OVERLAY_SAMPLER + ";\n")
                .declarations(GLINT_API);
    }

    // vanilla_surface.glsl reads the sky, portal, screen size and game time through these names; all but the portal come from SHARED_INPUTS.
    private static void endGateway(AvelShaderInjection.Builder builder) {
        builder.define("CHAOS_SURFACE_SKY", "chaoslib_endSky")
                .define("CHAOS_SURFACE_PORTAL", MASK_SAMPLER)
                .define("CHAOS_SURFACE_SCREEN_SIZE", "chaoslib_screenSize")
                .define("CHAOS_SURFACE_GAME_TIME", "chaoslib_gameTime");
    }

    private static Vector2f screenSize() {
        Window window = Minecraft.getInstance().getWindow();
        return SCREEN_SIZE.set(window.getWidth(), window.getHeight());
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

//#if MC >= 26.3
    //$$ private static Supplier<ChaosGpuTexture> texture(ResourceLocation location) {
        //$$ return () -> ChaosGpu.executor().minecraftTexture(location);
    //$$ }
//#else
    private static IntSupplier texture(ResourceLocation location) {
        return () -> Minecraft.getInstance().getTextureManager().getTexture(location).getId();
    }
//#endif
}
