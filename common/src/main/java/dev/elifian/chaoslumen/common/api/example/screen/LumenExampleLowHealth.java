package dev.elifian.chaoslumen.common.api.example.screen;

import dev.elifian.chaoslumen.common.ChaosLumen;
import dev.elifian.chaoslumen.common.api.LumenApi;
import dev.elifian.chaoslumen.common.api.control.LumenOverride;
import dev.elifian.chaoslumen.common.api.example.LumenExample;
import dev.elifian.chaoslumen.common.api.example.LumenExampleFade;
import dev.elifian.chaoslumen.common.api.pass.LumenModPass;
import dev.elifian.chaoslumen.common.api.pass.LumenPassPoint;
import dev.elifian.chaoslumen.common.api.pass.LumenStage;
import dev.elifian.chaoslumen.common.api.shader.LumenUniformProvider;
import java.time.Duration;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

/**
 * Example {@code low_health}: below half health the screen edges pulse red and the colours drain to grey, stronger
 * the lower the health. A {@link LumenModPass#screen screen pass} after the pack's {@code final} program does the
 * post-processing, so it works with every pack; a {@link LumenUniformProvider} hands it the player's danger level as
 * {@code example_low_health_Danger}.
 */
public final class LumenExampleLowHealth implements LumenExample {
    private static final String OWNER = "chaoslumen:example_low_health";
    private static final LumenPassPoint AFTER_FINAL = LumenPassPoint.stageEnd(LumenStage.FINAL);
    private static final float DANGER_STARTS_AT_HEALTH_SHARE = 0.5f;

    private final LumenExampleFade fade = new LumenExampleFade(Duration.ofSeconds(1), this::start, this::stop);
    private final LumenUniformProvider uniforms = new DangerUniforms();

    @Override
    public String id() {
        return "low_health";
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
        api.registerUniformProvider(this.uniforms);
        LumenModPass vignette = LumenModPass.screen(OWNER, ChaosLumen.id("shaders/example/low_health_vignette.fsh"));
        api.programControl().insert(LumenOverride.of(OWNER), AFTER_FINAL, vignette);
    }

    private void stop(LumenApi api) {
        api.clearOverrides(OWNER);
        api.unregisterUniformProvider(this.uniforms);
    }

    private static float danger(LocalPlayer player) {
        if (player == null || player.isCreative() || player.isSpectator()) {
            return 0.0f;
        }
        float healthShare = player.getHealth() / player.getMaxHealth();
        return Math.max(0.0f, 1.0f - healthShare / DANGER_STARTS_AT_HEALTH_SHARE);
    }

    private final class DangerUniforms implements LumenUniformProvider {
        @Override
        public String id() {
            return "example_low_health";
        }

        @Override
        public void declare(Declarations declarations) {
            declarations.floatValue("Danger");
            declarations.floatValue("Strength");
        }

        @Override
        public void update(Writer writer, float partialTick) {
            writer.floatValue("Danger", danger(Minecraft.getInstance().player));
            writer.floatValue("Strength", LumenExampleLowHealth.this.fade.strength());
        }
    }
}
