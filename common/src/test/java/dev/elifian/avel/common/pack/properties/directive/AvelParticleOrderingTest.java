package dev.elifian.avel.common.pack.properties.directive;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import org.junit.jupiter.api.Test;

class AvelParticleOrderingTest {
    @Test
    void explicitAfter() {
        Map<String, String> flags = Map.of("particles.ordering", " After ", "separateEntityDraws", "true");

        assertEquals(AvelParticleOrdering.AFTER, AvelParticleOrdering.resolve(flags, false));
    }

    @Test
    void explicitBefore() {
        assertEquals(AvelParticleOrdering.BEFORE, AvelParticleOrdering.resolve(Map.of("particles.ordering", "before"), true));
    }

    @Test
    void invalidOrdering() {
        Map<String, String> flags = Map.of("particles.ordering", "late", "particles.before.deferred", "true");

        assertEquals(AvelParticleOrdering.BEFORE, AvelParticleOrdering.resolve(flags, true));
    }

    @Test
    void separateEntityDraws() {
        Map<String, String> flags = Map.of("separateEntityDraws", "false", "particles.before.deferred", "true");

        assertEquals(AvelParticleOrdering.MIXED, AvelParticleOrdering.resolve(flags, true));
    }

    @Test
    void deferredDefault() {
        assertEquals(AvelParticleOrdering.AFTER, AvelParticleOrdering.resolve(Map.of("particles.before.deferred", "false"), true));
    }

    @Test
    void noDeferredDefault() {
        assertEquals(AvelParticleOrdering.MIXED, AvelParticleOrdering.resolve(Map.of(), false));
    }
}
