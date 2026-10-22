package dev.elifian.avel.common.api.object;

import dev.elifian.avel.common.api.control.AvelOverride;
import dev.elifian.chaoslib.common.api.ChaosApi;

/**
 * Applies pack-compatible glow, outline, and dissolve effects to entities and block entities. The first effect
 * installs the shared shader injection and rebuilds the pack's programs in the background.
 */
@ChaosApi.Since("0.1.0")
public interface AvelObjectEffects {
    /** Applies effect to target; replaces the owner's previous effect of the same kind there. */
    void apply(AvelOverride override, AvelObjectTarget target, AvelObjectEffect effect);

    /** Removes owner's effect of kind from target, fading out over the override's fade-out. */
    void remove(String owner, AvelObjectTarget target, AvelObjectEffect.Kind kind);

    boolean isApplied(AvelObjectTarget target, AvelObjectEffect.Kind kind);
}
