package dev.elifian.chaoslumen.common.runtime.control.scene;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.elifian.chaoslumen.common.api.control.LumenOverride;
import dev.elifian.chaoslumen.common.api.control.LumenOverrideInfo;
import dev.elifian.chaoslumen.common.api.control.LumenSceneValue;
import dev.elifian.chaoslumen.common.api.control.LumenScope;
import dev.elifian.chaoslumen.common.runtime.control.override.LumenOverrideClock;
import dev.elifian.chaoslumen.common.runtime.control.override.LumenOverrideFilter;
import dev.elifian.chaoslumen.common.runtime.control.override.LumenOverridePolicy;
import dev.elifian.chaoslumen.common.runtime.control.override.LumenOverrideTarget;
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

class LumenSceneControlImplTest {
    private static final LumenSceneValue FOG = LumenSceneValue.FOG_DENSITY;
    private static final LumenSceneValue STARS = LumenSceneValue.STAR_BRIGHTNESS;

    private final LumenOverrideClock clock = new LumenOverrideClock(() -> this.nowMillis);
    private final LumenSceneControlImpl scene = new LumenSceneControlImpl(this.clock);
    private final WaterCamera camera = new WaterCamera();
    private long nowMillis;

    @Test
    void priorityOrder() {
        this.scene.setFloat(LumenOverride.of("high").withPriority(10), FOG, 5.0f);
        this.scene.setFloat(LumenOverride.of("low"), FOG, 2.0f);
        assertEquals(5.0f, fogAt(0));

        this.scene.setFloat(LumenOverride.of("later").withPriority(10), FOG, 7.0f);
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
        this.scene.setFloat(LumenOverride.of("base").withPriority(-1), FOG, 3.0f);
        this.scene.setFloat(LumenOverride.of("event").lasting(Duration.ofMillis(1000)), FOG, 9.0f);
        assertEquals(9.0f, fogAt(999));
        assertEquals(3.0f, fogAt(1000));
        assertEquals(3.0f, fogAt(5000));
    }

    @Test
    void fadeInOut() {
        this.scene.setFloat(LumenOverride.of("event").fading(Duration.ofMillis(100), Duration.ofMillis(100)), FOG, 3.0f);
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
        this.scene.setFloat(LumenOverride.of("blocked").withPriority(5), FOG, 8.0f);
        this.scene.setFloat(LumenOverride.of("allowed"), FOG, 4.0f);
        this.clock.setOverrideFilter(new LumenOverridePolicy(true, Set.of("blocked"), Map.of()).toFilter());
        assertEquals(4.0f, fogAt(0));
        this.clock.setOverrideFilter(LumenOverrideFilter.ACCEPT_ALL);
        assertEquals(8.0f, fogAt(1));
    }

    @Test
    void blockedTarget() {
        this.scene.setFloat(LumenOverride.of("event"), FOG, 8.0f);
        this.scene.setFloat(LumenOverride.of("event"), STARS, 6.0f);
        LumenOverrideTarget fogTarget = new LumenOverrideTarget(LumenOverrideInfo.Kind.SCENE, "FOG_DENSITY");
        this.clock.setOverrideFilter(new LumenOverridePolicy(true, Set.of(), Map.of("event", Set.of(fogTarget))).toFilter());
        assertEquals(1.0f, fogAt(0));
        assertEquals(6.0f, this.scene.applyFloat(STARS, 1.0f));
    }

    @Test
    void targetKey() {
        LumenOverrideTarget target = new LumenOverrideTarget(LumenOverrideInfo.Kind.ELEMENT, "MOON");
        assertEquals("element:MOON", target.key());
        assertEquals(target, LumenOverrideTarget.parseKey("element:MOON"));
        assertNull(LumenOverrideTarget.parseKey("MOON"));
    }

    @Test
    void scopeBlend() {
        LumenScope water = LumenScope.cameraFluid(FogType.WATER).blending(Duration.ofMillis(1000));
        LumenOverride boss = LumenOverride.of("boss");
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

    private static final class WaterCamera implements LumenScope.Camera {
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
