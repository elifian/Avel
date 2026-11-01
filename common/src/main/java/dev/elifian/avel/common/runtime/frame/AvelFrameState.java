package dev.elifian.avel.common.runtime.frame;

import dev.elifian.avel.common.world.AvelWorldPhase;
//#if MC >= 26.3
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
//$$ import java.util.Map;
//#endif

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

    //#if MC >= 26.3
    //$$ private ChaosGpuTexture hostAlbedo;
    //$$ private Map<String, Object> hostDrawUniforms = Map.of();
//$$
    //$$ public ChaosGpuTexture hostAlbedo() {
        //$$ return this.hostAlbedo;
    //$$ }
//$$
    //$$ public void setHostAlbedo(ChaosGpuTexture hostAlbedo) {
        //$$ this.hostAlbedo = hostAlbedo;
    //$$ }
//$$
    //$$ public Map<String, Object> hostDrawUniforms() {
        //$$ return this.hostDrawUniforms;
    //$$ }
//$$
    //$$ public void setHostDrawUniforms(Map<String, Object> hostDrawUniforms) {
        //$$ this.hostDrawUniforms = hostDrawUniforms;
    //$$ }
    //#endif
}
