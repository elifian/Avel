package dev.elifian.avel.common.shader.emit;

import dev.elifian.avel.common.shader.reflect.AvelShaderReflection;

/** GLSL text of one linked entry for one target, with its source map and the reflection its bindings and locations follow. */
public record AvelEmittedShader(String text, AvelShaderSourceMap sourceMap, AvelShaderReflection reflection) {
}
