package dev.elifian.avel.common.shader.reflect;

/**
 * A shading language dialect the backend emits. GL targets below 420 have no {@code binding} qualifiers: bindings are then
 * returned as data for the runtime to set by name. GL stages match interpolants by name, because the varyings of mod hooks
 * carry no location and a driver may place them on an explicit one. Vulkan places every descriptor in set 0.
 */
public enum AvelShaderTarget {
    GLSL_330(330, false),
    GLSL_410(410, false),
    GLSL_450(450, false),
    VULKAN_450(450, true);

    private static final int EXPLICIT_BINDING_VERSION = 420;

    public final int version;
    public final boolean isVulkan;

    AvelShaderTarget(int version, boolean isVulkan) {
        this.version = version;
        this.isVulkan = isVulkan;
    }

    public boolean supports(AvelShaderFeature feature) {
        return this.isVulkan || this.version >= feature.glVersion;
    }

    public boolean hasBindingQualifiers() {
        return this.isVulkan || this.version >= EXPLICIT_BINDING_VERSION;
    }

    public boolean hasInterpolantLocations() {
        return this.isVulkan;
    }

    public String versionLine() {
        return this.versionLine(this.version);
    }

    /** Version line of a GL shader holding text that needs a later version than the target's; Vulkan keeps the target's. */
    public String versionLine(int lowestVersion) {
        return this.isVulkan ? "#version " + this.version : "#version " + Math.max(this.version, lowestVersion) + " core";
    }
}
