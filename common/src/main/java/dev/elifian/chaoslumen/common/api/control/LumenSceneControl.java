package dev.elifian.chaoslumen.common.api.control;

import dev.elifian.chaoslib.common.api.ChaosApi;
import net.minecraft.resources.ResourceLocation;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * Overrides scene values shared by vanilla and the pack. Numeric values blend by weight; discrete values switch at
 * nonzero weight, and scoped controls apply only while their camera scope matches.
 */
@ChaosApi.Since("0.1.0")
public interface LumenSceneControl {
    void setFloat(LumenOverride override, LumenSceneValue value, float data);

    void setInt(LumenOverride override, LumenSceneValue value, int data);

    void setVec3(LumenOverride override, LumenSceneValue value, Vector3fc data);

    void setTexture(LumenOverride override, LumenSceneValue value, ResourceLocation texture);

    /**
     * Registers a source evaluated once per frame. Returning null leaves the value below this override unchanged for
     * that frame.
     */
    void setDynamic(LumenOverride override, LumenSceneValue value, LumenSceneSupplier supplier);

    /**
     * Removes an owner's override after its fade-out. A scoped control clears only its own scope; the root control
     * clears every scope for that owner and value.
     */
    void clear(String owner, LumenSceneValue value);

    /** Restricts subsequent overrides to one camera scope. */
    LumenSceneControl within(LumenScope scope);

    boolean isOverridden(LumenSceneValue value);

    float currentFloat(LumenSceneValue value);

    int currentInt(LumenSceneValue value);

    /** Writes the effective vec3 into target and returns it. */
    Vector3f currentVec3(LumenSceneValue value, Vector3f target);

    /** Overriding texture for the current frame; null = vanilla's. */
    ResourceLocation currentTexture(LumenSceneValue value);

    /** Supplies an override value once per frame. */
    @FunctionalInterface
    interface LumenSceneSupplier {
        /**
         * Returns the override for value: Float/Number (float, int), Vector3fc (vec3),
         * ResourceLocation (texture), or null to pass through.
         */
        Object get(LumenSceneValue value, float partialTick);
    }
}
