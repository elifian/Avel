package dev.elifian.chaoslumen.common.init;

import dev.elifian.chaoslumen.common.ChaosLumen;
import dev.elifian.chaoslumen.common.api.example.menu.LumenExampleMenuStyle;
import dev.elifian.chaoslumen.common.api.example.screen.LumenExampleHeatHaze;
import dev.elifian.chaoslumen.common.api.example.screen.LumenExampleLowHealth;
import dev.elifian.chaoslumen.common.api.example.screen.LumenExampleSoftGlow;
import dev.elifian.chaoslumen.common.api.example.screen.LumenExampleThermalVision;
import dev.elifian.chaoslumen.common.api.example.sky.LumenExampleAurora;
import dev.elifian.chaoslumen.common.api.example.sky.LumenExampleBloodMoon;
import dev.elifian.chaoslumen.common.api.example.sky.LumenExampleEclipse;
import dev.elifian.chaoslumen.common.api.example.terrain.LumenExampleFloatingSection;
import dev.elifian.chaoslumen.common.api.example.terrain.LumenExampleGlowingOres;
import dev.elifian.chaoslumen.common.api.example.terrain.LumenExampleUnderwaterCaustics;
import dev.elifian.chaoslumen.common.api.example.terrain.LumenExampleWindSway;
import dev.elifian.chaoslumen.common.api.example.weather.LumenExampleToxicFog;
import dev.elifian.chaoslumen.common.compat.chaoslib.LumenChaosColoredLight;
import dev.elifian.chaoslumen.common.compat.chaoslib.LumenChaosLib;
import dev.elifian.chaoslumen.common.compat.chaoslib.LumenChaosShaderPackRenderer;
import dev.elifian.chaoslumen.common.compat.distanthorizons.LumenDistantHorizons;
import dev.elifian.chaoslumen.common.runtime.LumenRuntimeManager;
import dev.elifian.chaoslumen.common.runtime.pack.LumenExampleSwitch;

public final class ChaosLumenBootstrap {
    private static boolean isClientInitialised;

    private ChaosLumenBootstrap() {
    }

    public static void initClient() {
        if (isClientInitialised) {
            return;
        }
        isClientInitialised = true;
        ChaosLumen.LOGGER.info("ChaosLumen client bootstrap");
        LumenDistantHorizons.register(LumenRuntimeManager.get());
        LumenRuntimeManager.get().initialise();
        if (LumenChaosLib.isPresent()) {
            LumenChaosColoredLight.register(LumenRuntimeManager.get());
            LumenChaosShaderPackRenderer.register(LumenRuntimeManager.get().gbuffer());
        }
        registerExamples(LumenRuntimeManager.get().examples());
    }

    private static void registerExamples(LumenExampleSwitch examples) {
        examples.register(new LumenExampleBloodMoon());
        examples.register(new LumenExampleLowHealth());
        examples.register(new LumenExampleToxicFog());
        examples.register(new LumenExampleEclipse());
        examples.register(new LumenExampleAurora());
        examples.register(new LumenExampleThermalVision());
        examples.register(new LumenExampleHeatHaze());
        examples.register(new LumenExampleGlowingOres());
        examples.register(new LumenExampleWindSway());
        examples.register(new LumenExampleUnderwaterCaustics());
        examples.register(new LumenExampleFloatingSection());
        examples.register(new LumenExampleSoftGlow());
        examples.register(new LumenExampleMenuStyle());
    }
}
