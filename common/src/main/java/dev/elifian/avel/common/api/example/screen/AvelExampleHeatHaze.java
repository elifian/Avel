package dev.elifian.avel.common.api.example.screen;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.api.AvelApi;
import dev.elifian.avel.common.api.control.AvelOverride;
import dev.elifian.avel.common.api.event.AvelListener;
import dev.elifian.avel.common.api.example.AvelExample;
import dev.elifian.avel.common.api.example.AvelExampleFade;
import dev.elifian.avel.common.api.pass.AvelModPass;
import dev.elifian.avel.common.api.pass.AvelPassPoint;
import dev.elifian.avel.common.api.pass.AvelStage;
import dev.elifian.avel.common.api.shader.AvelUniformProvider;
import java.time.Duration;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;

public final class AvelExampleHeatHaze implements AvelExample, AvelListener {
    private static final String OWNER = "avel:example_heat_haze";
    private static final AvelPassPoint AFTER_FINAL = AvelPassPoint.stageEnd(AvelStage.FINAL);
    private static final int SEARCH_RADIUS = 8;

    private final AvelExampleFade fade = new AvelExampleFade(Duration.ofSeconds(1), this::start, this::stop);
    private final AvelUniformProvider uniforms = new HeatUniforms();
    private float previousTickHeat;
    private float heat;

    @Override
    public String id() {
        return "heat_haze";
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
        api.registerOwner(OWNER);
        api.registerListener(this);
        api.registerUniformProvider(this.uniforms);
        AvelModPass haze = AvelModPass.screen(OWNER, Avel.id("shaders/example/heat_haze.fsh"));
        api.programControl().insert(AvelOverride.of(OWNER), AFTER_FINAL, haze);
    }

    private void stop(AvelApi api) {
        api.clearOverrides(OWNER);
        api.unregisterUniformProvider(this.uniforms);
        api.unregisterListener(this);
        this.previousTickHeat = 0.0f;
        this.heat = 0.0f;
    }

    @Override
    public void levelTicked(ClientLevel level) {
        LocalPlayer player = Minecraft.getInstance().player;
        this.previousTickHeat = this.heat;
        this.heat = player == null ? 0.0f : heatAround(level, player.blockPosition());
    }

    private static float heatAround(ClientLevel level, BlockPos centre) {
        return 1.0f - distanceToNearestHeat(level, centre) / SEARCH_RADIUS;
    }

    private static float distanceToNearestHeat(ClientLevel level, BlockPos centre) {
        float nearest = SEARCH_RADIUS;
        BlockPos.MutableBlockPos position = new BlockPos.MutableBlockPos();
        for (int x = -SEARCH_RADIUS; x <= SEARCH_RADIUS; x++) {
            for (int y = -SEARCH_RADIUS; y <= SEARCH_RADIUS; y++) {
                for (int z = -SEARCH_RADIUS; z <= SEARCH_RADIUS; z++) {
                    float distance = Mth.sqrt(x * x + y * y + z * z);
                    if (distance < nearest && isHot(level.getBlockState(position.setWithOffset(centre, x, y, z)))) {
                        nearest = distance;
                    }
                }
            }
        }
        return nearest;
    }

    private static boolean isHot(BlockState state) {
        return state.getFluidState().is(FluidTags.LAVA) || state.is(BlockTags.FIRE);
    }

    private final class HeatUniforms implements AvelUniformProvider {
        @Override
        public String id() {
            return "example_heat_haze";
        }

        @Override
        public void declare(Declarations declarations) {
            declarations.floatValue("Strength");
        }

        @Override
        public void update(Writer writer, float partialTick) {
            AvelExampleHeatHaze example = AvelExampleHeatHaze.this;
            float heatThisFrame = Mth.lerp(partialTick, example.previousTickHeat, example.heat);
            writer.floatValue("Strength", heatThisFrame * example.fade.strength());
        }
    }
}
