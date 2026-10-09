package dev.elifian.chaoslumen.common.api.example.terrain;

import dev.elifian.chaoslumen.common.ChaosLumen;
import dev.elifian.chaoslumen.common.api.LumenApi;
import dev.elifian.chaoslumen.common.api.example.LumenExample;
import dev.elifian.chaoslumen.common.api.example.LumenExampleBlockIds;
import dev.elifian.chaoslumen.common.api.example.LumenExampleFade;
import dev.elifian.chaoslumen.common.api.material.LumenMaterialRegistry;
import dev.elifian.chaoslumen.common.api.shader.LumenInjectionProvider;
import dev.elifian.chaoslumen.common.api.shader.LumenProgramFamily;
import dev.elifian.chaoslumen.common.api.shader.LumenShaderHook;
import dev.elifian.chaoslumen.common.api.shader.LumenShaderInjection;
import dev.elifian.chaoslumen.common.api.shader.LumenUniformProvider;
import dev.elifian.chaoslumen.common.api.shader.LumenVaryingType;
import dev.elifian.chaoslumen.common.api.surface.LumenGbuffer;
import dev.elifian.chaoslumen.common.api.surface.LumenGbufferLayout;
import dev.elifian.chaoslumen.common.api.surface.LumenSurfaceField;
import java.time.Duration;
import java.util.Set;
import java.util.stream.Stream;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/**
 * Example {@code glowing_ores}: the mineral specks of diamond, emerald and redstone ores glow and pulse in their own
 * colour while the stone around them stays as it is. The ores are recognised by the pack material ids that
 * {@link LumenMaterialRegistry#blockStateId} reports for every state of the ore blocks (lit and unlit redstone ore
 * have different ids in many packs). {@link LumenExampleBlockIds} turns the ids into the GLSL define
 * {@code EXAMPLE_ORES_IS_GEM_ORE} for a terrain injection whose vertex hook marks ore vertices. Its
 * {@link LumenShaderHook#SURFACE} hook weighs each texel of {@code lumen_surface.baseColor} (the unlit texture colour)
 * by saturation ({@code (max - min) / max}: grey stone and deepslate 0, coloured minerals 1) and raises
 * {@code lumen_surface.emission} by that weight, so only the specks are self-lit, on forward-lit packs and on
 * deferred packs that store emission alike. On a deferred pack whose {@link LumenGbufferLayout} has no emission
 * channel the specks are brightened in the albedo instead. The injection is rebuilt when another pack assigns other
 * ids or describes its G-buffer differently. Ores the pack gives no id stay unlit.
 */
public final class LumenExampleGlowingOres implements LumenExample {
    private final LumenExampleFade fade = new LumenExampleFade(Duration.ofSeconds(2), this::start, this::stop);
    private final LumenInjectionProvider oreGlow = new OreGlow();
    private LumenMaterialRegistry materials;
    private LumenGbuffer gbuffer;
    private LumenShaderInjection injection;
    private String oreConditionOfInjection;
    private boolean hadEmissionOfInjection;
    private LumenUniformProvider registeredUniforms;

    @Override
    public String id() {
        return "glowing_ores";
    }

    @Override
    public void enable(LumenApi api) {
        this.fade.fadeIn(api);
    }

    @Override
    public void disable(LumenApi api) {
        this.fade.fadeOut();
    }

    private void start(LumenApi api) {
        this.materials = api.materials();
        this.gbuffer = api.gbuffer();
        this.registeredUniforms = currentInjection().uniformProvider();
        api.registerUniformProvider(this.registeredUniforms);
        api.registerInjectionProvider(this.oreGlow);
    }

    private void stop(LumenApi api) {
        api.unregisterInjectionProvider(this.oreGlow);
        api.unregisterUniformProvider(this.registeredUniforms);
    }

    private LumenShaderInjection currentInjection() {
        String gemOre = isAnyOf(Blocks.DIAMOND_ORE, Blocks.DEEPSLATE_DIAMOND_ORE, Blocks.EMERALD_ORE,
                Blocks.DEEPSLATE_EMERALD_ORE, Blocks.REDSTONE_ORE, Blocks.DEEPSLATE_REDSTONE_ORE);
        boolean hasEmission = canStoreEmission(this.gbuffer.describe());
        if (this.injection == null || !gemOre.equals(this.oreConditionOfInjection)
                || hasEmission != this.hadEmissionOfInjection) {
            this.oreConditionOfInjection = gemOre;
            this.hadEmissionOfInjection = hasEmission;
            this.injection = LumenShaderInjection.builder("example_ores")
                    .uniformFloat("Strength", this.fade::strength)
                    .define("EXAMPLE_ORES_IS_GEM_ORE", gemOre)
                    .define("EXAMPLE_ORES_HAS_EMISSION", Boolean.toString(hasEmission))
                    .varying("example_ores_isOre", LumenVaryingType.INT)
                    .declarations(ChaosLumen.id("shaders/example/glowing_ores_functions.glsl"))
                    .hook(LumenShaderHook.VERTEX_BEFORE, ChaosLumen.id("shaders/example/glowing_ores_vertex.glsl"))
                    .hook(LumenShaderHook.SURFACE, ChaosLumen.id("shaders/example/glowing_ores_surface.glsl"))
                    .build();
        }
        return this.injection;
    }

    private static boolean canStoreEmission(LumenGbufferLayout layout) {
        return layout.isForwardLit() || layout.channel(LumenSurfaceField.EMISSION) != null;
    }

    private String isAnyOf(Block... ores) {
        return LumenExampleBlockIds.glslCondition(this.materials,
                Stream.of(ores).flatMap(ore -> ore.getStateDefinition().getPossibleStates().stream()));
    }

    private final class OreGlow implements LumenInjectionProvider {
        @Override
        public String id() {
            return "chaoslumen:example_glowing_ores";
        }

        @Override
        public Set<LumenProgramFamily> families() {
            return Set.of(LumenProgramFamily.TERRAIN);
        }

        @Override
        public LumenShaderInjection injection(LumenProgramFamily family, boolean isShadowPass) {
            return isShadowPass ? LumenShaderInjection.none() : currentInjection();
        }
    }
}
