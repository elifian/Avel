package dev.elifian.chaoslumen.common.runtime.uniform.view;

public final class LumenViewHistory {
    public final LumenViewMatrices viewMatrices = new LumenViewMatrices();
    public final LumenCameraUniforms camera = new LumenCameraUniforms();
    public boolean hasHistory;

    public void reset() {
        this.hasHistory = false;
        this.camera.reset();
    }
}
