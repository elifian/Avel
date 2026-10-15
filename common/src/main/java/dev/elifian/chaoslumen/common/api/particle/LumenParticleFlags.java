package dev.elifian.chaoslumen.common.api.particle;

import dev.elifian.chaoslib.common.api.ChaosApi;
import dev.elifian.chaoslumen.common.api.material.LumenEmission;
import java.util.Objects;

/**
 * Pack rendering flags for one particle type. Builder-style methods return immutable copies.
 *
 * @param emission            self-lighting fed to the pack's emission/bloom channel (LumenEmission.NONE for
 *                            none)
 * @param isUnlit             draws at full brightness, ignoring block and sky light (sparks, magic runes)
 * @param isTranslucentSorted draws with the pack's translucent particle program after deferred lighting, back to front
 *                            from the camera, so overlapping translucent particles blend correctly
 * @param castsShadow         also draws the particles into the pack's shadow map (smoke columns, large debris)
 */
@ChaosApi.Since("0.1.0")
public record LumenParticleFlags(LumenEmission emission, boolean isUnlit, boolean isTranslucentSorted,
        boolean castsShadow) {
    /** Default pack behaviour: lit, unsorted, no shadow, not emissive. */
    public static final LumenParticleFlags NONE = new LumenParticleFlags(LumenEmission.NONE, false, false, false);

    public LumenParticleFlags {
        Objects.requireNonNull(emission, "emission");
    }

    /** Copy that glows with emission. */
    public LumenParticleFlags emissive(LumenEmission emission) {
        return new LumenParticleFlags(emission, this.isUnlit, this.isTranslucentSorted, this.castsShadow);
    }

    /** Copy drawn at full brightness. */
    public LumenParticleFlags unlit() {
        return new LumenParticleFlags(this.emission, true, this.isTranslucentSorted, this.castsShadow);
    }

    /** Copy drawn translucent after deferred lighting, sorted back to front. */
    public LumenParticleFlags translucentSorted() {
        return new LumenParticleFlags(this.emission, this.isUnlit, true, this.castsShadow);
    }

    /** Copy that also draws into the shadow map. */
    public LumenParticleFlags castingShadow() {
        return new LumenParticleFlags(this.emission, this.isUnlit, this.isTranslucentSorted, true);
    }

    public boolean isDefault() {
        return equals(NONE);
    }
}
