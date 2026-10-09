package dev.elifian.chaoslumen.common.api.example.screen;

import dev.elifian.chaoslumen.common.ChaosLumen;
import dev.elifian.chaoslumen.common.api.LumenApi;
import dev.elifian.chaoslumen.common.api.control.LumenOverride;
import dev.elifian.chaoslumen.common.api.example.LumenExample;
import dev.elifian.chaoslumen.common.api.example.LumenExampleFade;
import dev.elifian.chaoslumen.common.api.pass.LumenModPass;
import dev.elifian.chaoslumen.common.api.pass.LumenPassPoint;
import dev.elifian.chaoslumen.common.api.pass.LumenStage;
import dev.elifian.chaoslumen.common.api.shader.LumenInjectionProvider;
import dev.elifian.chaoslumen.common.api.shader.LumenProgramFamily;
import dev.elifian.chaoslumen.common.api.shader.LumenShaderHook;
import dev.elifian.chaoslumen.common.api.shader.LumenShaderInjection;
import java.time.Duration;
import java.util.Set;

/**
 * Example {@code thermal_vision}: the world is recoloured with a heat palette (dark blue for cold, through red and
 * yellow to white for hot) and mobs glow white-hot. Two pieces work together:
 * <ul>
 *   <li>a {@link LumenInjectionProvider} for the entity families lights entities fully ({@code lumen_uv2} in
 *       {@link LumenShaderHook#VERTEX_BEFORE}) and whitens their colour ({@code lumen_gcolor} in
 *       {@link LumenShaderHook#FRAGMENT_AFTER}), so they come out as the brightest, hottest things on screen;</li>
 *   <li>a {@link LumenModPass#screen screen pass} after the pack's {@code final} program maps the brightness of every
 *       pixel to the heat palette.</li>
 * </ul>
 * Both read {@code example_thermal_Strength}, declared once on the injection: injection uniforms are visible to every
 * program, mod passes included. It fades in and out over 1 s.
 */
public final class LumenExampleThermalVision implements LumenExample {
    private static final String OWNER = "chaoslumen:example_thermal_vision";
    private static final LumenPassPoint AFTER_FINAL = LumenPassPoint.stageEnd(LumenStage.FINAL);
    private static final Set<LumenProgramFamily> ENTITY_FAMILIES =
            Set.of(LumenProgramFamily.ENTITIES, LumenProgramFamily.ENTITIES_TRANSLUCENT);

    private final LumenExampleFade fade = new LumenExampleFade(Duration.ofSeconds(1), this::start, this::stop);
    private final LumenShaderInjection warmEntities = LumenShaderInjection.builder("example_thermal")
            .uniformFloat("Strength", this.fade::strength)
            .hook(LumenShaderHook.VERTEX_BEFORE, ChaosLumen.id("shaders/example/thermal_entities_vertex.glsl"))
            .hook(LumenShaderHook.FRAGMENT_AFTER, ChaosLumen.id("shaders/example/thermal_entities_fragment.glsl"))
            .build();
    private final LumenInjectionProvider entityInjection = new WarmEntities();

    @Override
    public String id() {
        return "thermal_vision";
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
        api.registerUniformProvider(this.warmEntities.uniformProvider());
        api.registerInjectionProvider(this.entityInjection);
        LumenModPass heatPalette = LumenModPass.screen(OWNER, ChaosLumen.id("shaders/example/thermal_vision.fsh"));
        api.programControl().insert(LumenOverride.of(OWNER), AFTER_FINAL, heatPalette);
    }

    private void stop(LumenApi api) {
        api.clearOverrides(OWNER);
        api.unregisterInjectionProvider(this.entityInjection);
        api.unregisterUniformProvider(this.warmEntities.uniformProvider());
    }

    private final class WarmEntities implements LumenInjectionProvider {
        @Override
        public String id() {
            return OWNER;
        }

        @Override
        public Set<LumenProgramFamily> families() {
            return ENTITY_FAMILIES;
        }

        @Override
        public LumenShaderInjection injection(LumenProgramFamily family, boolean isShadowPass) {
            return isShadowPass ? LumenShaderInjection.none() : LumenExampleThermalVision.this.warmEntities;
        }
    }
}
