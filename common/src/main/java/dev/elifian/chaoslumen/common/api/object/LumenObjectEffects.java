package dev.elifian.chaoslumen.common.api.object;

import dev.elifian.chaoslib.common.api.ChaosApi;
import dev.elifian.chaoslumen.common.api.control.LumenOverride;

/**
 * Applies pack-compatible glow, outline, and dissolve effects to entities and block entities. The first effect
 * installs the shared shader injection and rebuilds the pack's programs in the background.
 */
@ChaosApi.Since("0.1.0")
public interface LumenObjectEffects {
    /** Applies effect to target; replaces the owner's previous effect of the same kind there. */
    void apply(LumenOverride override, LumenObjectTarget target, LumenObjectEffect effect);

    /** Removes owner's effect of kind from target, fading out over the override's fade-out. */
    void remove(String owner, LumenObjectTarget target, LumenObjectEffect.Kind kind);

    boolean isApplied(LumenObjectTarget target, LumenObjectEffect.Kind kind);
}
