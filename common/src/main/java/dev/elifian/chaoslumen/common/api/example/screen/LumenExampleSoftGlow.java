package dev.elifian.chaoslumen.common.api.example.screen;

import dev.elifian.chaoslumen.common.ChaosLumen;
import dev.elifian.chaoslumen.common.api.LumenApi;
import dev.elifian.chaoslumen.common.api.control.LumenOverride;
import dev.elifian.chaoslumen.common.api.example.LumenExample;
import dev.elifian.chaoslumen.common.api.pass.LumenModPass;
import dev.elifian.chaoslumen.common.api.pass.LumenModTarget;
import dev.elifian.chaoslumen.common.api.post.LumenPostEffect;
import dev.elifian.chaoslumen.common.glsl.resource.LumenShaderResources;
import java.time.Duration;

/**
 * A soft glow around bright parts of the frame built from the mod's own quarter-resolution targets: one pass keeps
 * the bright pixels, two passes blur them horizontally and vertically, the effect adds the result to the frame.
 */
public final class LumenExampleSoftGlow implements LumenExample {
    private static final String OWNER = "chaoslumen:example_soft_glow";
    private static final float QUARTER = 0.25f;
    private static final LumenModTarget BRIGHT =
            LumenModTarget.of("chaoslumen_glowBright", LumenModTarget.Format.RGBA16F).scaled(QUARTER);
    private static final LumenModTarget BLURRED_X =
            LumenModTarget.of("chaoslumen_glowBlurX", LumenModTarget.Format.RGBA16F).scaled(QUARTER);
    private static final LumenModTarget BLURRED =
            LumenModTarget.of("chaoslumen_glowBlur", LumenModTarget.Format.RGBA16F).scaled(QUARTER);

    @Override
    public String id() {
        return "soft_glow";
    }

    @Override
    public void enable(LumenApi api) {
        api.registerOwner(OWNER);
        LumenModPass bright = LumenModPass.intoTargets(OWNER + "_bright", shader("glow_bright.fsh"), BRIGHT);
        LumenModPass blurX = LumenModPass.intoTargets(OWNER + "_blur_x", shader("glow_blur_x.fsh"), BLURRED_X);
        LumenModPass blurY = LumenModPass.intoTargets(OWNER + "_blur_y", shader("glow_blur_y.fsh"), BLURRED);
        LumenPostEffect glow = LumenPostEffect.shader(OWNER, ChaosLumen.id("shaders/example/glow_add.fsh"))
                .withPassesBefore(bright, blurX, blurY);
        api.postEffects().add(LumenOverride.of(OWNER).fading(Duration.ofSeconds(1), Duration.ofSeconds(1)), glow);
    }

    @Override
    public void disable(LumenApi api) {
        api.clearOverrides(OWNER);
    }

    private static String shader(String file) {
        return LumenShaderResources.load(ChaosLumen.id("shaders/example/" + file));
    }
}
