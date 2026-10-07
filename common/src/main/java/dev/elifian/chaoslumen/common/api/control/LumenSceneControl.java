package dev.elifian.chaoslumen.common.api.control;

import net.minecraft.resources.ResourceLocation;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * Overrides of {@link LumenSceneValue scene values}. Precedence, duration and fades follow {@link LumenOverride}:
 * numeric values blend from the value below (vanilla/pack, or a lower-priority override) to the override's value by
 * its weight, discrete values switch while the weight is above 0. A setter whose type does not match
 * {@link LumenSceneValue#type()} throws {@link IllegalArgumentException}.
 *
 * <p>Overrides set here apply everywhere; {@link #within(LumenScope)} returns a view whose overrides only apply in a
 * dimension, biome, region or camera fluid, e.g. {@code sceneControl().within(LumenScope.biomeTag(tag)
 * .blending(Duration.ofSeconds(3))).setFloat(override, LumenSceneValue.FOG_END, 24.0f)}.</p>
 *
 * <p>All methods must be called on the render thread. Overrides take effect from the next frame.</p>
 */
public interface LumenSceneControl {
    /** Overrides a {@link LumenSceneValue.Type#FLOAT} value. */
    void setFloat(LumenOverride override, LumenSceneValue value, float data);

    /** Overrides a {@link LumenSceneValue.Type#INT} value. */
    void setInt(LumenOverride override, LumenSceneValue value, int data);

    /** Overrides a {@link LumenSceneValue.Type#VEC3} value; {@code data} is copied. */
    void setVec3(LumenOverride override, LumenSceneValue value, Vector3fc data);

    /** Overrides a {@link LumenSceneValue.Type#TEXTURE} value with a texture location. */
    void setTexture(LumenOverride override, LumenSceneValue value, ResourceLocation texture);

    /**
     * Registers a function evaluated once per frame; {@code supplier} returns {@code null} to pass through (the
     * override then has no effect that frame).
     */
    void setDynamic(LumenOverride override, LumenSceneValue value, LumenSceneSupplier supplier);

    /**
     * Removes {@code owner}'s override of {@code value} (after its fade-out): on this control every scope of it, on a
     * {@link #within} view only that scope's.
     */
    void clear(String owner, LumenSceneValue value);

    /**
     * View of this control whose setters register overrides that only apply while {@code scope} matches the camera,
     * weighted by the scope's transition. Every scope of an owner is a separate override of the value, so an owner may
     * hold one per dimension or biome; they blend in precedence order like overrides of different owners.
     */
    LumenSceneControl within(LumenScope scope);

    /** Whether any override of {@code value} has a weight above 0 this frame. */
    boolean isOverridden(LumenSceneValue value);

    /** Effective float value used for the current frame, overrides included. */
    float currentFloat(LumenSceneValue value);

    /** Effective int value used for the current frame, overrides included. */
    int currentInt(LumenSceneValue value);

    /** Writes the effective vec3 into {@code target} and returns it. */
    Vector3f currentVec3(LumenSceneValue value, Vector3f target);

    /** Overriding texture for the current frame; {@code null} = vanilla's. */
    ResourceLocation currentTexture(LumenSceneValue value);

    /** Per-frame override source for {@link #setDynamic}. */
    @FunctionalInterface
    interface LumenSceneSupplier {
        /**
         * Returns the override for {@code value}: {@code Float}/{@code Number} (float, int), {@code Vector3fc} (vec3),
         * {@code ResourceLocation} (texture), or {@code null} to pass through.
         */
        Object get(LumenSceneValue value, float partialTick);
    }
}
