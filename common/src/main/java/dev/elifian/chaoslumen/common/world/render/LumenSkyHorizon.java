package dev.elifian.chaoslumen.common.world.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.elifian.chaoslumen.common.world.LumenRuntime;
import dev.elifian.chaoslumen.common.world.LumenWorld;
import dev.elifian.chaoslumen.common.world.hook.LumenSkyHooks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.Direction;
import org.joml.Matrix4f;

public final class LumenSkyHorizon {
    private static final float BLOCKS_PER_CHUNK = 16.0f;
    private static final float MAX_HALF_EXTENT = 256.0f;

    private static VertexBuffer horizonBox;
    private static float horizonBoxHalfExtent;

    private LumenSkyHorizon() {
    }

    public static void render(Matrix4f modelView, Matrix4f projection) {
        Minecraft minecraft = Minecraft.getInstance();
        if (!shouldDrawHorizon(minecraft.level)) {
            return;
        }
        float renderDistanceBlocks = minecraft.options.getEffectiveRenderDistance() * BLOCKS_PER_CHUNK;
        float halfExtent = Math.min(renderDistanceBlocks, MAX_HALF_EXTENT);
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        if (!LumenSkyHooks.beginSkyObject(LumenRuntime.SkyObject.HORIZON)) {
            return;
        }
        try {
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
            VertexBuffer box = horizonBox(halfExtent);
            box.bind();
            box.drawWithShader(modelView, projection, GameRenderer.getPositionShader());
            VertexBuffer.unbind();
        } finally {
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
            LumenSkyHooks.endSkyObject();
        }
    }

    private static boolean shouldDrawHorizon(ClientLevel level) {
        return level != null && LumenWorld.isActive()
                && (level.effects().skyType() == DimensionSpecialEffects.SkyType.NORMAL
                        || level.dimensionType().hasSkyLight());
    }

    private static VertexBuffer horizonBox(float halfExtent) {
        if (horizonBox != null && horizonBoxHalfExtent == halfExtent) {
            return horizonBox;
        }
        if (horizonBox != null) {
            horizonBox.close();
        }
        horizonBox = uploadBox(halfExtent);
        horizonBoxHalfExtent = halfExtent;
        return horizonBox;
    }

    private static VertexBuffer uploadBox(float halfExtent) {
//#if MC >= 1.21.1
        BufferBuilder builder = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
//#else
        //$$ BufferBuilder builder = Tesselator.getInstance().getBuilder();
        //$$ builder.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
//#endif
        for (Direction.Axis axis : Direction.Axis.values()) {
            addFace(builder, axis, -halfExtent, halfExtent);
            addFace(builder, axis, halfExtent, halfExtent);
        }
        VertexBuffer box = new VertexBuffer(VertexBuffer.Usage.STATIC);
        box.bind();
//#if MC >= 1.21.1
        box.upload(builder.buildOrThrow());
//#else
        //$$ box.upload(builder.end());
//#endif
        VertexBuffer.unbind();
        return box;
    }

    private static void addFace(BufferBuilder builder, Direction.Axis normalAxis, float offset, float halfExtent) {
        addFaceCorner(builder, normalAxis, offset, -halfExtent, -halfExtent);
        addFaceCorner(builder, normalAxis, offset, halfExtent, -halfExtent);
        addFaceCorner(builder, normalAxis, offset, halfExtent, halfExtent);
        addFaceCorner(builder, normalAxis, offset, -halfExtent, halfExtent);
    }

    private static void addFaceCorner(BufferBuilder builder, Direction.Axis normalAxis, float offset, float u,
            float v) {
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
