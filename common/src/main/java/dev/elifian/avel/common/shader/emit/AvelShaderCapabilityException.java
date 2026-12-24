package dev.elifian.avel.common.shader.emit;

import dev.elifian.avel.common.shader.reflect.AvelShaderFeature;
import dev.elifian.avel.common.shader.reflect.AvelShaderTarget;
import java.util.List;

/** Thrown when a linked entry needs features its target lacks; the graph catches it to pick a fallback for the entry. */
public final class AvelShaderCapabilityException extends RuntimeException {
    private final String entry;
    private final AvelShaderTarget target;
    private final List<AvelShaderFeature> missing;

    public AvelShaderCapabilityException(String entry, AvelShaderTarget target, List<AvelShaderFeature> missing) {
        super("Entry " + entry + " cannot run on " + target + ": it needs " + String.join(", ", missing.stream().map(AvelShaderCapabilityException::describe).toList()));
        this.entry = entry;
        this.target = target;
        this.missing = List.copyOf(missing);
    }

    private static String describe(AvelShaderFeature feature) {
        if (feature.glVersion == Integer.MAX_VALUE) return feature.description + " (Vulkan only)";
        return feature.description + " (GLSL " + feature.glVersion + ")";
    }

    public String entry() {
        return this.entry;
    }

    public AvelShaderTarget target() {
        return this.target;
    }

    public List<AvelShaderFeature> missing() {
        return this.missing;
    }
}
