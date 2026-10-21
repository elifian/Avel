package dev.elifian.avel.neoforge.client;

import dev.elifian.avel.common.profiler.AvelForeignRenderScopes;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;

public final class AvelNeoForgeStageProfiling {
    private AvelNeoForgeStageProfiling() {
    }

//#if MC >= 26.3
    //$$ public static void register() {
        //$$ register(RenderLevelStageEvent.AfterSky.class, "after_sky");
        //$$ register(RenderLevelStageEvent.AfterOpaqueBlocks.class, "after_opaque_blocks");
        //$$ register(RenderLevelStageEvent.AfterOpaqueFeatures.class, "after_opaque_features");
        //$$ register(RenderLevelStageEvent.AfterTranslucentBlocks.class, "after_translucent_blocks");
        //$$ register(RenderLevelStageEvent.AfterTranslucentFeatures.class, "after_translucent_features");
        //$$ register(RenderLevelStageEvent.AfterTranslucentParticles.class, "after_translucent_particles");
        //$$ register(RenderLevelStageEvent.OitTranslucent.class, "oit_translucent");
        //$$ register(RenderLevelStageEvent.AfterWeather.class, "after_weather");
        //$$ register(RenderLevelStageEvent.AfterLevel.class, "after_level");
    //$$ }
//$$
    //$$ private static <T extends RenderLevelStageEvent> void register(Class<T> stage, String name) {
        //$$ NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, true, stage, event -> AvelForeignRenderScopes.beginStage(name));
        //$$ NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, true, stage, event -> AvelForeignRenderScopes.endStage());
    //$$ }
//#else
    public static void register() {
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, true, RenderLevelStageEvent.class,
                event -> AvelForeignRenderScopes.beginStage(event.getStage().toString()));
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, true, RenderLevelStageEvent.class,
                event -> AvelForeignRenderScopes.endStage());
    }
//#endif
}
