package dev.elifian.avel.common.runtime.frame;

import dev.elifian.avel.common.world.AvelWorldPhase;

public final class AvelFrameState {
    private boolean isFrameActive;
    private AvelWorldPhase worldPhase;
    private AvelWorldPhase shadowPhase;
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
