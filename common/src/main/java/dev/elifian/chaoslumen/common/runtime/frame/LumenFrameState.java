package dev.elifian.chaoslumen.common.runtime.frame;

import dev.elifian.chaoslumen.common.world.LumenWorldPhase;

public final class LumenFrameState {
    private boolean isFrameActive;
    private LumenWorldPhase worldPhase;
    private LumenWorldPhase shadowPhase;
    private boolean isGbuffersPhase;
    private boolean isShadowPass;
    private boolean haveDeferredPassesRun;
    private boolean isBindingVanillaShader;
    private boolean isVanillaShaderTextured;
    private boolean isBindingForeignGeometry;
    private boolean isForeignSurfaceDetail;

    public boolean isFrameActive() {
        return this.isFrameActive;
    }

    public void setFrameActive(boolean isFrameActive) {
        this.isFrameActive = isFrameActive;
    }

    LumenWorldPhase worldPhase() {
        return this.worldPhase;
    }

    void setWorldPhase(LumenWorldPhase worldPhase) {
        this.worldPhase = worldPhase;
    }

    LumenWorldPhase shadowPhase() {
        return this.shadowPhase;
    }

    public void setShadowPhase(LumenWorldPhase shadowPhase) {
        this.shadowPhase = shadowPhase;
    }

    public LumenWorldPhase geometryPhase() {
        return this.isShadowPass ? this.shadowPhase : this.worldPhase;
    }

    boolean isGbuffersPhase() {
        return this.isGbuffersPhase;
    }

    void setGbuffersPhase(boolean isGbuffersPhase) {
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

    public boolean isBindingVanillaShader() {
        return this.isBindingVanillaShader;
    }

    public void setBindingVanillaShader(boolean isBindingVanillaShader) {
        this.isBindingVanillaShader = isBindingVanillaShader;
    }

    public boolean isVanillaShaderTextured() {
        return this.isVanillaShaderTextured;
    }

    public void setVanillaShaderTextured(boolean isVanillaShaderTextured) {
        this.isVanillaShaderTextured = isVanillaShaderTextured;
    }

    public boolean isBindingForeignGeometry() {
        return this.isBindingForeignGeometry;
    }

    public void setBindingForeignGeometry(boolean isBindingForeignGeometry, boolean isForeignSurfaceDetail) {
        this.isBindingForeignGeometry = isBindingForeignGeometry;
        this.isForeignSurfaceDetail = isForeignSurfaceDetail;
    }

    public boolean isForeignSurfaceDetail() {
        return this.isForeignSurfaceDetail;
    }
}
