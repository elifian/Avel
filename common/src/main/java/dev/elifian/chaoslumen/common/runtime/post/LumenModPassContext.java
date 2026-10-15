package dev.elifian.chaoslumen.common.runtime.post;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.chaoslib.common.engine.gpu.gl.ChaosGlInterop;
import dev.elifian.chaoslumen.common.api.pass.LumenModPass;
import dev.elifian.chaoslumen.common.api.pass.LumenPassContext;
import dev.elifian.chaoslumen.common.api.pass.LumenStage;
import dev.elifian.chaoslumen.common.runtime.effect.LumenSkyOverride;
import dev.elifian.chaoslumen.common.runtime.texture.target.LumenTargets;

public final class LumenModPassContext implements LumenPassContext {
    private static final int DEPTH_TEXTURE_COUNT = 3;
    private static final int NO_TEXTURE = 0;

    private final LumenTargets targets;
    private final LumenSkyOverride skyOverride;
    private String passId;
    private LumenStage stage;
    private float weight;

    public LumenModPassContext(LumenTargets targets, LumenSkyOverride skyOverride) {
        this.targets = targets;
        this.skyOverride = skyOverride;
    }

    void pointAt(String passId, LumenStage stage, float weight) {
        this.passId = passId;
        this.stage = stage;
        this.weight = weight;
    }

    @Override
    public String pass() {
        return this.passId;
    }

    @Override
    public LumenStage stage() {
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
        ChaosGpuTexture depthAttachment = depth ? this.targets.depthTexture(LumenTargets.MAIN_DEPTH) : null;
        return ChaosGlInterop.id(this.targets.framebuffer(colors, depthAttachment));
    }

    private static int checkedColorIndex(int index) {
        if (index < 0 || index >= LumenModPass.COLOR_TARGET_COUNT) {
            throw new IllegalArgumentException("colortex index out of range: " + index);
        }
        return index;
    }
}
