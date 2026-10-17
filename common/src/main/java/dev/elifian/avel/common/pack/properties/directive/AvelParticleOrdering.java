package dev.elifian.avel.common.pack.properties.directive;

import dev.elifian.avel.common.pack.properties.macro.AvelLiterals;
import java.util.Map;

public enum AvelParticleOrdering {
    BEFORE, MIXED, AFTER;

    private static final String ORDERING_FLAG = "particles.ordering";
    private static final String SEPARATE_ENTITY_DRAWS_FLAG = "separateEntityDraws";
    private static final String BEFORE_DEFERRED_FLAG = "particles.before.deferred";

    public static AvelParticleOrdering resolve(Map<String, String> flags, boolean hasDeferredDrawPrograms) {
        AvelParticleOrdering explicitOrdering = parseOrdering(flags.get(ORDERING_FLAG));
        if (explicitOrdering != null) {
            return explicitOrdering;
        }
        if (flags.containsKey(SEPARATE_ENTITY_DRAWS_FLAG)) {
            return MIXED;
        }
        String beforeDeferred = flags.get(BEFORE_DEFERRED_FLAG);
        if (beforeDeferred != null && AvelLiterals.isTrue(beforeDeferred)) {
            return BEFORE;
        }
        return hasDeferredDrawPrograms ? AFTER : MIXED;
    }

    private static AvelParticleOrdering parseOrdering(String ordering) {
        if (ordering == null) {
            return null;
        }
        String name = ordering.trim();
        for (AvelParticleOrdering candidate : values()) {
            if (candidate.name().equalsIgnoreCase(name)) {
                return candidate;
            }
        }
        return null;
    }
}
