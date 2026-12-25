package dev.elifian.avel.common.runtime.host;

import dev.elifian.avel.common.pack.AvelPack;
import dev.elifian.avel.common.pack.properties.AvelPackProperties;
import dev.elifian.avel.common.runtime.host.AvelRuntime.Overlay;
import dev.elifian.avel.common.runtime.host.AvelRuntime.SkyObject;
import dev.elifian.avel.common.runtime.program.AvelElementVariantSelector;
import java.util.Objects;

/**
 * What a pack's properties decide about the vanilla parts of the frame: sky objects, clouds, overlays, weather, lighting
 * and culling. Sky element flags follow the element set the variant selector has chosen.
 */
public final class AvelPackWorldFlags {
    private static final String CLOUDS_OFF = "off";

    private final AvelPackProperties properties;
    private final AvelElementVariantSelector variantSelector;
    private final boolean hasSeparateAo;
    private final boolean hasDirectionalShading;
    private final boolean voxelizesLightBlocks;
    private final boolean hasFrustumCulling;
    private final boolean separatesEntityDraws;
    private final boolean writesWeatherDepth;
    private final float sunPathRotation;

    public AvelPackWorldFlags(AvelPack pack, AvelElementVariantSelector variantSelector) {
        this.properties = pack.properties();
        this.variantSelector = variantSelector;
        this.hasSeparateAo = this.properties.flag("separateAo", false);
        this.hasDirectionalShading = this.properties.flag("oldLighting", false);
        this.voxelizesLightBlocks = this.properties.flag("voxelizeLightBlocks", false);
        this.hasFrustumCulling = this.properties.flag("frustum.culling", true);
        this.separatesEntityDraws = this.properties.flag("separateEntityDraws", false);
        this.writesWeatherDepth = this.properties.flag("rain.depth", false);
        this.sunPathRotation = pack.constants().number("sunPathRotation", 0.0f);
    }

    public boolean hasSeparateAo() {
        return this.hasSeparateAo;
    }

    public boolean hasDirectionalShading() {
        return this.hasDirectionalShading;
    }

    public boolean voxelizesLightBlocks() {
        return this.voxelizesLightBlocks;
    }

    public boolean hasFrustumCulling() {
        return this.hasFrustumCulling;
    }

    public boolean separatesEntityDraws() {
        return this.separatesEntityDraws;
    }

    public boolean writesWeatherDepth() {
        return this.writesWeatherDepth;
    }

    public float sunPathRotation() {
        return this.sunPathRotation;
    }

    public boolean shouldDrawClouds() {
        String cloudSetting = Objects.requireNonNullElse(this.elementFlag("clouds"), "").trim();
        return !CLOUDS_OFF.equalsIgnoreCase(cloudSetting);
    }

    public boolean shouldDrawSkyObject(SkyObject object) {
        return switch (object) {
            case SUN -> this.elementFlag("sun", true);
            case MOON -> this.elementFlag("moon", true);
            case STARS -> this.elementFlag("stars", true);
            case HORIZON -> this.elementFlag("sky", true);
            default -> true;
        };
    }

    public boolean shouldDrawOverlay(Overlay overlay) {
        return switch (overlay) {
            case VIGNETTE -> this.properties.flag("vignette", true);
            case UNDERWATER -> this.properties.flag("underwaterOverlay", true);
            case PORTAL -> true;
        };
    }

    public boolean shouldDrawWeather() {
        return this.properties.flag("weather", true);
    }

    public boolean shouldSpawnWeatherParticles() {
        return this.properties.flag("weatherParticles", true);
    }

    public boolean allowsDynamicHandLight() {
        return this.properties.flag("dynamicHandLight", true);
    }

    public boolean flag(String key, boolean fallback) {
        return this.properties.flag(key, fallback);
    }

    private String elementFlag(String key) {
        return this.variantSelector.elementFlag(this.properties.flags(), key);
    }

    private boolean elementFlag(String key, boolean fallback) {
        String value = this.elementFlag(key);
        return value == null ? fallback : Boolean.parseBoolean(value.trim());
    }
}
