package dev.elifian.chaoslumen.common.runtime.texture.target;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat;
import dev.elifian.chaoslumen.common.pack.properties.LumenPackConstants;

record LumenColorBufferSpec(int index, ChaosGpuTextureFormat format, boolean shouldClear, float[] clearColor,
        boolean hasExplicitClearColor) {
    private static final int SCENE_COLOR_INDEX = 0;
    private static final int GDEPTH_INDEX = 1;
    private static final int VEC4_COMPONENTS = 4;

    static LumenColorBufferSpec fromConstants(LumenPackConstants constants, int index,
            LumenRenderableFormats renderableFormats) {
        String prefix = "colortex" + index;
        String formatSetting = prefix + "Format";
        String formatName = constants.raw(formatSetting);
        String legacyName = LumenTargets.legacyColorBufferName(index);
        if (formatName == null && legacyName != null && constants.raw(legacyName + "Format") != null) {
            formatSetting = legacyName + "Format";
            formatName = constants.raw(formatSetting);
        }
        ChaosGpuTextureFormat parsedFormat = LumenTextureFormats.parse(formatName, ChaosGpuTextureFormat.RGBA8);
        ChaosGpuTextureFormat format = renderableFormats.resolve(formatSetting, parsedFormat);
        boolean shouldClear = constants.flag(prefix + "Clear", true);
        String clearColorText = constants.raw(prefix + "ClearColor");
        float[] clearColor = parseVec4(clearColorText);
        if (clearColor == null) {
            clearColor = defaultClearColor(index);
        }
        return new LumenColorBufferSpec(index, format, shouldClear, clearColor, clearColorText != null);
    }

    static float[] parseVec4(String text) {
        if (text == null) {
            return null;
        }
        String[] components = withoutParentheses(text.trim()).split(",");
        float[] values = new float[VEC4_COMPONENTS];
        try {
            for (int i = 0; i < VEC4_COMPONENTS; i++) {
                int componentOrLast = Math.min(i, components.length - 1);
                values[i] = parseFloatLiteral(components[componentOrLast].trim());
            }
        } catch (NumberFormatException exception) {
            return null;
        }
        return values;
    }

    float[] frameClearColor(float[] fogColor) {
        boolean clearsToFog = this.index == SCENE_COLOR_INDEX && !this.hasExplicitClearColor && fogColor != null;
        return clearsToFog ? fogColor : this.clearColor;
    }

    private static float[] defaultClearColor(int index) {
        return index == GDEPTH_INDEX ? new float[] {1, 1, 1, 1} : new float[] {0, 0, 0, 0};
    }

    private static String withoutParentheses(String text) {
        int open = text.indexOf('(');
        int close = text.lastIndexOf(')');
        return open >= 0 && close > open ? text.substring(open + 1, close) : text;
    }

    private static float parseFloatLiteral(String literal) {
        boolean hasFloatSuffix = literal.endsWith("f") || literal.endsWith("F");
        return Float.parseFloat(hasFloatSuffix ? literal.substring(0, literal.length() - 1) : literal);
    }
}
