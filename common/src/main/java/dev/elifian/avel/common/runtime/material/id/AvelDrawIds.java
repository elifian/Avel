package dev.elifian.avel.common.runtime.material.id;

import dev.elifian.avel.common.api.material.AvelEmission;
import dev.elifian.avel.common.runtime.material.AvelObjectDrawEffects;

public final class AvelDrawIds {
    public static final int NO_ID = 0;

    int entityId = NO_ID;
    int blockEntityId = NO_ID;
    int itemId = NO_ID;
    AvelEmission emission = AvelEmission.NONE;
    AvelObjectDrawEffects objectEffects = AvelObjectDrawEffects.NONE;
    public float motionX;
    public float motionY;
    public float motionZ;

    void clear() {
        this.entityId = NO_ID;
        this.blockEntityId = NO_ID;
        this.itemId = NO_ID;
        this.emission = AvelEmission.NONE;
        this.objectEffects = AvelObjectDrawEffects.NONE;
        clearMotion();
    }

    void clearMotion() {
        this.motionX = 0.0f;
        this.motionY = 0.0f;
        this.motionZ = 0.0f;
    }

    public void copyFrom(AvelDrawIds other) {
        this.entityId = other.entityId;
        this.blockEntityId = other.blockEntityId;
        this.itemId = other.itemId;
        this.emission = other.emission;
        this.objectEffects = other.objectEffects;
        this.motionX = other.motionX;
        this.motionY = other.motionY;
        this.motionZ = other.motionZ;
    }

    void restoreItemIdsFrom(AvelDrawIds saved) {
        this.blockEntityId = saved.blockEntityId;
        this.itemId = saved.itemId;
        this.emission = saved.emission;
    }

    boolean matches(AvelDrawIds other) {
        return this.entityId == other.entityId
                && this.blockEntityId == other.blockEntityId
                && this.itemId == other.itemId
                && this.emission.equals(other.emission)
                && this.objectEffects == other.objectEffects
                && this.motionX == other.motionX
                && this.motionY == other.motionY
                && this.motionZ == other.motionZ;
    }
}
