package dev.elifian.chaoslumen.common.init;

import dev.elifian.chaoslumen.common.ChaosLumen;
import dev.elifian.chaoslumen.common.api.example.screen.LumenExampleHeatHaze;
import dev.elifian.chaoslumen.common.api.example.screen.LumenExampleLowHealth;
import dev.elifian.chaoslumen.common.api.example.screen.LumenExampleThermalVision;
import dev.elifian.chaoslumen.common.api.example.sky.LumenExampleAurora;
import dev.elifian.chaoslumen.common.api.example.sky.LumenExampleBloodMoon;
import dev.elifian.chaoslumen.common.api.example.sky.LumenExampleEclipse;
import dev.elifian.chaoslumen.common.api.example.terrain.LumenExampleGlowingOres;
import dev.elifian.chaoslumen.common.api.example.terrain.LumenExampleUnderwaterCaustics;
import dev.elifian.chaoslumen.common.api.example.terrain.LumenExampleWindSway;
import dev.elifian.chaoslumen.common.api.example.weather.LumenExampleToxicFog;
import dev.elifian.chaoslumen.common.compat.chaoslib.LumenChaosColoredLight;
import dev.elifian.chaoslumen.common.compat.distanthorizons.LumenDistantHorizonsCompat;
import dev.elifian.chaoslumen.common.runtime.LumenExampleSwitch;
import dev.elifian.chaoslumen.common.runtime.LumenRuntimeManager;

public final class ChaosLumenBootstrap {
    private static boolean clientInitialised;

    private ChaosLumenBootstrap() {
    }

    public static void initClient() {
        if (clientInitialised) {
            return;
        }
        clientInitialised = true;
        ChaosLumen.LOGGER.info("ChaosLumen client bootstrap");
        LumenRuntimeManager.get().initialise();
        LumenChaosColoredLight.register(LumenRuntimeManager.get());
        LumenDistantHorizonsCompat.initialize();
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
    }
}
