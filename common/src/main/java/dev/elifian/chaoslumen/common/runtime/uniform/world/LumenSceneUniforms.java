package dev.elifian.chaoslumen.common.runtime.uniform.world;

import dev.elifian.chaoslumen.common.api.control.LumenSceneValue;
import dev.elifian.chaoslumen.common.runtime.control.scene.LumenElementControlImpl;
import dev.elifian.chaoslumen.common.runtime.control.scene.LumenSceneControlImpl;
import dev.elifian.chaoslumen.common.runtime.uniform.LumenFrameWriter;
import java.util.Arrays;
import net.minecraft.util.Mth;

public final class LumenSceneUniforms {
    private static final float MAX_EXPOSURE = 2.0f;

    private final LumenSceneControlImpl scene;
    private final LumenElementControlImpl elements;
    private final float[] tint = new float[3];
    private final float[] skyTint = new float[3];
    private final float[] skyTintUnderWhite = new float[3];

    public LumenSceneUniforms(LumenSceneControlImpl scene, LumenElementControlImpl elements) {
        this.scene = scene;
        this.elements = elements;
    }

    public float exposure() {
        return Mth.clamp(this.scene.applyFloat(LumenSceneValue.EXPOSURE, 1.0f), 0.0f, MAX_EXPOSURE);
    }

    public float skyTintCoverage() {
        Arrays.fill(this.skyTint, 0.0f);
        if (!this.scene.isOverridden(LumenSceneValue.SKY_COLOR)) {
            return 0.0f;
        }
        Arrays.fill(this.skyTintUnderWhite, 1.0f);
        this.scene.applyVec3(LumenSceneValue.SKY_COLOR, this.skyTint);
        this.scene.applyVec3(LumenSceneValue.SKY_COLOR, this.skyTintUnderWhite);
        return 1.0f - (this.skyTintUnderWhite[0] - this.skyTint[0]);
    }

    public void write(LumenFrameWriter frame) {
        frame.integer("lumenFlags", this.elements.hiddenMask());
        frame.integer("lumenSkyOverride", this.elements.unshadedMask());
        frame.integer("lumenPackElements", this.elements.packMask());
        writeTint(frame, "lumenSunColor", LumenSceneValue.SUN_COLOR);
        writeTint(frame, "lumenMoonColor", LumenSceneValue.MOON_COLOR);
        frame.scalar("lumenBlockLightTint",
                Math.max(0.0f, this.scene.applyFloat(LumenSceneValue.BLOCK_LIGHT_TINT, 1.0f)));
        frame.scalar("lumenExposure", exposure());
        float skyTintCoverage = skyTintCoverage();
        frame.vec4("lumenSkyTint", this.skyTint[0], this.skyTint[1], this.skyTint[2], skyTintCoverage);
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
