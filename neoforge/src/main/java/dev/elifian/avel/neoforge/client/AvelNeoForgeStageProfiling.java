package dev.elifian.avel.neoforge.client;

import dev.elifian.avel.common.profiler.AvelForeignRenderScopes;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;

public final class AvelNeoForgeStageProfiling {
    private AvelNeoForgeStageProfiling() {
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, true, RenderLevelStageEvent.class,
                event -> AvelForeignRenderScopes.beginStage(event.getStage().toString()));
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, true, RenderLevelStageEvent.class,
                event -> AvelForeignRenderScopes.endStage());
    }
}
