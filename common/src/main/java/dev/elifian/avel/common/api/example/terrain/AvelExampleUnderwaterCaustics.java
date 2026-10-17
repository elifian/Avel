package dev.elifian.avel.common.api.example.terrain;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.api.AvelApi;
import dev.elifian.avel.common.api.example.AvelExample;
import dev.elifian.avel.common.api.example.AvelExampleFade;
import dev.elifian.avel.common.api.shader.AvelInjectionProvider;
import dev.elifian.avel.common.api.shader.AvelProgramFamily;
import dev.elifian.avel.common.api.shader.AvelShaderHook;
import dev.elifian.avel.common.api.shader.AvelShaderInjection;
import dev.elifian.avel.common.api.shader.AvelVaryingType;
import java.time.Duration;
import java.util.Set;

public final class AvelExampleUnderwaterCaustics implements AvelExample {
    private final AvelExampleFade fade = new AvelExampleFade(Duration.ofSeconds(2), this::start, this::stop);
    private final AvelShaderInjection caustics = AvelShaderInjection.builder("example_caustics")
            .uniformFloat("Strength", this.fade::strength)
            .varying("example_caustics_worldPosition", AvelVaryingType.VEC3)
            .declarations(Avel.id("shaders/example/underwater_caustics_functions.glsl"))
            .hook(AvelShaderHook.VERTEX_BEFORE, Avel.id("shaders/example/underwater_caustics_vertex.glsl"))
            .hook(AvelShaderHook.FRAGMENT_AFTER, Avel.id("shaders/example/underwater_caustics_fragment.glsl"))
            .build();
    private final AvelInjectionProvider underwaterSurfaces = new UnderwaterSurfaces();

    @Override
    public String id() {
        return "underwater_caustics";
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
        api.registerUniformProvider(this.caustics.uniformProvider());
        api.registerInjectionProvider(this.underwaterSurfaces);
    }

    private void stop(AvelApi api) {
        api.unregisterInjectionProvider(this.underwaterSurfaces);
        api.unregisterUniformProvider(this.caustics.uniformProvider());
    }

    private final class UnderwaterSurfaces implements AvelInjectionProvider {
        @Override
        public String id() {
            return "avel:example_underwater_caustics";
        }

        @Override
        public Set<AvelProgramFamily> families() {
            return Set.of(AvelProgramFamily.TERRAIN, AvelProgramFamily.WATER);
        }

        @Override
        public AvelShaderInjection injection(AvelProgramFamily family, boolean isShadowPass) {
            return isShadowPass ? AvelShaderInjection.none() : AvelExampleUnderwaterCaustics.this.caustics;
        }
    }
}
