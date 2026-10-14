package dev.elifian.chaoslumen.common.api.menu;

import dev.elifian.chaoslib.common.api.ChaosApi;
import dev.elifian.chaoslumen.common.glsl.resource.LumenShaderResources;
import java.util.List;
import java.util.Objects;
import net.minecraft.resources.ResourceLocation;

/**
 * One full-screen layer of a menu style: a colour or gradient, an image, a GLSL fragment shader or mod code. Layers
 * are immutable; the withers return copies.
 *
 * A shader layer is a complete fragment shader. It gets layout(location = 0) in vec2 texcoord (0..1, origin
 * bottom left), writes its colour to layout(location = 0) out, and can read the uniforms float menuTime (seconds),
 * vec2 menuResolution and vec2 menuMouse (framebuffer pixels, origin bottom left) and vec4 menuAccent (the resolved
 * accent colour). float menuOption_NAME reads pack option NAME as shown in the menu, float menuHover_NAME fades
 * 0..1 while that option is hovered. The output is combined with the menu below through the layer's blend and opacity.
 */
@ChaosApi.Since("0.1.0")
public final class LumenMenuLayer {
    private static final float OPAQUE = 1.0f;

    public enum Kind {
        COLOR,
        TEXTURE,
        SHADER,
        CUSTOM
    }

    public enum Placement {
        /** Over the screen background, under the widgets. */
        BACKGROUND,
        /** Over everything the screen draws. */
        OVERLAY
    }

    /** How the layer combines with the menu below it. */
    public enum Blend {
        ALPHA,
        /** Adds the colour weighted by its alpha. */
        ADD,
        /** Multiplies the menu by the colour, faded towards white by alpha and opacity. */
        MULTIPLY
    }

    /** How an image covers the screen. */
    public enum Fit {
        STRETCH,
        /** Scaled to cover the screen keeping its aspect, cropped at the edges. */
        COVER,
        /** Repeated at one image pixel per GUI pixel. */
        TILE
    }

    private final Kind kind;
    private final String label;
    private final int topArgb;
    private final int bottomArgb;
    private final ResourceLocation texture;
    private final byte[] image;
    private final String shaderSource;
    private final LumenMenuRenderer renderer;
    private final Placement placement;
    private final Blend blend;
    private final float opacity;
    private final Fit fit;
    private final List<String> pages;

    private LumenMenuLayer(Kind kind, String label, int topArgb, int bottomArgb, ResourceLocation texture,
            byte[] image, String shaderSource, LumenMenuRenderer renderer, Placement placement, Blend blend,
            float opacity, Fit fit, List<String> pages) {
        this.kind = kind;
        this.label = label;
        this.topArgb = topArgb;
        this.bottomArgb = bottomArgb;
        this.texture = texture;
        this.image = image;
        this.shaderSource = shaderSource;
        this.renderer = renderer;
        this.placement = placement;
        this.blend = blend;
        this.opacity = opacity;
        this.fit = fit;
        this.pages = pages;
    }

    private static LumenMenuLayer of(Kind kind, String label, int topArgb, int bottomArgb, ResourceLocation texture,
            byte[] image, String shaderSource, LumenMenuRenderer renderer) {
        return new LumenMenuLayer(kind, label, topArgb, bottomArgb, texture, image, shaderSource, renderer,
                Placement.BACKGROUND, Blend.ALPHA, OPAQUE, Fit.STRETCH, List.of());
    }

    public static LumenMenuLayer color(int argb) {
        return gradient(argb, argb);
    }

    /** Vertical gradient from topArgb at the top edge to bottomArgb at the bottom edge. */
    public static LumenMenuLayer gradient(int topArgb, int bottomArgb) {
        return of(Kind.COLOR, "color", topArgb, bottomArgb, null, null, null, null);
    }

    /** PNG image from the resource packs, read when first drawn. */
    public static LumenMenuLayer texture(ResourceLocation location) {
        Objects.requireNonNull(location, "location");
        return of(Kind.TEXTURE, location.toString(), 0, 0, location, null, null, null);
    }

