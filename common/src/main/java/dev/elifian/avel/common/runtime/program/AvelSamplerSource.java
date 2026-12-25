package dev.elifian.avel.common.runtime.program;

import dev.elifian.avel.common.runtime.texture.AvelImageDeclaration;

sealed interface AvelSamplerSource {
    enum Fixed implements AvelSamplerSource {
        BLACK, ALBEDO, LIGHTMAP, NORMALS, SPECULAR, NOISE, SKY_OVERRIDE, SCREEN, GEOMETRY_DEPTH, GEOMETRY_OPAQUE_DEPTH, MAIN_DEPTH, VANILLA_COLUMNS, MOVED_BLOCKS
    }

    enum TextureShape {
        ONE_DIMENSIONAL, TWO_DIMENSIONAL, THREE_DIMENSIONAL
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

    /** A color buffer as a load and store image: Iris's {@code colorimg<index>}. */
    record ColorImage(int index) implements AvelSamplerSource {
    }

    /** A shadow color buffer as a load and store image: Iris's {@code shadowcolorimg<index>}. */
    record ShadowColorImage(int index) implements AvelSamplerSource {
    }

    record ShaderTexture(int index) implements AvelSamplerSource {
    }

    enum CallerBound implements AvelSamplerSource {
        CHAOSLIB
    }

    record WritableImage(AvelImageDeclaration image) implements AvelSamplerSource {
    }

    record SampledImage(AvelImageDeclaration image) implements AvelSamplerSource {
    }

    /** @param key shaders.properties key of the texture, {@code AvelCustomTextureSlots} */
    record CustomTexture(String key, TextureShape shape) implements AvelSamplerSource {
    }

    record ProviderTexture(String samplerName) implements AvelSamplerSource {
    }

    record ModTarget(String name) implements AvelSamplerSource {
    }

    record ProviderBuffer(String samplerName) implements AvelSamplerSource {
    }
}
