package dev.elifian.chaoslumen.common.runtime.pack;

public record LumenLoadingStatus(Stage stage, int completedUnits, int totalUnits) {
    static final LumenLoadingStatus LOADING_PACK = new LumenLoadingStatus(Stage.LOADING_PACK, 0, 0);
    static final LumenLoadingStatus CREATING_RESOURCES = new LumenLoadingStatus(Stage.CREATING_RESOURCES, 0, 0);
    static final LumenLoadingStatus COMPILING_SHADERS = new LumenLoadingStatus(Stage.COMPILING_SHADERS, 0, 0);

    public boolean isCounted() {
        return this.totalUnits > 0;
    }

    public float completedFraction() {
        return isCounted() ? Math.min(1.0f, (float) this.completedUnits / this.totalUnits) : 0.0f;
    }

    public LumenLoadingStatus finished() {
        return new LumenLoadingStatus(this.stage, this.totalUnits, this.totalUnits);
    }

    public enum Stage {
        LOADING_PACK,
        CREATING_RESOURCES,
        COMPILING_SHADERS,
        SKY,
        CLOUDS,
        TERRAIN,
        WATER,
        ENTITIES,
        PARTICLES,
        HAND,
        WEATHER,
        DETAILS,
        SHADOWS,
        LIGHTING,
        FINAL,
        COMPUTE
    }
}
