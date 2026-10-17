package dev.elifian.avel.common.runtime.control.scene;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.elifian.avel.common.api.control.AvelOverride;
import dev.elifian.avel.common.api.control.AvelOverrideInfo;
import dev.elifian.avel.common.api.control.AvelSceneValue;
import dev.elifian.avel.common.api.control.AvelScope;
import dev.elifian.avel.common.runtime.control.override.AvelOverrideClock;
import dev.elifian.avel.common.runtime.control.override.AvelOverrideFilter;
import dev.elifian.avel.common.runtime.control.override.AvelOverridePolicy;
import dev.elifian.avel.common.runtime.control.override.AvelOverrideTarget;
import java.time.Duration;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class AvelSceneControlImplTest {
    private static final AvelSceneValue FOG = AvelSceneValue.FOG_DENSITY;
    private static final AvelSceneValue STARS = AvelSceneValue.STAR_BRIGHTNESS;

    private final AvelOverrideClock clock = new AvelOverrideClock(() -> this.nowMillis);
    private final AvelSceneControlImpl scene = new AvelSceneControlImpl(this.clock);
    private final WaterCamera camera = new WaterCamera();
    private long nowMillis;

    @Test
    void priorityOrder() {
        this.scene.setFloat(AvelOverride.of("high").withPriority(10), FOG, 5.0f);
        this.scene.setFloat(AvelOverride.of("low"), FOG, 2.0f);
        assertEquals(5.0f, fogAt(0));

        this.scene.setFloat(AvelOverride.of("later").withPriority(10), FOG, 7.0f);
        assertEquals(7.0f, fogAt(1));

        this.scene.clear("later", FOG);
        assertEquals(5.0f, fogAt(2));
        this.scene.clear("high", FOG);
        assertEquals(2.0f, fogAt(3));
        this.scene.clear("low", FOG);
        assertEquals(1.0f, fogAt(4));
        assertFalse(this.scene.isOverridden(FOG));
    }

    @Test
    void timedExpiry() {
        this.scene.setFloat(AvelOverride.of("base").withPriority(-1), FOG, 3.0f);
        this.scene.setFloat(AvelOverride.of("event").lasting(Duration.ofMillis(1000)), FOG, 9.0f);
        assertEquals(9.0f, fogAt(999));
        assertEquals(3.0f, fogAt(1000));
        assertEquals(3.0f, fogAt(5000));
    }

    @Test
    void fadeInOut() {
        this.scene.setFloat(AvelOverride.of("event").fading(Duration.ofMillis(100), Duration.ofMillis(100)), FOG, 3.0f);
        assertEquals(2.0f, fogAt(50), 1.0e-4f);
        assertEquals(3.0f, fogAt(100), 1.0e-4f);

        this.nowMillis = 200;
        this.scene.clear("event", FOG);
        assertEquals(2.0f, fogAt(250), 1.0e-4f);
        assertTrue(this.scene.isOverridden(FOG));
        assertEquals(1.0f, fogAt(300));
        assertFalse(this.scene.isOverridden(FOG));
    }

    @Test
    void blockedOwner() {
        this.scene.setFloat(AvelOverride.of("blocked").withPriority(5), FOG, 8.0f);
        this.scene.setFloat(AvelOverride.of("allowed"), FOG, 4.0f);
        this.clock.setOverrideFilter(new AvelOverridePolicy(true, Set.of("blocked"), Map.of()).toFilter());
        assertEquals(4.0f, fogAt(0));
        this.clock.setOverrideFilter(AvelOverrideFilter.ACCEPT_ALL);
        assertEquals(8.0f, fogAt(1));
    }

    @Test
    void blockedTarget() {
        this.scene.setFloat(AvelOverride.of("event"), FOG, 8.0f);
        this.scene.setFloat(AvelOverride.of("event"), STARS, 6.0f);
        AvelOverrideTarget fogTarget = new AvelOverrideTarget(AvelOverrideInfo.Kind.SCENE, "FOG_DENSITY");
        this.clock.setOverrideFilter(new AvelOverridePolicy(true, Set.of(), Map.of("event", Set.of(fogTarget))).toFilter());
        assertEquals(1.0f, fogAt(0));
        assertEquals(6.0f, this.scene.applyFloat(STARS, 1.0f));
    }

    @Test
    void targetKey() {
        AvelOverrideTarget target = new AvelOverrideTarget(AvelOverrideInfo.Kind.ELEMENT, "MOON");
        assertEquals("element:MOON", target.key());
        assertEquals(target, AvelOverrideTarget.parseKey("element:MOON"));
        assertNull(AvelOverrideTarget.parseKey("MOON"));
    }

    @Test
    void scopeBlend() {
        AvelScope water = AvelScope.cameraFluid(FogType.WATER).blending(Duration.ofMillis(1000));
        AvelOverride boss = AvelOverride.of("boss");
        this.scene.setFloat(boss, FOG, 2.0f);
        this.scene.within(water).setFloat(boss, FOG, 4.0f);
        this.camera.fogType = FogType.WATER;
        assertEquals(4.0f, fogAt(0), 1.0e-4f);

        this.camera.fogType = FogType.NONE;
        assertEquals(3.0f, fogAt(500), 1.0e-4f);
        assertEquals(2.0f, fogAt(1000), 1.0e-4f);

        this.camera.fogType = FogType.WATER;
        assertEquals(2.5f, fogAt(1250), 1.0e-4f);

        this.scene.within(water).clear("boss", FOG);
        assertEquals(2.0f, fogAt(2000), 1.0e-4f);
    }

    private float fogAt(long frameMillis) {
        this.nowMillis = frameMillis;
        this.scene.beginFrame(0.0f, this.camera);
        return this.scene.applyFloat(FOG, 1.0f);
    }

    private static final class WaterCamera implements AvelScope.Camera {
        private FogType fogType = FogType.NONE;

        @Override
        public ResourceKey<Level> dimension() {
            return null;
        }

        @Override
        public Holder<Biome> biome() {
            return null;
        }

        @Override
        public Vec3 position() {
            return null;
        }

        @Override
        public FogType fogType() {
            return this.fogType;
        }

        @Override
        public FluidState fluid() {
            return null;
        }
    }
}
