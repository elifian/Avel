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
import java.time.Duration;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FlowerBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.TallGrassBlock;

public final class AvelExampleWindSway implements AvelExample {
    private static final float CALM_WIND = 1.0f;
    private static final float EXTRA_WIND_IN_RAIN = 1.0f;
    private static final float EXTRA_WIND_IN_THUNDER = 2.0f;
    private static final float CURRENT_TICK = 1.0f;

    private final AvelExampleFade fade = new AvelExampleFade(Duration.ofSeconds(2), this::start, this::stop);
    private final AvelInjectionProvider swayingFoliage = new SwayingFoliage();
    private AvelMaterialRegistry materials;
    private AvelShaderInjection injection;
    private String foliageIdsOfInjection;
    private AvelUniformProvider registeredUniforms;

    @Override
    public String id() {
        return "wind_sway";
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
        this.registeredUniforms = currentInjection().uniformProvider();
        api.registerUniformProvider(this.registeredUniforms);
        api.registerInjectionProvider(this.swayingFoliage);
    }

    private void stop(AvelApi api) {
        api.unregisterInjectionProvider(this.swayingFoliage);
        api.unregisterUniformProvider(this.registeredUniforms);
    }

    private float wind() {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return 0.0f;
        float rain = level.getRainLevel(CURRENT_TICK) * EXTRA_WIND_IN_RAIN;
        float thunder = level.getThunderLevel(CURRENT_TICK) * EXTRA_WIND_IN_THUNDER;
        float weather = CALM_WIND + rain + thunder;
        return weather * this.fade.strength();
    }

    private AvelShaderInjection currentInjection() {
        String leaves = statesOfBlocks(block -> block instanceof LeavesBlock);
        String plants = statesOfBlocks(block -> block instanceof FlowerBlock || block instanceof TallGrassBlock || block instanceof SaplingBlock);
        String foliageIds = leaves + ";" + plants;
        if (!foliageIds.equals(this.foliageIdsOfInjection)) {
            this.foliageIdsOfInjection = foliageIds;
            this.injection = AvelShaderInjection.builder("example_wind")
                    .uniformFloat("Wind", this::wind)
                    .define("EXAMPLE_WIND_IS_LEAVES", leaves)
                    .define("EXAMPLE_WIND_IS_PLANT", plants)
                    .declarations(Avel.id("shaders/example/wind_sway_functions.glsl"))
                    .hook(AvelShaderHook.VERTEX_BEFORE, Avel.id("shaders/example/wind_sway_vertex.glsl"))
                    .build();
        }
        return this.injection;
    }

    private String statesOfBlocks(Predicate<Block> isSwaying) {
        return AvelExampleBlockIds.glslCondition(this.materials, BuiltInRegistries.BLOCK.stream()
                .filter(isSwaying)
                .flatMap(block -> block.getStateDefinition().getPossibleStates().stream()));
    }

    private final class SwayingFoliage implements AvelInjectionProvider {
        @Override
        public String id() {
            return "avel:example_wind_sway";
        }

        @Override
        public Set<AvelProgramFamily> families() {
            return Set.of(AvelProgramFamily.TERRAIN);
        }

        @Override
        public AvelShaderInjection injection(AvelProgramFamily family, boolean isShadowPass) {
            return currentInjection();
        }
    }
}
