package dev.elifian.avel.common.runtime.material;

import dev.elifian.avel.common.api.material.AvelEmission;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;

public final class AvelEmissionPalette {
    public static final int NOT_EMISSIVE = 0;
    public static final int CAPACITY = 15;
    static final AvelEmissionPalette EMPTY = new AvelEmissionPalette(List.of());

    private static final Comparator<AvelEmission> STABLE_ORDER = Comparator
            .comparingDouble(AvelEmission::strength)
            .thenComparingDouble(AvelEmission::brightnessThreshold);

    private final List<AvelEmission> entries;

    private AvelEmissionPalette(List<AvelEmission> entries) {
        this.entries = entries;
    }

    public static AvelEmissionPalette of(Collection<AvelEmission> emissions) {
        List<AvelEmission> distinct = new ArrayList<>(new LinkedHashSet<>(emissions));
        distinct.removeIf(emission -> !emission.isEmissive());
        distinct.sort(STABLE_ORDER);
        return new AvelEmissionPalette(List.copyOf(keepEvenlySpread(distinct)));
    }

    public int indexOf(AvelEmission emission) {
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

    public AvelEmission entry(int index) {
        boolean isStored = index > NOT_EMISSIVE && index <= this.entries.size();
        return isStored ? this.entries.get(index - 1) : AvelEmission.NONE;
    }

    private static List<AvelEmission> keepEvenlySpread(List<AvelEmission> sorted) {
        if (sorted.size() <= CAPACITY) {
            return sorted;
        }
        List<AvelEmission> kept = new ArrayList<>(CAPACITY);
        float step = (sorted.size() - 1) / (float) (CAPACITY - 1);
        for (int i = 0; i < CAPACITY; i++) {
            kept.add(sorted.get(Math.round(i * step)));
        }
        return kept;
    }

    private static float distance(AvelEmission a, AvelEmission b) {
        float strength = a.strength() - b.strength();
        float threshold = a.brightnessThreshold() - b.brightnessThreshold();
        return strength * strength + threshold * threshold;
    }
}
