package dev.elifian.avel.common.graph;

import java.util.Set;

/**
 * Scene geometry a scene draw takes from the host.
 *
 * @param casters which shadow casters a shadow view draws; {@link Casters#STATIC} feeds a kept cache
 */
public record AvelGraphDrawFilter(Set<AvelGraphGeometry> geometry, Casters casters) {
    public enum Casters {
        ALL, STATIC, DYNAMIC
    }

    public AvelGraphDrawFilter {
        geometry = Set.copyOf(geometry);
    }

    public static AvelGraphDrawFilter of(AvelGraphGeometry... geometry) {
        return new AvelGraphDrawFilter(Set.of(geometry), Casters.ALL);
    }

    /** Earliest class in host order, or null for an empty filter. */
    public AvelGraphGeometry first() {
        AvelGraphGeometry first = null;
        for (AvelGraphGeometry candidate : this.geometry) {
            if (first == null || candidate.ordinal() < first.ordinal()) first = candidate;
        }
        return first;
    }

    /** Latest class in host order, or null for an empty filter. */
    public AvelGraphGeometry last() {
        AvelGraphGeometry last = null;
        for (AvelGraphGeometry candidate : this.geometry) {
            if (last == null || candidate.ordinal() > last.ordinal()) last = candidate;
        }
        return last;
    }
}
