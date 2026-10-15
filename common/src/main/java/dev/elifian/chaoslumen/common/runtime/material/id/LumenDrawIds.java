package dev.elifian.chaoslumen.common.runtime.material.id;

import dev.elifian.chaoslumen.common.api.material.LumenEmission;
import dev.elifian.chaoslumen.common.runtime.material.LumenObjectDrawEffects;

public final class LumenDrawIds {
    public static final int NO_ID = 0;

    int entityId = NO_ID;
    int blockEntityId = NO_ID;
    int itemId = NO_ID;
    LumenEmission emission = LumenEmission.NONE;
    LumenObjectDrawEffects objectEffects = LumenObjectDrawEffects.NONE;
    public float motionX;
    public float motionY;
    public float motionZ;

    void clear() {
        this.entityId = NO_ID;
        this.blockEntityId = NO_ID;
        this.itemId = NO_ID;
        this.emission = LumenEmission.NONE;
        this.objectEffects = LumenObjectDrawEffects.NONE;
        clearMotion();
    }

    void clearMotion() {
        this.motionX = 0.0f;
        this.motionY = 0.0f;
        this.motionZ = 0.0f;
    }

    public void copyFrom(LumenDrawIds other) {
        this.entityId = other.entityId;
        this.blockEntityId = other.blockEntityId;
        this.itemId = other.itemId;
        this.emission = other.emission;
        this.objectEffects = other.objectEffects;
        this.motionX = other.motionX;
        this.motionY = other.motionY;
        this.motionZ = other.motionZ;
    }

    void restoreItemIdsFrom(LumenDrawIds saved) {
        this.blockEntityId = saved.blockEntityId;
        this.itemId = saved.itemId;
        this.emission = saved.emission;
    }

    boolean matches(LumenDrawIds other) {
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
