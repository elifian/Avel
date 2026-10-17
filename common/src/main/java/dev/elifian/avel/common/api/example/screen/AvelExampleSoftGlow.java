package dev.elifian.avel.common.api.example.screen;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.api.AvelApi;
import dev.elifian.avel.common.api.control.AvelOverride;
import dev.elifian.avel.common.api.example.AvelExample;
import dev.elifian.avel.common.api.pass.AvelModPass;
import dev.elifian.avel.common.api.pass.AvelModTarget;
import dev.elifian.avel.common.api.post.AvelPostEffect;
import dev.elifian.avel.common.glsl.resource.AvelShaderResources;
import java.time.Duration;

/**
 * A soft glow around bright parts of the frame built from the mod's own quarter-resolution targets: one pass keeps
 * the bright pixels, two passes blur them horizontally and vertically, the effect adds the result to the frame.
 */
public final class AvelExampleSoftGlow implements AvelExample {
    private static final String OWNER = "avel:example_soft_glow";
    private static final float QUARTER = 0.25f;
    private static final AvelModTarget BRIGHT =
            AvelModTarget.of("avel_glowBright", AvelModTarget.Format.RGBA16F).scaled(QUARTER);
    private static final AvelModTarget BLURRED_X =
            AvelModTarget.of("avel_glowBlurX", AvelModTarget.Format.RGBA16F).scaled(QUARTER);
    private static final AvelModTarget BLURRED =
            AvelModTarget.of("avel_glowBlur", AvelModTarget.Format.RGBA16F).scaled(QUARTER);

    @Override
    public String id() {
        return "soft_glow";
    }

    @Override
    public void enable(AvelApi api) {
        api.registerOwner(OWNER);
        AvelModPass bright = AvelModPass.intoTargets(OWNER + "_bright", shader("glow_bright.fsh"), BRIGHT);
        AvelModPass blurX = AvelModPass.intoTargets(OWNER + "_blur_x", shader("glow_blur_x.fsh"), BLURRED_X);
        AvelModPass blurY = AvelModPass.intoTargets(OWNER + "_blur_y", shader("glow_blur_y.fsh"), BLURRED);
        AvelPostEffect glow = AvelPostEffect.shader(OWNER, Avel.id("shaders/example/glow_add.fsh"))
                .withPassesBefore(bright, blurX, blurY);
        api.postEffects().add(AvelOverride.of(OWNER).fading(Duration.ofSeconds(1), Duration.ofSeconds(1)), glow);
    }

    @Override
    public void disable(AvelApi api) {
        api.clearOverrides(OWNER);
    }

    private static String shader(String file) {
        return AvelShaderResources.load(Avel.id("shaders/example/" + file));
    }
}
