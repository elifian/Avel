package dev.elifian.chaoslumen.common.compat.chaoslib;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.elifian.chaoslumen.common.api.shader.LumenInjectionProvider;
import dev.elifian.chaoslumen.common.api.shader.LumenProgramFamily;
import dev.elifian.chaoslumen.common.api.shader.LumenShaderInjection;
import dev.elifian.chaoslumen.common.runtime.control.override.LumenFamilyInjections;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class LumenChaosColoredLightTest {
    private final LumenChaosColoredLight coloredLight = coloredLight(true);
    private final LumenShaderInjection tint = this.coloredLight.injection(LumenProgramFamily.TERRAIN, false);

    @Test
    void terrainTinted() {
        LumenFamilyInjections injections = new LumenFamilyInjections(List.of(this.coloredLight));

        assertEquals(List.of(this.tint), injections.get(LumenProgramFamily.TERRAIN, false));
    }

    @Test
    void entitiesTinted() {
        LumenFamilyInjections injections = new LumenFamilyInjections(List.of(this.coloredLight));

        assertEquals(List.of(this.tint), injections.get(LumenProgramFamily.ENTITIES_TRANSLUCENT, false));
    }

    @Test
    void shadowSkipped() {
        LumenFamilyInjections injections = new LumenFamilyInjections(List.of(this.coloredLight));

        assertTrue(injections.get(LumenProgramFamily.TERRAIN, true).isEmpty());
    }

    @Test
    void cloudsSkipped() {
        LumenFamilyInjections injections = new LumenFamilyInjections(List.of(this.coloredLight));

        assertTrue(injections.get(LumenProgramFamily.CLOUDS, false).isEmpty());
    }

    @Test
    void unsupportedVolume() {
        LumenFamilyInjections injections = new LumenFamilyInjections(List.of(coloredLight(false)));

        assertTrue(injections.get(LumenProgramFamily.TERRAIN, false).isEmpty());
    }

    @Test
    void providerOrder() {
        LumenShaderInjection other = LumenShaderInjection.builder("othermod").declarationSource("float other_value;").build();
        LumenInjectionProvider linesAndTerrain = new LumenInjectionProvider() {
            @Override
            public String id() {
                return "othermod";
            }

            @Override
            public Set<LumenProgramFamily> families() {
                return Set.of(LumenProgramFamily.LINES, LumenProgramFamily.TERRAIN);
            }

            @Override
            public LumenShaderInjection injection(LumenProgramFamily family, boolean isShadowPass) {
                return other;
            }
        };
        LumenFamilyInjections injections = new LumenFamilyInjections(List.of(linesAndTerrain, this.coloredLight));

        assertEquals(List.of(other, this.tint), injections.get(LumenProgramFamily.TERRAIN, false));
        assertEquals(List.of(other), injections.get(LumenProgramFamily.LINES, false));
    }

    private static LumenChaosColoredLight coloredLight(boolean isColorVolumeSupported) {
        return new LumenChaosColoredLight(new LumenChaosColorVolume(), () -> isColorVolumeSupported, () -> false);
    }
}
