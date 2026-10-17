package dev.elifian.avel.common.api.example.screen;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.api.AvelApi;
import dev.elifian.avel.common.api.control.AvelOverride;
import dev.elifian.avel.common.api.example.AvelExample;
import dev.elifian.avel.common.api.example.AvelExampleFade;
import dev.elifian.avel.common.api.pass.AvelModPass;
import dev.elifian.avel.common.api.pass.AvelPassPoint;
import dev.elifian.avel.common.api.pass.AvelStage;
import dev.elifian.avel.common.api.shader.AvelInjectionProvider;
import dev.elifian.avel.common.api.shader.AvelProgramFamily;
import dev.elifian.avel.common.api.shader.AvelShaderHook;
import dev.elifian.avel.common.api.shader.AvelShaderInjection;
import java.time.Duration;
import java.util.Set;

public final class AvelExampleThermalVision implements AvelExample {
    private static final String OWNER = "avel:example_thermal_vision";
    private static final AvelPassPoint AFTER_FINAL = AvelPassPoint.stageEnd(AvelStage.FINAL);
    private static final Set<AvelProgramFamily> ENTITY_FAMILIES =
            Set.of(AvelProgramFamily.ENTITIES, AvelProgramFamily.ENTITIES_TRANSLUCENT);

    private final AvelExampleFade fade = new AvelExampleFade(Duration.ofSeconds(1), this::start, this::stop);
    private final AvelShaderInjection warmEntities = AvelShaderInjection.builder("example_thermal")
            .uniformFloat("Strength", this.fade::strength)
            .hook(AvelShaderHook.VERTEX_BEFORE, Avel.id("shaders/example/thermal_entities_vertex.glsl"))
            .hook(AvelShaderHook.FRAGMENT_AFTER, Avel.id("shaders/example/thermal_entities_fragment.glsl"))
            .build();
    private final AvelInjectionProvider entityInjection = new WarmEntities();

    @Override
    public String id() {
        return "thermal_vision";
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
        api.registerUniformProvider(this.warmEntities.uniformProvider());
        api.registerInjectionProvider(this.entityInjection);
        AvelModPass heatPalette = AvelModPass.screen(OWNER, Avel.id("shaders/example/thermal_vision.fsh"));
        api.programControl().insert(AvelOverride.of(OWNER), AFTER_FINAL, heatPalette);
    }

    private void stop(AvelApi api) {
        api.clearOverrides(OWNER);
        api.unregisterInjectionProvider(this.entityInjection);
        api.unregisterUniformProvider(this.warmEntities.uniformProvider());
    }

    private final class WarmEntities implements AvelInjectionProvider {
        @Override
        public String id() {
            return OWNER;
        }

        @Override
        public Set<AvelProgramFamily> families() {
            return ENTITY_FAMILIES;
        }

        @Override
        public AvelShaderInjection injection(AvelProgramFamily family, boolean isShadowPass) {
            return isShadowPass ? AvelShaderInjection.none() : AvelExampleThermalVision.this.warmEntities;
        }
    }
}
