package dev.elifian.chaoslumen.common.runtime;

import dev.elifian.chaoslumen.common.world.LumenWorldPhase;

final class LumenFrameState {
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

    boolean isFrameActive() {
        return this.isFrameActive;
    }

    void setFrameActive(boolean isFrameActive) {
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

    void setShadowPhase(LumenWorldPhase shadowPhase) {
        this.shadowPhase = shadowPhase;
    }

    LumenWorldPhase geometryPhase() {
        return this.isShadowPass ? this.shadowPhase : this.worldPhase;
    }

    boolean isGbuffersPhase() {
        return this.isGbuffersPhase;
    }

    void setGbuffersPhase(boolean isGbuffersPhase) {
        this.isGbuffersPhase = isGbuffersPhase;
    }

    boolean isShadowPass() {
        return this.isShadowPass;
    }

    void setShadowPass(boolean isShadowPass) {
        this.isShadowPass = isShadowPass;
    }

    boolean isDrawingGeometry() {
        return this.isGbuffersPhase || this.isShadowPass;
    }

    boolean isDrawingGbuffers() {
        return this.isFrameActive && this.isGbuffersPhase && !this.isShadowPass;
    }

    boolean haveDeferredPassesRun() {
        return this.haveDeferredPassesRun;
    }

    void setDeferredPassesRun(boolean haveDeferredPassesRun) {
        this.haveDeferredPassesRun = haveDeferredPassesRun;
    }

    boolean isBindingVanillaShader() {
        return this.isBindingVanillaShader;
    }

    void setBindingVanillaShader(boolean isBindingVanillaShader) {
        this.isBindingVanillaShader = isBindingVanillaShader;
    }

    boolean isVanillaShaderTextured() {
        return this.isVanillaShaderTextured;
    }

    void setVanillaShaderTextured(boolean isVanillaShaderTextured) {
        this.isVanillaShaderTextured = isVanillaShaderTextured;
    }

    boolean isBindingForeignGeometry() {
        return this.isBindingForeignGeometry;
    }

    void setBindingForeignGeometry(boolean isBindingForeignGeometry, boolean isForeignSurfaceDetail) {
        this.isBindingForeignGeometry = isBindingForeignGeometry;
        this.isForeignSurfaceDetail = isForeignSurfaceDetail;
    }

    boolean isForeignSurfaceDetail() {
        return this.isForeignSurfaceDetail;
    }
}
