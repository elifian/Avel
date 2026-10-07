package dev.elifian.chaoslumen.common.runtime.uniform;

final class LumenViewHistory {
    final LumenViewMatrices viewMatrices = new LumenViewMatrices();
    final LumenCameraUniforms camera = new LumenCameraUniforms();
    boolean hasHistory;

    void reset() {
        this.hasHistory = false;
        this.camera.reset();
    }
}
