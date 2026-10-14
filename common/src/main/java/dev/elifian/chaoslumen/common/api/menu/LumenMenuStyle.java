package dev.elifian.chaoslumen.common.api.menu;

import dev.elifian.chaoslib.common.api.ChaosApi;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Theme colours and layers for some of the ChaosLumen screens. Styles are immutable; the withers return copies.
 * Colours a style does not set keep the value below it.
 */
@ChaosApi.Since("0.1.0")
public final class LumenMenuStyle {
    private final String id;
    private final Set<LumenMenuScreen> screens;
    private final Map<LumenMenuColor, Integer> colors;
    private final List<LumenMenuLayer> layers;

    private LumenMenuStyle(String id, Set<LumenMenuScreen> screens, Map<LumenMenuColor, Integer> colors,
            List<LumenMenuLayer> layers) {
        this.id = id;
        this.screens = screens;
        this.colors = colors;
        this.layers = layers;
    }

    /** Empty style for every screen. */
    public static LumenMenuStyle create(String id) {
        Objects.requireNonNull(id, "id");
        if (id.isEmpty()) {
            throw new IllegalArgumentException("Menu style id must not be empty");
        }
        return new LumenMenuStyle(id, Collections.unmodifiableSet(EnumSet.allOf(LumenMenuScreen.class)), Map.of(),
                List.of());
    }

    /** Same style limited to screens. */
    public LumenMenuStyle on(LumenMenuScreen first, LumenMenuScreen... rest) {
        return new LumenMenuStyle(this.id, Collections.unmodifiableSet(EnumSet.of(first, rest)), this.colors,
                this.layers);
    }

    public LumenMenuStyle color(LumenMenuColor color, int argb) {
        Map<LumenMenuColor, Integer> colors = new EnumMap<>(LumenMenuColor.class);
        colors.putAll(this.colors);
        colors.put(Objects.requireNonNull(color, "color"), argb);
        return new LumenMenuStyle(this.id, this.screens, Collections.unmodifiableMap(colors), this.layers);
    }

    /** Same style with layer drawn after its other layers of the same placement. */
    public LumenMenuStyle layer(LumenMenuLayer layer) {
        List<LumenMenuLayer> layers = new ArrayList<>(this.layers);
        layers.add(Objects.requireNonNull(layer, "layer"));
        return new LumenMenuStyle(this.id, this.screens, this.colors, Collections.unmodifiableList(layers));
    }

    public String id() {
        return this.id;
    }

    public Set<LumenMenuScreen> screens() {
        return this.screens;
    }

    public Map<LumenMenuColor, Integer> colors() {
        return this.colors;
    }

    public List<LumenMenuLayer> layers() {
        return this.layers;
    }
}
