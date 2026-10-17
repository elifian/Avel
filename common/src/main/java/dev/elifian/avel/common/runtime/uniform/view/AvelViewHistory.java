package dev.elifian.avel.common.runtime.uniform.view;

public final class AvelViewHistory {
    public final AvelViewMatrices viewMatrices = new AvelViewMatrices();
    public final AvelCameraUniforms camera = new AvelCameraUniforms();
    public boolean hasHistory;

    public void reset() {
        this.hasHistory = false;
        this.camera.reset();
    }
}
