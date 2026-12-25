package dev.elifian.avel.common.world.sky;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import dev.elifian.avel.common.runtime.host.AvelRuntime;
import dev.elifian.avel.common.runtime.host.AvelWorld;
import dev.elifian.avel.common.runtime.host.AvelWorldFrame;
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
        if (!shouldDrawHorizon(AvelWorldFrame.frameInput().level)) return;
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

    //#if MC >= 26.3
    //$$ private static final int BOX_VERTICES = 24;
    //$$ public static final RenderPipeline PIPELINE = RenderPipeline.builder()
            //$$ .withBindGroupLayout(BindGroupLayouts.GLOBALS)
            //$$ .withBindGroupLayout(BindGroupLayouts.PROJECTION)
            //$$ .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
            //$$ .withBindGroupLayout(BindGroupLayouts.FOG)
            //$$ .withLocation(ResourceLocation.fromNamespaceAndPath("avel", "pipeline/sky_horizon"))
            //$$ .withVertexShader("core/sky")
            //$$ .withFragmentShader("core/sky")
            //$$ .withColorTargetState(ColorTargetState.DEFAULT)
            //$$ .withVertexBinding(0, DefaultVertexFormat.POSITION)
            //$$ .withPrimitiveTopology(PrimitiveTopology.QUADS)
            //$$ .withCull(false)
            //$$ .build();
//$$
    //$$ private static GpuBuffer horizonBox;
//$$
    //$$ private static void draw(RenderTarget target, Matrix4f modelView, GpuBuffer box) {
        //$$ Vector4f horizonTint = AvelSkyHooks.tint(new Vector4f(1.0f, 1.0f, 1.0f, 1.0f));
        //$$ GpuBufferSlice transforms = RenderSystem.getDynamicUniforms().writeTransform(modelView, horizonTint);
        //$$ RenderSystem.AutoStorageIndexBuffer quadIndices = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
        //$$ int indexCount = PrimitiveTopology.QUADS.indexCount(BOX_VERTICES);
        //$$ try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Avel sky horizon", target.getColorTextureView(), Optional.empty(), target.getDepthTextureView(), OptionalDouble.empty())) {
            //$$ pass.setPipeline(RenderSystem.getCompiledPipeline(PIPELINE));
            //$$ RenderSystem.bindDefaultUniforms(pass);
            //$$ pass.setUniform("DynamicTransforms", transforms);
            //$$ pass.setVertexBuffer(0, box.slice());
            //$$ pass.setIndexBuffer(quadIndices.getBuffer(indexCount), quadIndices.type());
            //$$ pass.drawIndexed(indexCount, 1, 0, 0, 0);
        //$$ }
    //$$ }
//$$
    //$$ private static void drawHorizon(Minecraft minecraft, Matrix4f modelView, Matrix4f projection, float halfExtent) {
        //$$ draw(minecraft.getMainRenderTarget(), modelView, horizonBox(halfExtent));
    //$$ }
//$$
    //$$ private static GpuBuffer uploadBox(float halfExtent) {
        //$$ try (ByteBufferBuilder bytes = ByteBufferBuilder.exactlySized(BOX_VERTICES * DefaultVertexFormat.POSITION.getVertexSize())) {
            //$$ BufferBuilder builder = new BufferBuilder(bytes, PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION);
            //$$ addFaces(builder, halfExtent);
            //$$ try (MeshData mesh = builder.buildOrThrow()) {
                //$$ return RenderSystem.getDevice().createBuffer(() -> "Avel sky horizon", GpuBuffer.USAGE_VERTEX, mesh.vertexBuffer());
            //$$ }
        //$$ }
    //$$ }
    //#else
    private static VertexBuffer horizonBox;

    private static void drawHorizon(Minecraft minecraft, Matrix4f modelView, Matrix4f projection, float halfExtent) {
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
        }
    }

    private static VertexBuffer uploadBox(float halfExtent) {
        BufferBuilder builder = beginQuads();
        addFaces(builder, halfExtent);
        VertexBuffer box = new VertexBuffer(VertexBuffer.Usage.STATIC);
        box.bind();
        upload(box, builder);
        VertexBuffer.unbind();
        return box;
    }
    //#endif

//#if MC < 26.3 && MC >= 1.21.1
    private static BufferBuilder beginQuads() {
        return Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
    }

    private static void upload(VertexBuffer box, BufferBuilder builder) {
        box.upload(builder.buildOrThrow());
    }
//#elseif MC < 26.3
    //$$ private static BufferBuilder beginQuads() {
        //$$ BufferBuilder builder = Tesselator.getInstance().getBuilder();
        //$$ builder.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        //$$ return builder;
    //$$ }
//$$
    //$$ private static void upload(VertexBuffer box, BufferBuilder builder) {
        //$$ box.upload(builder.end());
    //$$ }
//#endif
}
