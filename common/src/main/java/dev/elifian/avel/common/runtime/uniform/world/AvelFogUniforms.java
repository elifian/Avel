package dev.elifian.avel.common.runtime.uniform.world;

import dev.elifian.avel.common.api.control.AvelSceneValue;
import dev.elifian.avel.common.runtime.control.scene.AvelSceneControlImpl;
import dev.elifian.avel.common.runtime.host.AvelWorldFrame;
import dev.elifian.avel.common.runtime.uniform.AvelFrameWriter;
import net.minecraft.client.Minecraft;
//#if MC >= 26.3
//$$ import net.minecraft.client.renderer.fog.FogData;
//#else
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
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
    private static final int GL_EXP2 = 0x0801;

    private static final float BASE_WATER_FOG_DENSITY = 0.05f;
    private static final float WATER_VISION_DENSITY_REDUCTION = 0.03f;
    private static final float CLOSER_WATER_FOG_DENSITY_BONUS = 0.005f;

    private static void writeFogMode(AvelFrameWriter frame, Minecraft minecraft, float densityMultiplier) {
        Camera camera = AvelWorldFrame.isRenderingRegion() ? AvelWorldFrame.frameInput().camera : minecraft.gameRenderer.getMainCamera();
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
        boolean isSecondary = AvelWorldFrame.isRenderingRegion();
        ClientLevel level = isSecondary ? AvelWorldFrame.frameInput().level : minecraft.level;
        BlockPos position = isSecondary ? camera.getBlockPosition() : player.blockPosition();
        if (level != null && level.getBiome(position).is(BiomeTags.HAS_CLOSER_WATER_FOG)) {
            density += CLOSER_WATER_FOG_DENSITY_BONUS;
        }
        return density;
    }
    //#endif

//#if MC >= 26.3
    //$$ public void write(AvelFrameWriter frame) {
        //$$ FogData fog = Minecraft.getInstance().gameRenderer.gameRenderState().levelRenderState.cameraRenderState.fogData;
        //$$ frame.vec3("fogColor", fog.color.x(), fog.color.y(), fog.color.z());
        //$$ float densityMultiplier = Math.max(MIN_DENSITY_MULTIPLIER, this.scene.applyFloat(AvelSceneValue.FOG_DENSITY, 1.0f));
        //$$ boolean isEnvironmentalFogClosest = fog.environmentalEnd < fog.renderDistanceEnd;
        //$$ frame.integer("fogMode", GL_LINEAR);
        //$$ frame.scalar("fogDensity", 0.0f);
        //$$ float environmentalOrRenderStart = isEnvironmentalFogClosest ? fog.environmentalStart : fog.renderDistanceStart;
        //$$ float environmentalOrRenderEnd = isEnvironmentalFogClosest ? fog.environmentalEnd : fog.renderDistanceEnd;
        //$$ frame.scalar("fogStart", scaledFogDistance(environmentalOrRenderStart, densityMultiplier));
        //$$ frame.scalar("fogEnd", scaledFogDistance(environmentalOrRenderEnd, densityMultiplier));
        //$$ frame.integer("fogShape", isEnvironmentalFogClosest ? SPHERE_FOG_SHAPE : CYLINDER_FOG_SHAPE);
    //$$ }
//#else
    public void write(AvelFrameWriter frame) {
        float[] color = RenderSystem.getShaderFogColor();
        frame.vec3("fogColor", color[0], color[1], color[2]);
        float densityMultiplier = Math.max(MIN_DENSITY_MULTIPLIER, this.scene.applyFloat(AvelSceneValue.FOG_DENSITY, 1.0f));
        writeFogMode(frame, Minecraft.getInstance(), densityMultiplier);
        frame.scalar("fogStart", scaledFogDistance(RenderSystem.getShaderFogStart(), densityMultiplier));
        frame.scalar("fogEnd", scaledFogDistance(RenderSystem.getShaderFogEnd(), densityMultiplier));
        frame.integer("fogShape", RenderSystem.getShaderFogShape() == FogShape.CYLINDER ? CYLINDER_FOG_SHAPE : SPHERE_FOG_SHAPE);
    }
//#endif
}
