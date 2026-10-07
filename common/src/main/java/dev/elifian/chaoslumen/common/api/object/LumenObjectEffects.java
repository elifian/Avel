package dev.elifian.chaoslumen.common.api.object;

import dev.elifian.chaoslumen.common.api.control.LumenOverride;

/**
 * Per-object glow, outline and dissolve for entities and block entities, drawn by the active pack's own programs
 * (G-buffer aware through the {@code SURFACE} hook), so they replace custom per-entity core shaders that a shader pack
 * would otherwise drop. The first effect added makes ChaosLumen inject its object-effect code and reload the pack once.
 *
 * <p>All methods must be called on the render thread. Players can block owners in the Mod Overrides screen like every
 * other override; {@code LumenApi.clearOverrides(owner)} also removes the owner's object effects.</p>
 */
public interface LumenObjectEffects {
    /** Applies {@code effect} to {@code target}; replaces the owner's previous effect of the same kind there. */
    void apply(LumenOverride override, LumenObjectTarget target, LumenObjectEffect effect);

    /** Removes {@code owner}'s effect of {@code kind} from {@code target}, fading out over the override's fade-out. */
    void remove(String owner, LumenObjectTarget target, LumenObjectEffect.Kind kind);

    /** Whether some effect of {@code kind} currently shows on {@code target}, whoever applied it. */
    boolean isApplied(LumenObjectTarget target, LumenObjectEffect.Kind kind);
}
