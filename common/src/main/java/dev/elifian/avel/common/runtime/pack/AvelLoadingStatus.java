package dev.elifian.avel.common.runtime.pack;

public record AvelLoadingStatus(Stage stage, int completedUnits, int totalUnits) {
    static final AvelLoadingStatus LOADING_PACK = new AvelLoadingStatus(Stage.LOADING_PACK, 0, 0);
    static final AvelLoadingStatus CREATING_RESOURCES = new AvelLoadingStatus(Stage.CREATING_RESOURCES, 0, 0);
    static final AvelLoadingStatus COMPILING_SHADERS = new AvelLoadingStatus(Stage.COMPILING_SHADERS, 0, 0);

    public boolean isCounted() {
        return this.totalUnits > 0;
    }

    public float completedFraction() {
        return isCounted() ? Math.min(1.0f, (float) this.completedUnits / this.totalUnits) : 0.0f;
    }

    public AvelLoadingStatus finished() {
        return new AvelLoadingStatus(this.stage, this.totalUnits, this.totalUnits);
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
