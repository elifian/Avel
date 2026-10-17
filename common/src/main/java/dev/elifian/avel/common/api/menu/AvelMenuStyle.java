package dev.elifian.avel.common.api.menu;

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
 * Theme colours and layers for some of the Avel screens. Styles are immutable; the withers return copies.
 * Colours a style does not set keep the value below it.
 */
@ChaosApi.Since("0.1.0")
public final class AvelMenuStyle {
    private final String id;
    private final Set<AvelMenuScreen> screens;
    private final Map<AvelMenuColor, Integer> colors;
    private final List<AvelMenuLayer> layers;

    private AvelMenuStyle(String id, Set<AvelMenuScreen> screens, Map<AvelMenuColor, Integer> colors,
            List<AvelMenuLayer> layers) {
        this.id = id;
        this.screens = screens;
        this.colors = colors;
        this.layers = layers;
    }

    /** Empty style for every screen. */
    public static AvelMenuStyle create(String id) {
        Objects.requireNonNull(id, "id");
        if (id.isEmpty()) {
            throw new IllegalArgumentException("Menu style id must not be empty");
        }
        return new AvelMenuStyle(id, Collections.unmodifiableSet(EnumSet.allOf(AvelMenuScreen.class)), Map.of(),
                List.of());
    }

    /** Same style limited to screens. */
    public AvelMenuStyle on(AvelMenuScreen first, AvelMenuScreen... rest) {
        return new AvelMenuStyle(this.id, Collections.unmodifiableSet(EnumSet.of(first, rest)), this.colors,
                this.layers);
    }

    public AvelMenuStyle color(AvelMenuColor color, int argb) {
        Map<AvelMenuColor, Integer> colors = new EnumMap<>(AvelMenuColor.class);
        colors.putAll(this.colors);
        colors.put(Objects.requireNonNull(color, "color"), argb);
        return new AvelMenuStyle(this.id, this.screens, Collections.unmodifiableMap(colors), this.layers);
    }

    /** Same style with layer drawn after its other layers of the same placement. */
    public AvelMenuStyle layer(AvelMenuLayer layer) {
        List<AvelMenuLayer> layers = new ArrayList<>(this.layers);
        layers.add(Objects.requireNonNull(layer, "layer"));
        return new AvelMenuStyle(this.id, this.screens, this.colors, Collections.unmodifiableList(layers));
    }

    public String id() {
        return this.id;
    }

    public Set<AvelMenuScreen> screens() {
        return this.screens;
    }

    public Map<AvelMenuColor, Integer> colors() {
        return this.colors;
    }

    public List<AvelMenuLayer> layers() {
        return this.layers;
    }
}
