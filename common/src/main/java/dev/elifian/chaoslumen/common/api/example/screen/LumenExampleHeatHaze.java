package dev.elifian.chaoslumen.common.api.example.screen;

import dev.elifian.chaoslumen.common.ChaosLumen;
import dev.elifian.chaoslumen.common.api.LumenApi;
import dev.elifian.chaoslumen.common.api.control.LumenOverride;
import dev.elifian.chaoslumen.common.api.event.LumenListener;
import dev.elifian.chaoslumen.common.api.example.LumenExample;
import dev.elifian.chaoslumen.common.api.example.LumenExampleFade;
import dev.elifian.chaoslumen.common.api.pass.LumenModPass;
import dev.elifian.chaoslumen.common.api.pass.LumenPassPoint;
import dev.elifian.chaoslumen.common.api.pass.LumenStage;
import dev.elifian.chaoslumen.common.api.shader.LumenUniformProvider;
import java.time.Duration;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Example {@code heat_haze}: near lava and fire the lower part of the screen shimmers like air over hot ground. Once
 * per game tick ({@link LumenListener#levelTicked}) the example finds the nearest lava or fire block within 8 blocks
 * of the player and turns its distance into a heat of 0..1; a {@link LumenUniformProvider} hands the heat,
 * interpolated between ticks, to a {@link LumenModPass#screen screen pass} after the pack's {@code final} program,
 * which offsets the screen lookup by a rising ripple. Works with every pack.
 */
public final class LumenExampleHeatHaze implements LumenExample, LumenListener {
    private static final String OWNER = "chaoslumen:example_heat_haze";
    private static final LumenPassPoint AFTER_FINAL = LumenPassPoint.stageEnd(LumenStage.FINAL);
    private static final int SEARCH_RADIUS = 8;

    private final LumenExampleFade fade = new LumenExampleFade(Duration.ofSeconds(1), this::start, this::stop);
    private final LumenUniformProvider uniforms = new HeatUniforms();
    private float previousTickHeat;
    private float heat;

    @Override
    public String id() {
        return "heat_haze";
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
        api.registerOwner(OWNER);
        api.registerListener(this);
        api.registerUniformProvider(this.uniforms);
        LumenModPass haze = LumenModPass.screen(OWNER, ChaosLumen.id("shaders/example/heat_haze.fsh"));
        api.programControl().insert(LumenOverride.of(OWNER), AFTER_FINAL, haze);
    }

    private void stop(LumenApi api) {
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

    private final class HeatUniforms implements LumenUniformProvider {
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
            LumenExampleHeatHaze example = LumenExampleHeatHaze.this;
            float heatThisFrame = Mth.lerp(partialTick, example.previousTickHeat, example.heat);
            writer.floatValue("Strength", heatThisFrame * example.fade.strength());
        }
    }
}
