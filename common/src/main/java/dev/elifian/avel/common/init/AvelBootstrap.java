package dev.elifian.avel.common.init;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.AvelChaosLib;
import dev.elifian.avel.common.api.example.menu.AvelExampleMenuStyle;
import dev.elifian.avel.common.api.example.screen.AvelExampleHeatHaze;
import dev.elifian.avel.common.api.example.screen.AvelExampleLowHealth;
import dev.elifian.avel.common.api.example.screen.AvelExampleSoftGlow;
import dev.elifian.avel.common.api.example.screen.AvelExampleThermalVision;
import dev.elifian.avel.common.api.example.sky.AvelExampleAurora;
import dev.elifian.avel.common.api.example.sky.AvelExampleBloodMoon;
import dev.elifian.avel.common.api.example.sky.AvelExampleEclipse;
import dev.elifian.avel.common.api.example.terrain.AvelExampleFloatingSection;
import dev.elifian.avel.common.api.example.terrain.AvelExampleGlowingOres;
import dev.elifian.avel.common.api.example.terrain.AvelExampleUnderwaterCaustics;
import dev.elifian.avel.common.api.example.terrain.AvelExampleWindSway;
import dev.elifian.avel.common.api.example.weather.AvelExampleToxicFog;
import dev.elifian.avel.common.compat.chaoslib.AvelChaosColoredLight;
import dev.elifian.avel.common.compat.distanthorizons.AvelDistantHorizons;
import dev.elifian.avel.common.compat.sodium.AvelSodiumCompat;
import dev.elifian.avel.common.compat.sodium.AvelSodiumTerrainBackend;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.avel.common.runtime.host.AvelWorld;
import dev.elifian.avel.common.runtime.pack.AvelExampleSwitch;
//#if MC >= 26.3
//$$ import dev.elifian.avel.common.compat.chaoslib.AvelChaosUnshadedMeshes;
//#else
import dev.elifian.avel.common.compat.chaoslib.AvelChaosShaderPackRenderer;
//#endif

public final class AvelBootstrap {
    private static boolean isClientInitialised;

    private AvelBootstrap() {
    }

    public static void initClient() {
        if (isClientInitialised) return;
        isClientInitialised = true;
        Avel.LOGGER.info("Avel client bootstrap");
        if (AvelSodiumCompat.isSodiumPresent()) AvelWorld.installTerrainBackend(new AvelSodiumTerrainBackend());
        AvelDistantHorizons.register(AvelRuntimeManager.get());
        AvelRuntimeManager.get().initialise();
        if (AvelChaosLib.isPresent()) {
            AvelChaosColoredLight.register(AvelRuntimeManager.get());
//#if MC >= 26.3
            //$$ AvelChaosUnshadedMeshes.register();
//#else
            AvelChaosShaderPackRenderer.register(AvelRuntimeManager.get().gbuffer());
//#endif
        }
        registerExamples(AvelRuntimeManager.get().examples());
    }

    private static void registerExamples(AvelExampleSwitch examples) {
        examples.register(new AvelExampleBloodMoon());
        examples.register(new AvelExampleLowHealth());
        examples.register(new AvelExampleToxicFog());
        examples.register(new AvelExampleEclipse());
        examples.register(new AvelExampleAurora());
        examples.register(new AvelExampleThermalVision());
        examples.register(new AvelExampleHeatHaze());
        examples.register(new AvelExampleGlowingOres());
        examples.register(new AvelExampleWindSway());
        examples.register(new AvelExampleUnderwaterCaustics());
        examples.register(new AvelExampleFloatingSection());
        examples.register(new AvelExampleSoftGlow());
        examples.register(new AvelExampleMenuStyle());
    }
}
