package dev.elifian.chaoslumen.common.api.control;

import dev.elifian.chaoslib.common.api.ChaosApi;

/**
 * Selects the renderer for a sky element. Without a pack, HIDDEN and MOD still apply while PACK and VANILLA both use
 * vanilla rendering.
 */
@ChaosApi.Since("0.1.0")
public enum LumenElementMode {
    /** Vanilla's draw is routed to the pack's program (gbuffers_skybasic, gbuffers_clouds, …). */
    PACK,
    /**
     * Keeps vanilla or modded sky draws outside pack programs. Sky output is composited over the pack; clouds and
     * weather draw after its final pass.
     */
    VANILLA,
    /**
     * Vanilla's draw is skipped and the mod's LumenElementRenderer draws instead, either through the pack's
     * program for the element (pack-shaded) or like VANILLA (untouched by the pack).
     */
    MOD,
    /** Nothing is drawn, and pack programs discard fragments of the element's draws. */
    HIDDEN
}
