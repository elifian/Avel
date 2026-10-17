package dev.elifian.avel.common.api.example.terrain;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.api.AvelApi;
import dev.elifian.avel.common.api.example.AvelExample;
import dev.elifian.avel.common.api.example.AvelExampleBlockIds;
import dev.elifian.avel.common.api.example.AvelExampleFade;
import dev.elifian.avel.common.api.material.AvelMaterialRegistry;
import dev.elifian.avel.common.api.shader.AvelInjectionProvider;
import dev.elifian.avel.common.api.shader.AvelProgramFamily;
import dev.elifian.avel.common.api.shader.AvelShaderHook;
import dev.elifian.avel.common.api.shader.AvelShaderInjection;
import dev.elifian.avel.common.api.shader.AvelUniformProvider;
import dev.elifian.avel.common.api.shader.AvelVaryingType;
import dev.elifian.avel.common.api.surface.AvelGbuffer;
import dev.elifian.avel.common.api.surface.AvelGbufferLayout;
import dev.elifian.avel.common.api.surface.AvelSurfaceField;
import java.time.Duration;
import java.util.Set;
import java.util.stream.Stream;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

public final class AvelExampleGlowingOres implements AvelExample {
    private final AvelExampleFade fade = new AvelExampleFade(Duration.ofSeconds(2), this::start, this::stop);
    private final AvelInjectionProvider oreGlow = new OreGlow();
    private AvelMaterialRegistry materials;
    private AvelGbuffer gbuffer;
    private AvelShaderInjection injection;
    private String oreConditionOfInjection;
    private boolean hadEmissionOfInjection;
    private AvelUniformProvider registeredUniforms;

    @Override
    public String id() {
        return "glowing_ores";
    }

    @Override
    public void enable(AvelApi api) {
        this.fade.fadeIn(api);
    }

    @Override
    public void disable(AvelApi api) {
        this.fade.fadeOut();
    }

    private void start(AvelApi api) {
        this.materials = api.materials();
        this.gbuffer = api.gbuffer();
        this.registeredUniforms = currentInjection().uniformProvider();
        api.registerUniformProvider(this.registeredUniforms);
        api.registerInjectionProvider(this.oreGlow);
    }

    private void stop(AvelApi api) {
        api.unregisterInjectionProvider(this.oreGlow);
        api.unregisterUniformProvider(this.registeredUniforms);
    }

    private AvelShaderInjection currentInjection() {
        String gemOre = isAnyOf(Blocks.DIAMOND_ORE, Blocks.DEEPSLATE_DIAMOND_ORE, Blocks.EMERALD_ORE,
                Blocks.DEEPSLATE_EMERALD_ORE, Blocks.REDSTONE_ORE, Blocks.DEEPSLATE_REDSTONE_ORE);
        boolean hasEmission = canStoreEmission(this.gbuffer.describe());
        if (this.injection == null || !gemOre.equals(this.oreConditionOfInjection)
                || hasEmission != this.hadEmissionOfInjection) {
            this.oreConditionOfInjection = gemOre;
            this.hadEmissionOfInjection = hasEmission;
            this.injection = AvelShaderInjection.builder("example_ores")
                    .uniformFloat("Strength", this.fade::strength)
                    .define("EXAMPLE_ORES_IS_GEM_ORE", gemOre)
                    .define("EXAMPLE_ORES_HAS_EMISSION", Boolean.toString(hasEmission))
                    .varying("example_ores_isOre", AvelVaryingType.INT)
                    .declarations(Avel.id("shaders/example/glowing_ores_functions.glsl"))
                    .hook(AvelShaderHook.VERTEX_BEFORE, Avel.id("shaders/example/glowing_ores_vertex.glsl"))
                    .hook(AvelShaderHook.SURFACE, Avel.id("shaders/example/glowing_ores_surface.glsl"))
                    .build();
        }
        return this.injection;
    }

    private static boolean canStoreEmission(AvelGbufferLayout layout) {
        return layout.isForwardLit() || layout.channel(AvelSurfaceField.EMISSION) != null;
    }

    private String isAnyOf(Block... ores) {
        return AvelExampleBlockIds.glslCondition(this.materials,
                Stream.of(ores).flatMap(ore -> ore.getStateDefinition().getPossibleStates().stream()));
    }

    private final class OreGlow implements AvelInjectionProvider {
        @Override
        public String id() {
            return "avel:example_glowing_ores";
        }

        @Override
        public Set<AvelProgramFamily> families() {
            return Set.of(AvelProgramFamily.TERRAIN);
        }

        @Override
        public AvelShaderInjection injection(AvelProgramFamily family, boolean isShadowPass) {
            return isShadowPass ? AvelShaderInjection.none() : currentInjection();
        }
    }
}
