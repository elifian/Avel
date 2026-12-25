package dev.elifian.avel.common.runtime.decal;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.api.decal.AvelDecal;
import dev.elifian.avel.common.api.shader.AvelInjectionProvider;
import dev.elifian.avel.common.api.shader.AvelProgramFamily;
import dev.elifian.avel.common.api.shader.AvelUniformProvider;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

final class AvelDecalRegistryTest {
    @Test
    void firstDecalRegistersTheInjectionTogetherWithItsUniforms() {
        List<AvelInjectionProvider> injections = new ArrayList<>();
        List<AvelUniformProvider> uniforms = new ArrayList<>();
        AvelDecalRegistry registry = new AvelDecalRegistry(injections::add, uniforms::add, () -> 0L);
        AvelDecal decal = AvelDecal.builder(Avel.id("decal")).at(Vec3.ZERO).build();

        registry.add("test", decal);
        registry.add("test", decal);

        assertEquals(1, injections.size());
        assertEquals(List.of(injections.get(0).injection(AvelProgramFamily.TERRAIN, false).uniformProvider()), uniforms);
    }
}
