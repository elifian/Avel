package dev.elifian.chaoslumen.neoforge.client;

import dev.elifian.chaoslumen.common.profiler.LumenForeignRenderScopes;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Times every mod listener of each {@link RenderLevelStageEvent} stage as one profiler scope. */
public final class LumenNeoForgeStageProfiling {
    private LumenNeoForgeStageProfiling() {
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, true, RenderLevelStageEvent.class,
                event -> LumenForeignRenderScopes.beginStage(event.getStage().toString()));
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, true, RenderLevelStageEvent.class,
                event -> LumenForeignRenderScopes.endStage());
    }
}
