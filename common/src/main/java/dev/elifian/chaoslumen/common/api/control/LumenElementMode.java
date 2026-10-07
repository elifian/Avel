package dev.elifian.chaoslumen.common.api.control;

/**
 * Who renders a {@link LumenSkyElement}. Set through {@link LumenElementControl}; without an override every element is
 * {@link #PACK}. Without an active shader pack the vanilla renderer draws everything: {@link #HIDDEN} still hides an
 * element and {@link #MOD} still replaces it, {@link #PACK} and {@link #VANILLA} are the same.
 */
public enum LumenElementMode {
    /** Vanilla's draw is routed to the pack's program ({@code gbuffers_skybasic}, {@code gbuffers_clouds}, …). */
    PACK,
    /**
     * Vanilla's draw, including every change other mods make to it through mixins or custom sky renderers, is drawn
     * with the vanilla shader and kept away from the pack's programs, so deferred/composite code cannot overwrite it.
     * Sky elements ({@link LumenSkyElement#isInSky()}) are drawn into ChaosLumen's sky override buffer, which is
     * composited over the pack's final image wherever the scene depth is the far plane (sky pixels); clouds and
     * weather are drawn after the pack's final pass, depth-tested against the scene.
     */
    VANILLA,
    /**
     * Vanilla's draw is skipped and the mod's {@link LumenElementRenderer} draws instead, either through the pack's
     * program for the element (pack-shaded) or like {@link #VANILLA} (untouched by the pack).
     */
    MOD,
    /** Nothing is drawn, and pack programs discard fragments of the element's draws. */
    HIDDEN
}
