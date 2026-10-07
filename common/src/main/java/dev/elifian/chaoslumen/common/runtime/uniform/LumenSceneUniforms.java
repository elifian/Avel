package dev.elifian.chaoslumen.common.runtime.uniform;

import dev.elifian.chaoslumen.common.api.control.LumenSceneValue;
import dev.elifian.chaoslumen.common.runtime.control.LumenElementControlImpl;
import dev.elifian.chaoslumen.common.runtime.control.LumenSceneControlImpl;
import net.minecraft.util.Mth;

final class LumenSceneUniforms {
    private static final float MAX_EXPOSURE = 2.0f;

    private final LumenSceneControlImpl scene;
    private final LumenElementControlImpl elements;
    private final float[] tint = new float[3];

    LumenSceneUniforms(LumenSceneControlImpl scene, LumenElementControlImpl elements) {
        this.scene = scene;
        this.elements = elements;
    }

    float exposure() {
        return Mth.clamp(this.scene.applyFloat(LumenSceneValue.EXPOSURE, 1.0f), 0.0f, MAX_EXPOSURE);
    }

    void write(LumenFrameWriter frame) {
        frame.integer("lumenFlags", this.elements.hiddenMask());
        frame.integer("lumenSkyOverride", this.elements.unshadedMask());
        writeTint(frame, "lumenSunColor", LumenSceneValue.SUN_COLOR);
        writeTint(frame, "lumenMoonColor", LumenSceneValue.MOON_COLOR);
        frame.scalar("lumenBlockLightTint",
                Math.max(0.0f, this.scene.applyFloat(LumenSceneValue.BLOCK_LIGHT_TINT, 1.0f)));
        frame.scalar("lumenExposure", exposure());
    }

    private void writeTint(LumenFrameWriter frame, String name, LumenSceneValue value) {
        float[] tint = this.tint;
        tint[0] = 1.0f;
        tint[1] = 1.0f;
        tint[2] = 1.0f;
        this.scene.applyVec3(value, tint);
        frame.vec3(name, tint[0], tint[1], tint[2]);
    }
}
