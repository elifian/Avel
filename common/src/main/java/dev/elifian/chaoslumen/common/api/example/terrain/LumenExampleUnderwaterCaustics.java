package dev.elifian.chaoslumen.common.api.example.terrain;

import dev.elifian.chaoslumen.common.ChaosLumen;
import dev.elifian.chaoslumen.common.api.LumenApi;
import dev.elifian.chaoslumen.common.api.example.LumenExample;
import dev.elifian.chaoslumen.common.api.example.LumenExampleFade;
import dev.elifian.chaoslumen.common.api.shader.LumenInjectionProvider;
import dev.elifian.chaoslumen.common.api.shader.LumenProgramFamily;
import dev.elifian.chaoslumen.common.api.shader.LumenShaderHook;
import dev.elifian.chaoslumen.common.api.shader.LumenShaderInjection;
import dev.elifian.chaoslumen.common.api.shader.LumenVaryingType;
import java.time.Duration;
import java.util.Set;

/**
 * Example {@code underwater_caustics}: while the camera is under water, bright rippling light patterns run over the
 * terrain and the water surfaces, like sunlight focused by waves. One injection for the
 * {@link LumenProgramFamily#TERRAIN terrain} and {@link LumenProgramFamily#WATER water} families passes the world
 * position from its vertex hook to its fragment hook in a varying; the fragment hook brightens {@code lumen_gcolor} by
 * an animated pattern when the standard {@code isEyeInWater} uniform says the camera is in water. Works with every
 * pack.
 */
public final class LumenExampleUnderwaterCaustics implements LumenExample {
    private final LumenExampleFade fade = new LumenExampleFade(Duration.ofSeconds(2), this::start, this::stop);
    private final LumenShaderInjection caustics = LumenShaderInjection.builder("example_caustics")
            .uniformFloat("Strength", this.fade::strength)
            .varying("example_caustics_worldPosition", LumenVaryingType.VEC3)
            .declarations(ChaosLumen.id("shaders/example/underwater_caustics_functions.glsl"))
            .hook(LumenShaderHook.VERTEX_BEFORE, ChaosLumen.id("shaders/example/underwater_caustics_vertex.glsl"))
            .hook(LumenShaderHook.FRAGMENT_AFTER, ChaosLumen.id("shaders/example/underwater_caustics_fragment.glsl"))
            .build();
    private final LumenInjectionProvider underwaterSurfaces = new UnderwaterSurfaces();

    @Override
    public String id() {
        return "underwater_caustics";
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
        api.registerUniformProvider(this.caustics.uniformProvider());
        api.registerInjectionProvider(this.underwaterSurfaces);
    }

    private void stop(LumenApi api) {
        api.unregisterInjectionProvider(this.underwaterSurfaces);
        api.unregisterUniformProvider(this.caustics.uniformProvider());
    }

    private final class UnderwaterSurfaces implements LumenInjectionProvider {
        @Override
        public String id() {
            return "chaoslumen:example_underwater_caustics";
        }

        @Override
        public Set<LumenProgramFamily> families() {
            return Set.of(LumenProgramFamily.TERRAIN, LumenProgramFamily.WATER);
        }

        @Override
        public LumenShaderInjection injection(LumenProgramFamily family, boolean isShadowPass) {
            return isShadowPass ? LumenShaderInjection.none() : LumenExampleUnderwaterCaustics.this.caustics;
        }
    }
}
