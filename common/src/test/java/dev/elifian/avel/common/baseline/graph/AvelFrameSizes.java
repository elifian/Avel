package dev.elifian.avel.common.baseline.graph;

/** Sizes a frame runs at: scene render size, output size and the shadow map. */
record AvelFrameSizes(int renderWidth, int renderHeight, int screenWidth, int screenHeight, int shadow) {
    static AvelFrameSizes of(int screenWidth, int screenHeight, float renderScale, int shadow) {
        return new AvelFrameSizes(Math.max(1, Math.round(screenWidth * renderScale)), Math.max(1, Math.round(screenHeight * renderScale)), screenWidth, screenHeight, shadow);
    }
}
