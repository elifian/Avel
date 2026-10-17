package dev.elifian.avel.common.api.example.screen;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.api.AvelApi;
import dev.elifian.avel.common.api.control.AvelOverride;
import dev.elifian.avel.common.api.example.AvelExample;
import dev.elifian.avel.common.api.example.AvelExampleFade;
import dev.elifian.avel.common.api.pass.AvelModPass;
import dev.elifian.avel.common.api.pass.AvelPassPoint;
import dev.elifian.avel.common.api.pass.AvelStage;
import dev.elifian.avel.common.api.shader.AvelUniformProvider;
import java.time.Duration;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

public final class AvelExampleLowHealth implements AvelExample {
    private static final String OWNER = "avel:example_low_health";
    private static final AvelPassPoint AFTER_FINAL = AvelPassPoint.stageEnd(AvelStage.FINAL);
    private static final float DANGER_STARTS_AT_HEALTH_SHARE = 0.5f;

    private final AvelExampleFade fade = new AvelExampleFade(Duration.ofSeconds(1), this::start, this::stop);
    private final AvelUniformProvider uniforms = new DangerUniforms();

    @Override
    public String id() {
        return "low_health";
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
        api.registerUniformProvider(this.uniforms);
        AvelModPass vignette = AvelModPass.screen(OWNER, Avel.id("shaders/example/low_health_vignette.fsh"));
        api.programControl().insert(AvelOverride.of(OWNER), AFTER_FINAL, vignette);
    }

    private void stop(AvelApi api) {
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

    private final class DangerUniforms implements AvelUniformProvider {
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
            writer.floatValue("Strength", AvelExampleLowHealth.this.fade.strength());
        }
    }
}
