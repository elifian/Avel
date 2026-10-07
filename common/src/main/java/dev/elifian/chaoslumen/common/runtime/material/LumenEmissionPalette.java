package dev.elifian.chaoslumen.common.runtime.material;

import dev.elifian.chaoslumen.common.api.material.LumenEmission;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;

public final class LumenEmissionPalette {
    public static final int NOT_EMISSIVE = 0;
    public static final int CAPACITY = 15;
    static final LumenEmissionPalette EMPTY = new LumenEmissionPalette(List.of());

    private static final Comparator<LumenEmission> STABLE_ORDER = Comparator
            .comparingDouble(LumenEmission::strength)
            .thenComparingDouble(LumenEmission::brightnessThreshold);

    private final List<LumenEmission> entries;

    private LumenEmissionPalette(List<LumenEmission> entries) {
        this.entries = entries;
    }

    public static LumenEmissionPalette of(Collection<LumenEmission> emissions) {
        List<LumenEmission> distinct = new ArrayList<>(new LinkedHashSet<>(emissions));
        distinct.removeIf(emission -> !emission.isEmissive());
        distinct.sort(STABLE_ORDER);
        return new LumenEmissionPalette(List.copyOf(keepEvenlySpread(distinct)));
    }

    public int indexOf(LumenEmission emission) {
        if (!emission.isEmissive() || this.entries.isEmpty()) {
            return NOT_EMISSIVE;
        }
        int closest = 0;
        float closestDistance = Float.MAX_VALUE;
        for (int i = 0; i < this.entries.size(); i++) {
            float distance = distance(this.entries.get(i), emission);
            if (distance < closestDistance) {
                closestDistance = distance;
                closest = i;
            }
        }
        return closest + 1;
    }

    public LumenEmission entry(int index) {
        boolean isStored = index > NOT_EMISSIVE && index <= this.entries.size();
        return isStored ? this.entries.get(index - 1) : LumenEmission.NONE;
    }

    private static List<LumenEmission> keepEvenlySpread(List<LumenEmission> sorted) {
        if (sorted.size() <= CAPACITY) {
            return sorted;
        }
        List<LumenEmission> kept = new ArrayList<>(CAPACITY);
        float step = (sorted.size() - 1) / (float) (CAPACITY - 1);
        for (int i = 0; i < CAPACITY; i++) {
            kept.add(sorted.get(Math.round(i * step)));
        }
        return kept;
    }

    private static float distance(LumenEmission a, LumenEmission b) {
        float strength = a.strength() - b.strength();
        float threshold = a.brightnessThreshold() - b.brightnessThreshold();
        return strength * strength + threshold * threshold;
    }
}