    /** PNG image from memory; label names it in logs. */
    public static LumenMenuLayer texture(String label, byte[] png) {
        Objects.requireNonNull(png, "png");
        return of(Kind.TEXTURE, Objects.requireNonNull(label, "label"), 0, 0, null, png.clone(), null, null);
    }

    /** Fragment shader read from assets/<namespace>/<path> of the classpath. */
    public static LumenMenuLayer shader(ResourceLocation fragmentFile) {
        return shader(fragmentFile.toString(), LumenShaderResources.load(fragmentFile));
    }

    /** Fragment shader source; label names it in logs. */
    public static LumenMenuLayer shader(String label, String fragmentSource) {
        Objects.requireNonNull(fragmentSource, "fragmentSource");
        return of(Kind.SHADER, Objects.requireNonNull(label, "label"), 0, 0, null, null, fragmentSource, null);
    }

    /** Layer drawn by renderer, which applies context.opacity() itself; blend and fit do not apply. */
    public static LumenMenuLayer custom(String label, LumenMenuRenderer renderer) {
        Objects.requireNonNull(renderer, "renderer");
        return of(Kind.CUSTOM, Objects.requireNonNull(label, "label"), 0, 0, null, null, null, renderer);
    }

    public LumenMenuLayer placed(Placement placement) {
        return new LumenMenuLayer(this.kind, this.label, this.topArgb, this.bottomArgb, this.texture, this.image,
                this.shaderSource, this.renderer, Objects.requireNonNull(placement, "placement"), this.blend,
                this.opacity, this.fit, this.pages);
    }

    public LumenMenuLayer blending(Blend blend) {
        return new LumenMenuLayer(this.kind, this.label, this.topArgb, this.bottomArgb, this.texture, this.image,
                this.shaderSource, this.renderer, this.placement, Objects.requireNonNull(blend, "blend"),
                this.opacity, this.fit, this.pages);
    }

    /** Same layer with opacity clamped to 0..1. */
    public LumenMenuLayer withOpacity(float opacity) {
        float clamped = Math.max(0.0f, Math.min(OPAQUE, opacity));
        return new LumenMenuLayer(this.kind, this.label, this.topArgb, this.bottomArgb, this.texture, this.image,
                this.shaderSource, this.renderer, this.placement, this.blend, clamped, this.fit, this.pages);
    }

    public LumenMenuLayer fitting(Fit fit) {
        return new LumenMenuLayer(this.kind, this.label, this.topArgb, this.bottomArgb, this.texture, this.image,
                this.shaderSource, this.renderer, this.placement, this.blend, this.opacity,
                Objects.requireNonNull(fit, "fit"), this.pages);
    }

    /** Same layer shown only on these option pages ("main" or screen names of the pack); none = every page. */
    public LumenMenuLayer onPages(String... pages) {
        return new LumenMenuLayer(this.kind, this.label, this.topArgb, this.bottomArgb, this.texture, this.image,
                this.shaderSource, this.renderer, this.placement, this.blend, this.opacity, this.fit,
                List.of(pages));
    }

    public Kind kind() {
        return this.kind;
    }

    public String label() {
        return this.label;
    }

    public int topArgb() {
        return this.topArgb;
    }

    public int bottomArgb() {
        return this.bottomArgb;
    }

    /** Resource image of a texture layer, null for in-memory images and other kinds. */
    public ResourceLocation texture() {
        return this.texture;
    }

    /** In-memory PNG of a texture layer, null otherwise. */
    public byte[] image() {
        return this.image == null ? null : this.image.clone();
    }

    public String shaderSource() {
        return this.shaderSource;
    }

    public LumenMenuRenderer renderer() {
        return this.renderer;
    }

    public Placement placement() {
        return this.placement;
    }

    public Blend blend() {
        return this.blend;
    }

    public float opacity() {
        return this.opacity;
    }

    public Fit fit() {
        return this.fit;
    }

    public List<String> pages() {
        return this.pages;
    }

    /** Whether the layer shows on option page page; null (screens without pages) matches every layer. */
    public boolean showsOn(String page) {
        return page == null || this.pages.isEmpty() || this.pages.contains(page);
    }
}
