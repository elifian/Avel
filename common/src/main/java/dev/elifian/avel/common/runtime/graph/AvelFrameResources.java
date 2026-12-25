package dev.elifian.avel.common.runtime.graph;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuResource;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import org.jetbrains.annotations.Nullable;

/**
 * Textures and buffers outside the plan that slots bind by name: fixed ones (noise, white, custom textures, the block
 * atlas) given once, and live ones (lightmap, sky override, geometry source depth, moved blocks, provider textures)
 * asked from their sources at every bind, since hosts draw into them and replace them while the frame runs. Indices are
 * those of {@link AvelSlotTable.Source#FIXED} and {@link AvelSlotTable.Source#FRAME} slots.
 *
 * <p>Render thread only. Registration happens before a plan binds; the resources stay their providers'.
 */
public final class AvelFrameResources {
    /** Fixed name of the white texture that stands in for the albedo of geometry without texture coordinates. */
    public static final String WHITE = "avel:white";

    private final Map<String, Integer> fixedIndex = new HashMap<>();
    private final Map<String, Integer> frameIndex = new HashMap<>();
    private final List<ChaosGpuResource> fixed = new ArrayList<>();
    private final List<Supplier<? extends @Nullable ChaosGpuResource>> sources = new ArrayList<>();
    private final List<ChaosGpuResource> fallbacks = new ArrayList<>();
    private @Nullable AvelMaterialMaps materialMaps;

    public void addFixed(String name, ChaosGpuResource resource) {
        this.fixedIndex.put(name, this.fixed.size());
        this.fixed.add(resource);
    }

    /**
     * @param source returns the resource to bind now, or null when there is none; called per bind, so it must not allocate
     * @param fallback bound while the source has none, so a slot never keeps the previous step's resource on its unit
     */
    public void addFrame(String name, Supplier<? extends @Nullable ChaosGpuResource> source, ChaosGpuResource fallback) {
        this.frameIndex.put(name, this.sources.size());
        this.sources.add(source);
        this.fallbacks.add(fallback);
    }

    public void setMaterialMaps(AvelMaterialMaps materialMaps) {
        this.materialMaps = materialMaps;
    }

    /** Returns the maps scene draws sample beside their albedo, or null when they read the fixed defaults. */
    public @Nullable AvelMaterialMaps materialMaps() {
        return this.materialMaps;
    }

    /** Returns the index of a fixed resource, or -1 when none has the name. */
    public int fixedIndex(String name) {
        return this.fixedIndex.getOrDefault(name, -1);
    }

    /** Returns the index of a live resource, or -1 when none has the name. */
    public int frameIndex(String name) {
        return this.frameIndex.getOrDefault(name, -1);
    }

    public ChaosGpuResource fixed(int index) {
        return this.fixed.get(index);
    }

    public ChaosGpuResource frame(int index) {
        ChaosGpuResource resource = this.sources.get(index).get();
        return resource != null ? resource : this.fallbacks.get(index);
    }
}
