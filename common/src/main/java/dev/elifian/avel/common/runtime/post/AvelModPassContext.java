//#file-if MC < 26.3
package dev.elifian.avel.common.runtime.post;

import dev.elifian.avel.common.api.pass.AvelModPass;
import dev.elifian.avel.common.api.pass.AvelPassContext;
import dev.elifian.avel.common.api.pass.AvelStage;
import dev.elifian.avel.common.runtime.effect.AvelSkyOverride;
import dev.elifian.avel.common.runtime.texture.target.AvelTargets;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.chaoslib.common.engine.gpu.gl.ChaosGlInterop;

public final class AvelModPassContext implements AvelPassContext {
    private static final int DEPTH_TEXTURE_COUNT = 3;
    private static final int NO_TEXTURE = 0;

    private final AvelTargets targets;
    private final AvelSkyOverride skyOverride;
    private String passId;
    private AvelStage stage;
    private float weight;

    public AvelModPassContext(AvelTargets targets, AvelSkyOverride skyOverride) {
        this.targets = targets;
        this.skyOverride = skyOverride;
    }

    void pointAt(String passId, AvelStage stage, float weight) {
        this.passId = passId;
        this.stage = stage;
        this.weight = weight;
    }

    @Override
    public String pass() {
        return this.passId;
    }

    @Override
    public AvelStage stage() {
        return this.stage;
    }

    @Override
    public float weight() {
        return this.weight;
    }

    @Override
    public int width() {
        return this.targets.width();
    }

    @Override
    public int height() {
        return this.targets.height();
    }

    @Override
    public int colorTexture(int index) {
        return ChaosGlInterop.id(this.targets.colorBuffer(checkedColorIndex(index)).readTexture());
    }

    @Override
    public int colorWriteTexture(int index) {
        return ChaosGlInterop.id(this.targets.colorBuffer(checkedColorIndex(index)).writeTexture());
    }

    @Override
    public void flip(int index) {
        this.targets.flipColorBuffer(checkedColorIndex(index));
    }

    @Override
    public int depthTexture(int index) {
        if (index < 0 || index >= DEPTH_TEXTURE_COUNT) {
            throw new IllegalArgumentException("depthtex index out of range: " + index);
        }
        this.targets.markDepthSampled(index);
        ChaosGpuTexture depth = this.targets.depthTexture(index);
        return depth == null ? NO_TEXTURE : ChaosGlInterop.id(depth);
    }

    @Override
    public int skyOverrideTexture() {
        return this.skyOverride.glTextureIdOrZero();
    }

    @Override
    public int framebuffer(boolean depth, int... indices) {
        ChaosGpuTexture[] colors = new ChaosGpuTexture[indices.length];
        for (int i = 0; i < indices.length; i++) {
            colors[i] = this.targets.colorBuffer(checkedColorIndex(indices[i])).readTexture();
        }
        ChaosGpuTexture depthAttachment = depth ? this.targets.depthTexture(AvelTargets.MAIN_DEPTH) : null;
        return ChaosGlInterop.id(this.targets.framebuffer(colors, depthAttachment));
    }

    private static int checkedColorIndex(int index) {
        if (index < 0 || index >= AvelModPass.COLOR_TARGET_COUNT) {
            throw new IllegalArgumentException("colortex index out of range: " + index);
        }
        return index;
    }
}
