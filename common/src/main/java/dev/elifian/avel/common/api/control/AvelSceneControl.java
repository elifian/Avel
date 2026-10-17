package dev.elifian.avel.common.api.control;

import dev.elifian.chaoslib.common.api.ChaosApi;
import net.minecraft.resources.ResourceLocation;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * Overrides scene values shared by vanilla and the pack. Numeric values blend by weight; discrete values switch at
 * nonzero weight, and scoped controls apply only while their camera scope matches.
 */
@ChaosApi.Since("0.1.0")
public interface AvelSceneControl {
    void setFloat(AvelOverride override, AvelSceneValue value, float data);

    void setInt(AvelOverride override, AvelSceneValue value, int data);

    void setVec3(AvelOverride override, AvelSceneValue value, Vector3fc data);

    void setTexture(AvelOverride override, AvelSceneValue value, ResourceLocation texture);

    /**
     * Registers a source evaluated once per frame. Returning null leaves the value below this override unchanged for
     * that frame.
     */
    void setDynamic(AvelOverride override, AvelSceneValue value, AvelSceneSupplier supplier);

    /**
     * Removes an owner's override after its fade-out. A scoped control clears only its own scope; the root control
     * clears every scope for that owner and value.
     */
    void clear(String owner, AvelSceneValue value);

    /** Restricts subsequent overrides to one camera scope. */
    AvelSceneControl within(AvelScope scope);

    boolean isOverridden(AvelSceneValue value);

    float currentFloat(AvelSceneValue value);

    int currentInt(AvelSceneValue value);

    /** Writes the effective vec3 into target and returns it. */
    Vector3f currentVec3(AvelSceneValue value, Vector3f target);

    /** Overriding texture for the current frame; null = vanilla's. */
    ResourceLocation currentTexture(AvelSceneValue value);

    /** Supplies an override value once per frame. */
    @FunctionalInterface
    interface AvelSceneSupplier {
        /**
         * Returns the override for value: Float/Number (float, int), Vector3fc (vec3),
         * ResourceLocation (texture), or null to pass through.
         */
        Object get(AvelSceneValue value, float partialTick);
    }
}
