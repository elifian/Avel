package dev.elifian.chaoslumen.common.runtime.pack;

public final class LumenSettingsPreview {
    private static final float NO_RENDER_SCALE = 0.0F;
    private static final int NO_UPSCALER_SHARPNESS = -1;

    private float renderScale = NO_RENDER_SCALE;
    private int upscalerSharpness = NO_UPSCALER_SHARPNESS;

    public void showRenderScale(float renderScale) {
        this.renderScale = renderScale;
    }

    public void showUpscalerSharpness(int percent) {
        this.upscalerSharpness = percent;
    }

    public void clear() {
        this.renderScale = NO_RENDER_SCALE;
        this.upscalerSharpness = NO_UPSCALER_SHARPNESS;
    }

    public float renderScale(float configured) {
        return this.renderScale == NO_RENDER_SCALE ? configured : this.renderScale;
    }

    public int upscalerSharpness(int configured) {
        return this.upscalerSharpness == NO_UPSCALER_SHARPNESS ? configured : this.upscalerSharpness;
    }
}
