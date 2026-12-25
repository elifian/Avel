package dev.elifian.avel.common.runtime.frame;

import dev.elifian.avel.common.AvelWorldPhase;

public final class AvelFrameState {
    private boolean isFrameActive;
    private AvelWorldPhase worldPhase;
    private AvelWorldPhase shadowPhase;
    private boolean isGbuffersPhase;
    private boolean isShadowPass;
    private boolean haveDeferredPassesRun;
    private int[] regionRect;

    public boolean isFrameActive() {
        return this.isFrameActive;
    }

    public void setFrameActive(boolean isFrameActive) {
        this.isFrameActive = isFrameActive;
    }

    public int[] regionRect() {
        return this.regionRect;
    }

    public void setRegionRect(int[] regionRect) {
        this.regionRect = regionRect;
    }

    AvelWorldPhase worldPhase() {
        return this.worldPhase;
    }

    void setWorldPhase(AvelWorldPhase worldPhase) {
        this.worldPhase = worldPhase;
    }

    AvelWorldPhase shadowPhase() {
        return this.shadowPhase;
    }

    public void setShadowPhase(AvelWorldPhase shadowPhase) {
        this.shadowPhase = shadowPhase;
    }

    public AvelWorldPhase geometryPhase() {
        return this.isShadowPass ? this.shadowPhase : this.worldPhase;
    }

    boolean isGbuffersPhase() {
        return this.isGbuffersPhase;
    }

    public void setGbuffersPhase(boolean isGbuffersPhase) {
        this.isGbuffersPhase = isGbuffersPhase;
    }

    public boolean isShadowPass() {
        return this.isShadowPass;
    }

    public void setShadowPass(boolean isShadowPass) {
        this.isShadowPass = isShadowPass;
    }

    public boolean isDrawingGeometry() {
        return this.isGbuffersPhase || this.isShadowPass;
    }

    public boolean isDrawingGbuffers() {
        return this.isFrameActive && this.isGbuffersPhase && !this.isShadowPass;
    }

    public boolean haveDeferredPassesRun() {
        return this.haveDeferredPassesRun;
    }

    void setDeferredPassesRun(boolean haveDeferredPassesRun) {
        this.haveDeferredPassesRun = haveDeferredPassesRun;
    }
}
