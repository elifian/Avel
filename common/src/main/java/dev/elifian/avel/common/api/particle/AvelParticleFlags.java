package dev.elifian.avel.common.api.particle;

import dev.elifian.chaoslib.common.api.ChaosApi;
import dev.elifian.avel.common.api.material.AvelEmission;
import java.util.Objects;

/**
 * Pack rendering flags for one particle type. Builder-style methods return immutable copies.
 *
 * @param emission            self-lighting fed to the pack's emission/bloom channel (AvelEmission.NONE for
 *                            none)
 * @param isUnlit             draws at full brightness, ignoring block and sky light (sparks, magic runes)
 * @param isTranslucentSorted draws with the pack's translucent particle program after deferred lighting, back to front
 *                            from the camera, so overlapping translucent particles blend correctly
 * @param castsShadow         also draws the particles into the pack's shadow map (smoke columns, large debris)
 */
@ChaosApi.Since("0.1.0")
public record AvelParticleFlags(AvelEmission emission, boolean isUnlit, boolean isTranslucentSorted,
        boolean castsShadow) {
    /** Default pack behaviour: lit, unsorted, no shadow, not emissive. */
    public static final AvelParticleFlags NONE = new AvelParticleFlags(AvelEmission.NONE, false, false, false);

    public AvelParticleFlags {
        Objects.requireNonNull(emission, "emission");
    }

    /** Copy that glows with emission. */
    public AvelParticleFlags emissive(AvelEmission emission) {
        return new AvelParticleFlags(emission, this.isUnlit, this.isTranslucentSorted, this.castsShadow);
    }

    /** Copy drawn at full brightness. */
    public AvelParticleFlags unlit() {
        return new AvelParticleFlags(this.emission, true, this.isTranslucentSorted, this.castsShadow);
    }

    /** Copy drawn translucent after deferred lighting, sorted back to front. */
    public AvelParticleFlags translucentSorted() {
        return new AvelParticleFlags(this.emission, this.isUnlit, true, this.castsShadow);
    }

    /** Copy that also draws into the shadow map. */
    public AvelParticleFlags castingShadow() {
        return new AvelParticleFlags(this.emission, this.isUnlit, this.isTranslucentSorted, true);
    }

    public boolean isDefault() {
        return equals(NONE);
    }
}
