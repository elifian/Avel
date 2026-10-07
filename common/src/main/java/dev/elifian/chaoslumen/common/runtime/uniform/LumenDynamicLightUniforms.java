package dev.elifian.chaoslumen.common.runtime.uniform;

import dev.elifian.chaoslumen.common.api.light.LumenLight;
import dev.elifian.chaoslumen.common.api.light.LumenLights;
import dev.elifian.chaoslumen.common.runtime.light.LumenLightRegistry;
import dev.elifian.chaoslumen.common.runtime.light.LumenLightRegistry.VisibleLight;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.Vec3;

final class LumenDynamicLightUniforms {
    private static final String COUNT = "lumenDynamicLightCount";
    private static final String POSITIONS = "lumenDynamicLightPositions";
    private static final String COLORS = "lumenDynamicLightColors";
    private static final int MAX_LIGHTS = Math.min(LumenLights.MAX_VISIBLE_LIGHTS, LumenFrameLayout.MAX_DYNAMIC_LIGHTS);
    private static final int RED_SHIFT = 16;
    private static final int GREEN_SHIFT = 8;
    private static final int CHANNEL_MASK = 0xFF;
    private static final float CHANNEL_MAX = CHANNEL_MASK;
    private static final float SRGB_GAMMA = 2.2f;

    private final LumenLightRegistry registry;
    private final List<VisibleLight> visibleLights = new ArrayList<>(MAX_LIGHTS);

    LumenDynamicLightUniforms(LumenLightRegistry registry) {
        this.registry = registry;
    }

    void write(LumenFrameWriter frame, Vec3 camera, float partialTick) {
        List<VisibleLight> lights = this.registry.nearestLights(camera, partialTick, MAX_LIGHTS, this.visibleLights);
        for (int i = 0; i < lights.size(); i++) {
            writeLight(frame, i, lights.get(i));
        }
        frame.integer(COUNT, lights.size());
    }

    private static void writeLight(LumenFrameWriter frame, int index, VisibleLight visible) {
        LumenLight light = visible.light();
        frame.vec4Element(POSITIONS, index, (float) visible.relativeX(), (float) visible.relativeY(),
                (float) visible.relativeZ(), light.radius());
        int color = light.color();
        frame.vec4Element(COLORS, index, linearChannel(color >> RED_SHIFT), linearChannel(color >> GREEN_SHIFT),
                linearChannel(color), light.intensity() * LumenLights.MAX_LIGHT_LEVEL);
    }

    private static float linearChannel(int shiftedColor) {
        float srgb = (shiftedColor & CHANNEL_MASK) / CHANNEL_MAX;
        return (float) Math.pow(srgb, SRGB_GAMMA);
    }
}
