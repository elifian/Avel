package dev.elifian.chaoslumen.common.api.example;

import dev.elifian.chaoslumen.common.api.LumenApi;

/**
 * An API example shipped with ChaosLumen. Every example is created at start-up but stays inert (no overrides,
 * listeners, providers or uniforms) until the player enables it in the <i>Mod Overrides</i> screen; the choice is
 * stored in {@code config/chaoslumen/chaoslumen-client.json5} under {@code examples}.
 *
 * <p>An enabled example only runs while a shader pack is active: ChaosLumen calls {@link #enable} once a pack is
 * loaded and {@link #disable} when it unloads (shaders turned off, no pack selected, the pack failed to load) or the
 * player switches the example off. Reloading the pack or switching to another one keeps a running example running.
 * Without a pack the toggle stays visible and stored, and the example starts with the next pack.</p>
 */
public interface LumenExample {
    /**
     * Toggle name, stored in the config and shown as {@code chaoslumen.example.<id>} in the <i>Mod Overrides</i>
     * screen.
     */
    String id();

    /**
     * Starts the example: registers its listeners, providers and overrides. Called when the example is switched on
     * while a pack is active, or when a pack becomes active while it is switched on.
     */
    void enable(LumenApi api);

    /**
     * Stops the example and undoes everything {@link #enable} did, so the game looks as if it never ran. Called when
     * the example is switched off or the pack unloads; after an unload, fades started here run out on vanilla
     * rendering.
     */
    void disable(LumenApi api);
}
