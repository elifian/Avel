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

public final class LumenExampleWindSway implements LumenExample {
    private static final float CALM_WIND = 1.0f;
    private static final float EXTRA_WIND_IN_RAIN = 1.0f;
    private static final float EXTRA_WIND_IN_THUNDER = 2.0f;
    private static final float CURRENT_TICK = 1.0f;

    private final LumenExampleFade fade = new LumenExampleFade(Duration.ofSeconds(2), this::start, this::stop);
    private final LumenInjectionProvider swayingFoliage = new SwayingFoliage();
    private LumenMaterialRegistry materials;
    private LumenShaderInjection injection;
    private String foliageIdsOfInjection;
    private LumenUniformProvider registeredUniforms;

    @Override
    public String id() {
        return "wind_sway";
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
        this.registeredUniforms = currentInjection().uniformProvider();
        api.registerUniformProvider(this.registeredUniforms);
        api.registerInjectionProvider(this.swayingFoliage);
    }

    private void stop(LumenApi api) {
        api.unregisterInjectionProvider(this.swayingFoliage);
        api.unregisterUniformProvider(this.registeredUniforms);
    }

    private float wind() {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return 0.0f;
        }
        float weather = CALM_WIND + level.getRainLevel(CURRENT_TICK) * EXTRA_WIND_IN_RAIN
                + level.getThunderLevel(CURRENT_TICK) * EXTRA_WIND_IN_THUNDER;
        return weather * this.fade.strength();
    }

    private LumenShaderInjection currentInjection() {
        String leaves = statesOfBlocks(block -> block instanceof LeavesBlock);
        String plants = statesOfBlocks(block -> block instanceof FlowerBlock || block instanceof TallGrassBlock
                || block instanceof SaplingBlock);
        String foliageIds = leaves + ";" + plants;
        if (!foliageIds.equals(this.foliageIdsOfInjection)) {
            this.foliageIdsOfInjection = foliageIds;
            this.injection = LumenShaderInjection.builder("example_wind")
                    .uniformFloat("Wind", this::wind)
                    .define("EXAMPLE_WIND_IS_LEAVES", leaves)
                    .define("EXAMPLE_WIND_IS_PLANT", plants)
                    .declarations(ChaosLumen.id("shaders/example/wind_sway_functions.glsl"))
                    .hook(LumenShaderHook.VERTEX_BEFORE, ChaosLumen.id("shaders/example/wind_sway_vertex.glsl"))
                    .build();
        }
        return this.injection;
    }

    private String statesOfBlocks(Predicate<Block> isSwaying) {
        return LumenExampleBlockIds.glslCondition(this.materials, BuiltInRegistries.BLOCK.stream()
                .filter(isSwaying)
                .flatMap(block -> block.getStateDefinition().getPossibleStates().stream()));
    }

    private final class SwayingFoliage implements LumenInjectionProvider {
        @Override
        public String id() {
            return "chaoslumen:example_wind_sway";
        }

        @Override
        public Set<LumenProgramFamily> families() {
            return Set.of(LumenProgramFamily.TERRAIN);
        }

        @Override
        public LumenShaderInjection injection(LumenProgramFamily family, boolean isShadowPass) {
            return currentInjection();
        }
    }
}
