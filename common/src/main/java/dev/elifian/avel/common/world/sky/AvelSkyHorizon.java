package dev.elifian.avel.common.world.sky;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import dev.elifian.avel.common.world.AvelRuntime;
import dev.elifian.avel.common.world.AvelWorld;
import dev.elifian.avel.common.world.hook.AvelSkyHooks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.Direction;
import org.joml.Matrix4f;
//#if MC >= 26.3
//$$ import com.mojang.blaze3d.pipeline.RenderTarget;
//$$ import com.mojang.blaze3d.vertex.ByteBufferBuilder;
//$$ import com.mojang.blaze3d.vertex.MeshData;
//$$ import com.mojang.renderpearl.api.buffers.GpuBuffer;
//$$ import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
//$$ import com.mojang.renderpearl.api.commands.RenderPass;
//$$ import com.mojang.renderpearl.api.pipeline.ColorTargetState;
//$$ import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
//$$ import com.mojang.renderpearl.api.pipeline.RenderPipeline;
//$$ import java.util.Optional;
//$$ import java.util.OptionalDouble;
//$$ import net.minecraft.client.renderer.BindGroupLayouts;
//$$ import net.minecraft.resources.ResourceLocation;
//$$ import net.minecraft.world.level.dimension.DimensionType;
//$$ import org.joml.Vector4f;
//#else
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.GameRenderer;
//#endif

public final class AvelSkyHorizon {
    private static final float BLOCKS_PER_CHUNK = 16.0f;
    private static final float MAX_HALF_EXTENT = 256.0f;
    private static float horizonBoxHalfExtent;

    private AvelSkyHorizon() {
    }

    public static void render(Matrix4f modelView, Matrix4f projection) {
        Minecraft minecraft = Minecraft.getInstance();
        if (!shouldDrawHorizon(minecraft.level)) return;
        float renderDistanceBlocks = minecraft.options.getEffectiveRenderDistance() * BLOCKS_PER_CHUNK;
        float halfExtent = Math.min(renderDistanceBlocks, MAX_HALF_EXTENT);
        resetShaderColor();
        if (!AvelSkyHooks.beginSkyObject(AvelRuntime.SkyObject.HORIZON)) return;
        try {
            drawHorizon(minecraft, modelView, projection, halfExtent);
        } finally {
            AvelSkyHooks.endSkyObject();
        }
    }

    private static void resetShaderColor() {
        //#if MC < 26.3
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        //#endif
    }

    private static boolean shouldDrawHorizon(ClientLevel level) {
        //#if MC >= 26.3
        //$$ return level != null && AvelWorld.isActive() && (level.dimensionType().skybox() == DimensionType.Skybox.OVERWORLD || level.dimensionType().hasSkyLight());
        //#else
        return level != null && AvelWorld.isActive() && (level.effects().skyType() == DimensionSpecialEffects.SkyType.NORMAL || level.dimensionType().hasSkyLight());
        //#endif
    }

    //#if MC >= 26.3
    //$$ private static GpuBuffer horizonBox(float halfExtent) {
    //#else
    private static VertexBuffer horizonBox(float halfExtent) {
    //#endif
        if (horizonBox != null && horizonBoxHalfExtent == halfExtent) return horizonBox;
        if (horizonBox != null) horizonBox.close();
        horizonBox = uploadBox(halfExtent);
        horizonBoxHalfExtent = halfExtent;
        return horizonBox;
    }

    private static void addFaces(BufferBuilder builder, float halfExtent) {
        for (Direction.Axis axis : Direction.Axis.values()) {
            addFace(builder, axis, -halfExtent, halfExtent);
            addFace(builder, axis, halfExtent, halfExtent);
        }
    }

    private static void addFace(BufferBuilder builder, Direction.Axis normalAxis, float offset, float halfExtent) {
        addFaceCorner(builder, normalAxis, offset, -halfExtent, -halfExtent);
        addFaceCorner(builder, normalAxis, offset, halfExtent, -halfExtent);
        addFaceCorner(builder, normalAxis, offset, halfExtent, halfExtent);
        addFaceCorner(builder, normalAxis, offset, -halfExtent, halfExtent);
    }

    private static void addFaceCorner(BufferBuilder builder, Direction.Axis normalAxis, float offset, float u, float v) {
        switch (normalAxis) {
            case X -> addVertex(builder, offset, u, v);
            case Y -> addVertex(builder, v, offset, u);
            case Z -> addVertex(builder, u, v, offset);
        }
    }

    private static void addVertex(BufferBuilder builder, float x, float y, float z) {
//#if MC >= 1.21.1
        builder.addVertex(x, y, z);
//#else
        //$$ builder.vertex(x, y, z).endVertex();
//#endif
    }
}
