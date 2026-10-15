package dev.elifian.chaoslumen.common.runtime.uniform.world;

import com.mojang.blaze3d.shaders.FogShape;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.elifian.chaoslumen.common.api.control.LumenSceneValue;
import dev.elifian.chaoslumen.common.runtime.control.scene.LumenSceneControlImpl;
import dev.elifian.chaoslumen.common.runtime.uniform.LumenFrameWriter;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.material.FogType;

public final class LumenFogUniforms {
    private static final int GL_LINEAR = 0x2601;
    private static final int GL_EXP2 = 0x0801;
    private static final int SPHERE_FOG_SHAPE = 0;
    private static final int CYLINDER_FOG_SHAPE = 1;
    private static final float MIN_DENSITY_MULTIPLIER = 1.0e-4f;
    private static final float BASE_WATER_FOG_DENSITY = 0.05f;
    private static final float WATER_VISION_DENSITY_REDUCTION = 0.03f;
    private static final float CLOSER_WATER_FOG_DENSITY_BONUS = 0.005f;

    private final LumenSceneControlImpl scene;

    public LumenFogUniforms(LumenSceneControlImpl scene) {
        this.scene = scene;
    }

    public void write(LumenFrameWriter frame) {
        float[] color = RenderSystem.getShaderFogColor();
        frame.vec3("fogColor", color[0], color[1], color[2]);
        float densityMultiplier = Math.max(MIN_DENSITY_MULTIPLIER,
                this.scene.applyFloat(LumenSceneValue.FOG_DENSITY, 1.0f));
        writeFogMode(frame, Minecraft.getInstance(), densityMultiplier);
        frame.scalar("fogStart", scaledFogDistance(RenderSystem.getShaderFogStart(), densityMultiplier));
        frame.scalar("fogEnd", scaledFogDistance(RenderSystem.getShaderFogEnd(), densityMultiplier));
        frame.integer("fogShape",
                RenderSystem.getShaderFogShape() == FogShape.CYLINDER ? CYLINDER_FOG_SHAPE : SPHERE_FOG_SHAPE);
    }

    private static void writeFogMode(LumenFrameWriter frame, Minecraft minecraft, float densityMultiplier) {
        Camera camera = minecraft.gameRenderer.getMainCamera();
        if (camera.getFluidInCamera() != FogType.WATER) {
            frame.integer("fogMode", GL_LINEAR);
            frame.scalar("fogDensity", 0.0f);
            return;
        }
        frame.integer("fogMode", GL_EXP2);
        frame.scalar("fogDensity", waterFogDensity(minecraft, camera) * densityMultiplier);
    }

    private static float waterFogDensity(Minecraft minecraft, Camera camera) {
        float density = BASE_WATER_FOG_DENSITY;
        if (!(camera.getEntity() instanceof LocalPlayer player)) {
            return density;
        }
        float waterVision = player.getWaterVision();
        density -= waterVision * waterVision * WATER_VISION_DENSITY_REDUCTION;
        ClientLevel level = minecraft.level;
        if (level != null && level.getBiome(player.blockPosition()).is(BiomeTags.HAS_CLOSER_WATER_FOG)) {
            density += CLOSER_WATER_FOG_DENSITY_BONUS;
        }
        return density;
    }

    private static float scaledFogDistance(float distance, float densityMultiplier) {
        return distance >= Float.MAX_VALUE ? distance : distance / densityMultiplier;
    }
}
