package dev.elifian.chaoslumen.common.pack.properties.directive;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import org.junit.jupiter.api.Test;

class LumenParticleOrderingTest {
    @Test
    void explicitAfter() {
        Map<String, String> flags = Map.of("particles.ordering", " After ", "separateEntityDraws", "true");

        assertEquals(LumenParticleOrdering.AFTER, LumenParticleOrdering.resolve(flags, false));
    }

    @Test
    void explicitBefore() {
        assertEquals(LumenParticleOrdering.BEFORE, LumenParticleOrdering.resolve(Map.of("particles.ordering", "before"), true));
    }

    @Test
    void invalidOrdering() {
        Map<String, String> flags = Map.of("particles.ordering", "late", "particles.before.deferred", "true");

        assertEquals(LumenParticleOrdering.BEFORE, LumenParticleOrdering.resolve(flags, true));
    }

    @Test
    void separateEntityDraws() {
        Map<String, String> flags = Map.of("separateEntityDraws", "false", "particles.before.deferred", "true");

        assertEquals(LumenParticleOrdering.MIXED, LumenParticleOrdering.resolve(flags, true));
    }

    @Test
    void deferredDefault() {
        assertEquals(LumenParticleOrdering.AFTER, LumenParticleOrdering.resolve(Map.of("particles.before.deferred", "false"), true));
    }

    @Test
    void noDeferredDefault() {
        assertEquals(LumenParticleOrdering.MIXED, LumenParticleOrdering.resolve(Map.of(), false));
    }
}
