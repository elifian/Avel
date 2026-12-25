package dev.elifian.avel.common.runtime.graph;

import dev.elifian.avel.common.api.shader.AvelProgramFamily;
import dev.elifian.avel.common.api.shader.AvelShaderInjection;
import dev.elifian.avel.common.glsl.directive.AvelAlphaTest;
import dev.elifian.avel.common.glsl.layout.AvelVertexLayout;
import dev.elifian.avel.common.graph.AvelGraphDrawKind;
import dev.elifian.avel.common.graph.AvelGraphGeometry;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jetbrains.annotations.Nullable;

/**
 * Interned identity of the batches one host shader issues for one geometry class: everything that selects the pack
 * program variant and its bindings. Keys live for the game session, across packs and plans, so host objects (a
 * {@code ShaderInstance} holder, a 26.3 pipeline, a Sodium layer, a Flywheel material, a ChaosLib effect, a DH source)
 * cache them and pass the same key with every batch; {@link #slot()} then indexes the scene tables without a lookup.
 *
 * @see AvelSceneDraws
 */
public final class AvelDrawKey {
    private static final Map<AvelDrawKey, AvelDrawKey> INTERNED = new HashMap<>();

    private final AvelGraphGeometry geometry;
    private final AvelProgramFamily family;
    private final @Nullable AvelGraphDrawKind drawKind;
    private final AvelVertexLayout layout;
    private final AvelAlphaTest alphaTest;
    private final List<AvelShaderInjection> injections;
    private final boolean hasUv0;
    private final boolean hasLight;
    private final int slot;

    private AvelDrawKey(AvelGraphGeometry geometry, AvelProgramFamily family, @Nullable AvelGraphDrawKind drawKind, AvelVertexLayout layout, AvelAlphaTest alphaTest, List<AvelShaderInjection> injections, boolean hasUv0, boolean hasLight, int slot) {
        this.geometry = geometry;
        this.family = family;
        this.drawKind = drawKind;
        this.layout = layout;
        this.alphaTest = alphaTest;
        this.injections = injections;
        this.hasUv0 = hasUv0;
        this.hasLight = hasLight;
        this.slot = slot;
    }

    /**
     * Returns the key for these properties, creating it on first use. Render thread only; allocates on every call, so
     * call it once per host shader and class and keep the key.
     *
     * @param drawKind draw kind the host picked by render type inside the class, or null for a batch of the class
     *     itself; a scene draw may give the kind its own shader and raster
     * @param injections injections the caller adds on top of the family's providers (ChaosLib shader effects); empty
     *     for every other host
     * @param hasUv0 the vertex format carries a texture coordinate; without it the pack program draws with a white
     *     {@code gtexture} and uv0 = 0
     * @param hasLight the vertex format carries a lightmap coordinate; without it the batch draws at full light
     */
    public static AvelDrawKey of(AvelGraphGeometry geometry, AvelProgramFamily family, @Nullable AvelGraphDrawKind drawKind, AvelVertexLayout layout, AvelAlphaTest alphaTest, List<AvelShaderInjection> injections, boolean hasUv0, boolean hasLight) {
        AvelDrawKey probe = new AvelDrawKey(geometry, family, drawKind, layout, alphaTest, List.copyOf(injections), hasUv0, hasLight, -1);
        return INTERNED.computeIfAbsent(probe, key -> new AvelDrawKey(key.geometry, key.family, key.drawKind, key.layout, key.alphaTest, key.injections, key.hasUv0, key.hasLight, INTERNED.size()));
    }

    /** Returns how many keys exist, which bounds every {@link #slot()}. Render thread only. */
    public static int count() {
        return INTERNED.size();
    }

    public AvelGraphGeometry geometry() {
        return this.geometry;
    }

    public AvelProgramFamily family() {
        return this.family;
    }

    public @Nullable AvelGraphDrawKind drawKind() {
        return this.drawKind;
    }

    public AvelVertexLayout layout() {
        return this.layout;
    }

    public AvelAlphaTest alphaTest() {
        return this.alphaTest;
    }

    public List<AvelShaderInjection> injections() {
        return this.injections;
    }

    public boolean hasUv0() {
        return this.hasUv0;
    }

    public boolean hasLight() {
        return this.hasLight;
    }

    /** Dense index of this key in creation order, from 0 to {@link #count()} - 1. */
    public int slot() {
        return this.slot;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof AvelDrawKey key && this.geometry == key.geometry && this.family == key.family && this.drawKind == key.drawKind && this.hasUv0 == key.hasUv0 && this.hasLight == key.hasLight && this.layout.equals(key.layout) && this.alphaTest.equals(key.alphaTest) && this.injections.equals(key.injections);
    }

    @Override
    public int hashCode() {
        return Objects.hash(this.geometry, this.family, this.drawKind, this.layout, this.alphaTest, this.injections, this.hasUv0, this.hasLight);
    }
}
