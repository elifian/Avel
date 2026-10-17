package dev.elifian.avel.common.compat.chaoslib;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.elifian.avel.common.api.shader.AvelInjectionProvider;
import dev.elifian.avel.common.api.shader.AvelProgramFamily;
import dev.elifian.avel.common.api.shader.AvelShaderInjection;
import dev.elifian.avel.common.runtime.control.override.AvelFamilyInjections;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class AvelChaosColoredLightTest {
    private final AvelChaosColoredLight coloredLight = coloredLight(true);
    private final AvelShaderInjection tint = this.coloredLight.injection(AvelProgramFamily.TERRAIN, false);

    @Test
    void terrainTinted() {
        AvelFamilyInjections injections = new AvelFamilyInjections(List.of(this.coloredLight));

        assertEquals(List.of(this.tint), injections.get(AvelProgramFamily.TERRAIN, false));
    }

    @Test
    void entitiesTinted() {
        AvelFamilyInjections injections = new AvelFamilyInjections(List.of(this.coloredLight));

        assertEquals(List.of(this.tint), injections.get(AvelProgramFamily.ENTITIES_TRANSLUCENT, false));
    }

    @Test
    void shadowSkipped() {
        AvelFamilyInjections injections = new AvelFamilyInjections(List.of(this.coloredLight));

        assertTrue(injections.get(AvelProgramFamily.TERRAIN, true).isEmpty());
    }

    @Test
    void cloudsSkipped() {
        AvelFamilyInjections injections = new AvelFamilyInjections(List.of(this.coloredLight));

        assertTrue(injections.get(AvelProgramFamily.CLOUDS, false).isEmpty());
    }

    @Test
    void unsupportedVolume() {
        AvelFamilyInjections injections = new AvelFamilyInjections(List.of(coloredLight(false)));

        assertTrue(injections.get(AvelProgramFamily.TERRAIN, false).isEmpty());
    }

    @Test
    void providerOrder() {
        AvelShaderInjection other = AvelShaderInjection.builder("othermod").declarationSource("float other_value;").build();
        AvelInjectionProvider linesAndTerrain = new AvelInjectionProvider() {
            @Override
            public String id() {
                return "othermod";
            }

            @Override
            public Set<AvelProgramFamily> families() {
                return Set.of(AvelProgramFamily.LINES, AvelProgramFamily.TERRAIN);
            }

            @Override
            public AvelShaderInjection injection(AvelProgramFamily family, boolean isShadowPass) {
                return other;
            }
        };
        AvelFamilyInjections injections = new AvelFamilyInjections(List.of(linesAndTerrain, this.coloredLight));

        assertEquals(List.of(other, this.tint), injections.get(AvelProgramFamily.TERRAIN, false));
        assertEquals(List.of(other), injections.get(AvelProgramFamily.LINES, false));
    }

    private static AvelChaosColoredLight coloredLight(boolean isColorVolumeSupported) {
        return new AvelChaosColoredLight(new AvelChaosColorVolume(), () -> isColorVolumeSupported, () -> false);
    }
}
