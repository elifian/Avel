package dev.elifian.avel.common.runtime.program;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.avel.common.runtime.texture.AvelImage;

sealed interface AvelSamplerSource {
    enum Fixed implements AvelSamplerSource {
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

    record ColorBuffer(int index) implements AvelSamplerSource {
    }

    record DepthBuffer(int index) implements AvelSamplerSource {
    }

    record SceneDepth(int index) implements AvelSamplerSource {
    }

    record ShadowDepth(int index) implements AvelSamplerSource {
    }

    record ShadowHardwareDepth(int index) implements AvelSamplerSource {
    }

    record ShadowColor(int index) implements AvelSamplerSource {
    }

    record ShaderTexture(int index) implements AvelSamplerSource {
    }

    enum CallerBound implements AvelSamplerSource {
        CHAOSLIB
    }

    record WritableImage(AvelImage image) implements AvelSamplerSource {
    }

    record SampledImage(AvelImage image) implements AvelSamplerSource {
    }

    record CustomTexture(ChaosGpuTexture texture, TextureShape shape) implements AvelSamplerSource {
    }

    record ProviderTexture(String samplerName) implements AvelSamplerSource {
    }

    record ModTarget(String name) implements AvelSamplerSource {
    }

    record ProviderBuffer(String samplerName) implements AvelSamplerSource {
    }
}
