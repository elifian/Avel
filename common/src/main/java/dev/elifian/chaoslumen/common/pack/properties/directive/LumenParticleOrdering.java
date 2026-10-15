package dev.elifian.chaoslumen.common.pack.properties.directive;

import dev.elifian.chaoslumen.common.pack.properties.macro.LumenLiterals;
import java.util.Map;

public enum LumenParticleOrdering {
    BEFORE, MIXED, AFTER;

    private static final String ORDERING_FLAG = "particles.ordering";
    private static final String SEPARATE_ENTITY_DRAWS_FLAG = "separateEntityDraws";
    private static final String BEFORE_DEFERRED_FLAG = "particles.before.deferred";

    public static LumenParticleOrdering resolve(Map<String, String> flags, boolean hasDeferredDrawPrograms) {
        LumenParticleOrdering explicitOrdering = parseOrdering(flags.get(ORDERING_FLAG));
        if (explicitOrdering != null) {
            return explicitOrdering;
        }
        if (flags.containsKey(SEPARATE_ENTITY_DRAWS_FLAG)) {
            return MIXED;
        }
        String beforeDeferred = flags.get(BEFORE_DEFERRED_FLAG);
        if (beforeDeferred != null && LumenLiterals.isTrue(beforeDeferred)) {
            return BEFORE;
        }
        return hasDeferredDrawPrograms ? AFTER : MIXED;
    }

    private static LumenParticleOrdering parseOrdering(String ordering) {
        if (ordering == null) {
            return null;
        }
        String name = ordering.trim();
        for (LumenParticleOrdering candidate : values()) {
            if (candidate.name().equalsIgnoreCase(name)) {
                return candidate;
            }
        }
        return null;
    }
}
