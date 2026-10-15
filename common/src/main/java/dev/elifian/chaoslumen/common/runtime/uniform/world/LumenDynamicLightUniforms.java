package dev.elifian.chaoslumen.common.runtime.uniform.world;

import dev.elifian.chaoslumen.common.api.light.LumenLight;
import dev.elifian.chaoslumen.common.api.light.LumenLightShape;
import dev.elifian.chaoslumen.common.api.light.LumenLights;
import dev.elifian.chaoslumen.common.runtime.light.LumenLightRegistry.VisibleLight;
import dev.elifian.chaoslumen.common.runtime.light.LumenLightRegistry;
import dev.elifian.chaoslumen.common.runtime.uniform.LumenFrameLayout;
import dev.elifian.chaoslumen.common.runtime.uniform.LumenFrameWriter;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3fc;

public final class LumenDynamicLightUniforms {
    private static final String COUNT = "lumenDynamicLightCount";
    private static final String FIRST_OCCLUDED = "lumenDynamicLightFirstOccluded";
    private static final String POSITIONS = "lumenDynamicLightPositions";
    private static final String COLORS = "lumenDynamicLightColors";
    private static final String CONES = "lumenDynamicLightCones";
    private static final String EXTENTS = "lumenDynamicLightExtents";
    private static final float NO_CONE = -2.0f;
    private static final float FULL_CONE = 1.0f;
    private static final int MAX_LIGHTS = Math.min(LumenLights.MAX_VISIBLE_LIGHTS, LumenFrameLayout.MAX_DYNAMIC_LIGHTS);
    private static final int RED_SHIFT = 16;
    private static final int GREEN_SHIFT = 8;
    private static final int CHANNEL_MASK = 0xFF;
    private static final float CHANNEL_MAX = CHANNEL_MASK;
    private static final float SRGB_GAMMA = 2.2f;

    private final LumenLightRegistry registry;
    private final List<VisibleLight> visibleLights = new ArrayList<>(MAX_LIGHTS);

    public LumenDynamicLightUniforms(LumenLightRegistry registry) {
        this.registry = registry;
    }

    public void write(LumenFrameWriter frame, Vec3 camera, float partialTick) {
        List<VisibleLight> lights = this.registry.nearestLights(camera, partialTick, MAX_LIGHTS, this.visibleLights);
        int index = writeLights(frame, lights, false, 0);
        frame.integer(FIRST_OCCLUDED, index);
        frame.integer(COUNT, writeLights(frame, lights, true, index));
    }

    private static int writeLights(LumenFrameWriter frame, List<VisibleLight> lights, boolean occluded, int index) {
        for (int i = 0; i < lights.size(); i++) {
            VisibleLight light = lights.get(i);
            if (light.light().occluded() == occluded) {
                writeLight(frame, index++, light);
            }
        }
        return index;
    }

    private static void writeLight(LumenFrameWriter frame, int index, VisibleLight visible) {
        LumenLight light = visible.light();
        frame.vec4Element(POSITIONS, index, (float) visible.relativeX(), (float) visible.relativeY(),
                (float) visible.relativeZ(), light.radius());
        int color = light.color();
        frame.vec4Element(COLORS, index, linearChannel(color >> RED_SHIFT), linearChannel(color >> GREEN_SHIFT),
                linearChannel(color), light.intensity() * LumenLights.MAX_LIGHT_LEVEL);
        if (light.shape() instanceof LumenLightShape.Spot spot) {
            Vector3fc direction = spot.direction();
            frame.vec4Element(CONES, index, direction.x(), direction.y(), direction.z(),
                    cosine(spot.outerAngleDegrees()));
            frame.vec4Element(EXTENTS, index, 0.0f, 0.0f, 0.0f, cosine(spot.innerAngleDegrees()));
        } else if (light.shape() instanceof LumenLightShape.Box box) {
            frame.vec4Element(CONES, index, 0.0f, 0.0f, 0.0f, NO_CONE);
            frame.vec4Element(EXTENTS, index, box.halfX(), box.halfY(), box.halfZ(), FULL_CONE);
        } else {
            frame.vec4Element(CONES, index, 0.0f, 0.0f, 0.0f, NO_CONE);
            frame.vec4Element(EXTENTS, index, 0.0f, 0.0f, 0.0f, FULL_CONE);
        }
    }

    private static float cosine(float degrees) {
        return (float) Math.cos(Math.toRadians(degrees));
    }

    private static float linearChannel(int shiftedColor) {
        float srgb = (shiftedColor & CHANNEL_MASK) / CHANNEL_MAX;
        return (float) Math.pow(srgb, SRGB_GAMMA);
    }
}
