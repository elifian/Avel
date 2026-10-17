package dev.elifian.avel.common.runtime.uniform.world;

import dev.elifian.avel.common.api.control.AvelSceneValue;
import dev.elifian.avel.common.runtime.control.scene.AvelElementControlImpl;
import dev.elifian.avel.common.runtime.control.scene.AvelSceneControlImpl;
import dev.elifian.avel.common.runtime.uniform.AvelFrameWriter;
import java.util.Arrays;
import net.minecraft.util.Mth;

public final class AvelSceneUniforms {
    private static final float MAX_EXPOSURE = 2.0f;

    private final AvelSceneControlImpl scene;
    private final AvelElementControlImpl elements;
    private final float[] tint = new float[3];
    private final float[] skyTint = new float[3];
    private final float[] skyTintUnderWhite = new float[3];

    public AvelSceneUniforms(AvelSceneControlImpl scene, AvelElementControlImpl elements) {
        this.scene = scene;
        this.elements = elements;
    }

    public float exposure() {
        return Mth.clamp(this.scene.applyFloat(AvelSceneValue.EXPOSURE, 1.0f), 0.0f, MAX_EXPOSURE);
    }

    public float skyTintCoverage() {
        Arrays.fill(this.skyTint, 0.0f);
        if (!this.scene.isOverridden(AvelSceneValue.SKY_COLOR)) {
            return 0.0f;
        }
        Arrays.fill(this.skyTintUnderWhite, 1.0f);
        this.scene.applyVec3(AvelSceneValue.SKY_COLOR, this.skyTint);
        this.scene.applyVec3(AvelSceneValue.SKY_COLOR, this.skyTintUnderWhite);
        return 1.0f - (this.skyTintUnderWhite[0] - this.skyTint[0]);
    }

    public void write(AvelFrameWriter frame) {
        frame.integer("avelFlags", this.elements.hiddenMask());
        frame.integer("avelSkyOverride", this.elements.unshadedMask());
        frame.integer("avelPackElements", this.elements.packMask());
        writeTint(frame, "avelSunColor", AvelSceneValue.SUN_COLOR);
        writeTint(frame, "avelMoonColor", AvelSceneValue.MOON_COLOR);
        frame.scalar("avelBlockLightTint",
                Math.max(0.0f, this.scene.applyFloat(AvelSceneValue.BLOCK_LIGHT_TINT, 1.0f)));
        frame.scalar("avelExposure", exposure());
        float skyTintCoverage = skyTintCoverage();
        frame.vec4("avelSkyTint", this.skyTint[0], this.skyTint[1], this.skyTint[2], skyTintCoverage);
    }

    private void writeTint(AvelFrameWriter frame, String name, AvelSceneValue value) {
        float[] tint = this.tint;
        tint[0] = 1.0f;
        tint[1] = 1.0f;
        tint[2] = 1.0f;
        this.scene.applyVec3(value, tint);
        frame.vec3(name, tint[0], tint[1], tint[2]);
    }
}
