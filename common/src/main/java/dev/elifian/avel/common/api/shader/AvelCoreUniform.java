package dev.elifian.avel.common.api.shader;

import dev.elifian.chaoslib.common.api.ChaosApi;

/** One member of the std140 {@code AvslUniforms} block: its AvelSL type ({@code float}, {@code vec3}, {@code ivec2}...) and byte offset. */
@ChaosApi.Since("0.1.0")
public record AvelCoreUniform(String name, String type, int offset) {
}
