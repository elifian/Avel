package dev.elifian.chaoslumen.common.runtime.program;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.chaoslumen.common.runtime.texture.LumenImage;

sealed interface LumenSamplerSource {
    enum Fixed implements LumenSamplerSource {
        BLACK,
        ALBEDO,
        LIGHTMAP,
        NORMALS,
        SPECULAR,
        NOISE,
        SKY_OVERRIDE,
        SCREEN,
        GEOMETRY_DEPTH,
        GEOMETRY_OPAQUE_DEPTH
    }

    enum TextureShape {
        ONE_DIMENSIONAL,
        TWO_DIMENSIONAL,
        THREE_DIMENSIONAL
    }

    record ColorBuffer(int index) implements LumenSamplerSource {
    }

    record DepthBuffer(int index) implements LumenSamplerSource {
    }

    record SceneDepth(int index) implements LumenSamplerSource {
    }

    record ShadowDepth(int index) implements LumenSamplerSource {
    }

    record ShadowHardwareDepth(int index) implements LumenSamplerSource {
    }

    record ShadowColor(int index) implements LumenSamplerSource {
    }

    record ShaderTexture(int index) implements LumenSamplerSource {
    }

    enum CallerBound implements LumenSamplerSource {
        CHAOSLIB
    }

    record WritableImage(LumenImage image) implements LumenSamplerSource {
    }

    record SampledImage(LumenImage image) implements LumenSamplerSource {
    }

    record CustomTexture(ChaosGpuTexture texture, TextureShape shape) implements LumenSamplerSource {
    }

    record ProviderTexture(String samplerName) implements LumenSamplerSource {
    }

    record ModTarget(String name) implements LumenSamplerSource {
    }

    record ProviderBuffer(String samplerName) implements LumenSamplerSource {
    }
}
