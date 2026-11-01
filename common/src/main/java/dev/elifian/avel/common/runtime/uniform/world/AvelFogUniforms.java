package dev.elifian.avel.common.runtime.uniform.world;

import dev.elifian.avel.common.api.control.AvelSceneValue;
import dev.elifian.avel.common.runtime.control.scene.AvelSceneControlImpl;
import dev.elifian.avel.common.runtime.uniform.AvelFrameWriter;
//#if MC < 26.3
import net.minecraft.client.Camera;
//#endif
import net.minecraft.client.Minecraft;
//#if MC >= 26.3
//$$ import net.minecraft.client.renderer.fog.FogData;
//#else
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.material.FogType;
//#endif
//#if MC < 26.3
import com.mojang.blaze3d.shaders.FogShape;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Camera;
//#endif

public final class AvelFogUniforms {
    private static final int GL_LINEAR = 0x2601;
    private static final int SPHERE_FOG_SHAPE = 0;
    private static final int CYLINDER_FOG_SHAPE = 1;
    private static final float MIN_DENSITY_MULTIPLIER = 1.0e-4f;

    private final AvelSceneControlImpl scene;

    public AvelFogUniforms(AvelSceneControlImpl scene) {
        this.scene = scene;
    }

    private static float scaledFogDistance(float distance, float densityMultiplier) {
        return distance >= Float.MAX_VALUE ? distance : distance / densityMultiplier;
    }

    //#if MC < 26.3
    private static void writeFogMode(AvelFrameWriter frame, Minecraft minecraft, float densityMultiplier) {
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
        if (!(camera.getEntity() instanceof LocalPlayer player)) return density;
        float waterVision = player.getWaterVision();
        density -= waterVision * waterVision * WATER_VISION_DENSITY_REDUCTION;
        ClientLevel level = minecraft.level;
        if (level != null && level.getBiome(player.blockPosition()).is(BiomeTags.HAS_CLOSER_WATER_FOG)) {
            density += CLOSER_WATER_FOG_DENSITY_BONUS;
        }
        return density;
    }

    //#endif
    private static float scaledFogDistance(float distance, float densityMultiplier) {
        return distance >= Float.MAX_VALUE ? distance : distance / densityMultiplier;
    }
}
