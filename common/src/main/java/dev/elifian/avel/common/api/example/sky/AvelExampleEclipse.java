package dev.elifian.avel.common.api.example.sky;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import dev.elifian.avel.common.api.AvelApi;
import dev.elifian.avel.common.api.control.AvelElementRenderer;
import dev.elifian.avel.common.api.control.AvelOverride;
import dev.elifian.avel.common.api.control.AvelSceneValue;
import dev.elifian.avel.common.api.control.AvelSkyElement;
import dev.elifian.avel.common.api.example.AvelExample;
import java.time.Duration;
import net.minecraft.client.Minecraft;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;
//#if MC >= 26.3
//$$ import com.mojang.blaze3d.vertex.ByteBufferBuilder;
//$$ import com.mojang.blaze3d.vertex.MeshData;
//$$ import com.mojang.renderpearl.api.buffers.GpuBuffer;
//$$ import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
//$$ import com.mojang.renderpearl.api.commands.RenderPass;
//$$ import com.mojang.renderpearl.api.pipeline.BlendFunction;
//$$ import com.mojang.renderpearl.api.pipeline.ColorTargetState;
//$$ import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
//$$ import com.mojang.renderpearl.api.pipeline.RenderPipeline;
//$$ import net.minecraft.client.renderer.BindGroupLayouts;
//$$ import net.minecraft.resources.ResourceLocation;
//$$ import net.minecraft.world.attribute.EnvironmentAttributes;
//$$ import org.joml.Vector4f;
//#else
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
//#endif

public final class AvelExampleEclipse implements AvelExample {
    private static final String OWNER = "avel:example_eclipse";
    private static final Duration FADE = Duration.ofSeconds(3);

    private static final Vector3fc ECLIPSE_SKY_COLOR = new Vector3f(0.06f, 0.07f, 0.14f);
    private static final Vector3fc ECLIPSE_FOG_COLOR = new Vector3f(0.10f, 0.09f, 0.14f);
    private static final float NO_SUN_GLOW = 0.0f;
    private static final float DAYTIME_STARS = 0.8f;
    private static final float DIMMED_EXPOSURE = 0.45f;

    private static final float SKY_SPRITE_DISTANCE = 100.0f;
    private static final float DISC_RADIUS = 18.0f;
    private static final float CORONA_RADIUS = 45.0f;
    private static final int CIRCLE_SEGMENTS = 64;
    private static final float DISC_SHADE = 0.02f;
    private static final Vector3fc CORONA_COLOR = new Vector3f(1.0f, 0.92f, 0.75f);
    private static final float CORONA_INNER_ALPHA = 0.9f;
    private static final double SUN_PATH_YAW_DEGREES = -90.0;
//#if MC >= 26.3
    //$$ private static final int VERTICES_PER_SEGMENT = 9;
    //$$ private static final RenderPipeline ECLIPSE_PIPELINE = RenderPipeline.builder()
            //$$ .withBindGroupLayout(BindGroupLayouts.GLOBALS)
            //$$ .withBindGroupLayout(BindGroupLayouts.PROJECTION)
            //$$ .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
            //$$ .withLocation(ResourceLocation.fromNamespaceAndPath("avel", "pipeline/example_eclipse"))
            //$$ .withVertexShader("core/position_color")
            //$$ .withFragmentShader("core/position_color")
            //$$ .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            //$$ .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR)
            //$$ .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
            //$$ .withCull(false)
            //$$ .build();
    //$$ private static final Vector4f WEIGHT_MODULATOR = new Vector4f();
    //$$ private static final Matrix4f SUN_POSE = new Matrix4f();
    //$$ private static GpuBuffer eclipseMesh;
//#else
    private static final float DEGREES_PER_DAY = 360.0f;
//#endif

    @Override
    public String id() {
        return "eclipse";
    }

    @Override
    public void enable(AvelApi api) {
        api.registerOwner(OWNER);
        AvelOverride eclipse = AvelOverride.of(OWNER).fading(FADE, FADE);
        api.sceneControl().setVec3(eclipse, AvelSceneValue.SKY_COLOR, ECLIPSE_SKY_COLOR);
        api.sceneControl().setVec3(eclipse, AvelSceneValue.FOG_COLOR, ECLIPSE_FOG_COLOR);
        api.sceneControl().setFloat(eclipse, AvelSceneValue.SUN_GLOW, NO_SUN_GLOW);
        api.sceneControl().setFloat(eclipse, AvelSceneValue.STAR_BRIGHTNESS, DAYTIME_STARS);
        api.sceneControl().setFloat(eclipse, AvelSceneValue.EXPOSURE, DIMMED_EXPOSURE);
        api.elementControl().setRenderer(eclipse, AvelSkyElement.SUN, AvelExampleEclipse::drawEclipsedSun, false);
    }

    @Override
    public void disable(AvelApi api) {
        api.clearOverrides(OWNER);
    }

    private static void addDiscSlice(BufferBuilder builder, Matrix4f pose, double startAngle, double endAngle, float weight) {
        addVertex(builder, pose, 0.0, 0.0f, DISC_SHADE, DISC_SHADE, DISC_SHADE, weight);
        addVertex(builder, pose, startAngle, DISC_RADIUS, DISC_SHADE, DISC_SHADE, DISC_SHADE, weight);
        addVertex(builder, pose, endAngle, DISC_RADIUS, DISC_SHADE, DISC_SHADE, DISC_SHADE, weight);
    }

    private static void addCoronaSlice(BufferBuilder builder, Matrix4f pose, double startAngle, double endAngle, float weight) {
        float innerAlpha = CORONA_INNER_ALPHA * weight;
        float red = CORONA_COLOR.x();
        float green = CORONA_COLOR.y();
        float blue = CORONA_COLOR.z();
        addVertex(builder, pose, startAngle, DISC_RADIUS, red, green, blue, innerAlpha);
        addVertex(builder, pose, startAngle, CORONA_RADIUS, red, green, blue, 0.0f);
        addVertex(builder, pose, endAngle, CORONA_RADIUS, red, green, blue, 0.0f);
        addVertex(builder, pose, startAngle, DISC_RADIUS, red, green, blue, innerAlpha);
        addVertex(builder, pose, endAngle, CORONA_RADIUS, red, green, blue, 0.0f);
        addVertex(builder, pose, endAngle, DISC_RADIUS, red, green, blue, innerAlpha);
    }

    private static void addVertex(BufferBuilder builder, Matrix4f pose, double angle, float radius, float red, float green, float blue, float alpha) {
        float x = (float) Math.cos(angle) * radius;
        float z = (float) Math.sin(angle) * radius;
//#if MC >= 1.21.1
        builder.addVertex(pose, x, SKY_SPRITE_DISTANCE, z).setColor(red, green, blue, alpha);
//#else
        //$$ builder.vertex(pose, x, SKY_SPRITE_DISTANCE, z).color(red, green, blue, alpha).endVertex();
//#endif
    }

//#if MC >= 26.3
    //$$ private static void drawEclipsedSun(AvelElementRenderer.Context context) {
        //$$ if (Minecraft.getInstance().level == null) return;
        //$$ if (eclipseMesh == null) eclipseMesh = buildEclipseMesh();
        //$$ float sunAngleDegrees = Minecraft.getInstance().gameRenderer.getMainCamera().attributeProbe().getValue(EnvironmentAttributes.SUN_ANGLE, context.partialTick());
        //$$ SUN_POSE.set(context.modelView()).rotateY((float) Math.toRadians(SUN_PATH_YAW_DEGREES)).rotateX((float) Math.toRadians(sunAngleDegrees));
        //$$ GpuBufferSlice transforms = RenderSystem.getDynamicUniforms().writeTransform(SUN_POSE, WEIGHT_MODULATOR.set(1.0f, 1.0f, 1.0f, context.weight()));
        //$$ RenderPass renderPass = context.renderPass();
        //$$ renderPass.setPipeline(RenderSystem.getCompiledPipeline(ECLIPSE_PIPELINE));
        //$$ renderPass.setUniform("DynamicTransforms", transforms);
        //$$ renderPass.setVertexBuffer(0, eclipseMesh.slice());
        //$$ renderPass.draw(CIRCLE_SEGMENTS * VERTICES_PER_SEGMENT, 1, 0, 0);
    //$$ }
//$$
    //$$ private static GpuBuffer buildEclipseMesh() {
        //$$ Matrix4f identity = new Matrix4f();
        //$$ int vertexBytes = CIRCLE_SEGMENTS * VERTICES_PER_SEGMENT * DefaultVertexFormat.POSITION_COLOR.getVertexSize();
        //$$ try (ByteBufferBuilder bytes = ByteBufferBuilder.exactlySized(vertexBytes)) {
            //$$ BufferBuilder builder = new BufferBuilder(bytes, PrimitiveTopology.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
            //$$ for (int segment = 0; segment < CIRCLE_SEGMENTS; segment++) {
                //$$ double startAngle = Math.PI * 2.0 * segment / CIRCLE_SEGMENTS;
                //$$ double endAngle = Math.PI * 2.0 * (segment + 1) / CIRCLE_SEGMENTS;
                //$$ addDiscSlice(builder, identity, startAngle, endAngle, 1.0f);
                //$$ addCoronaSlice(builder, identity, startAngle, endAngle, 1.0f);
            //$$ }
            //$$ try (MeshData mesh = builder.buildOrThrow()) {
                //$$ return RenderSystem.getDevice().createBuffer(() -> "Avel example eclipse", GpuBuffer.USAGE_VERTEX, mesh.vertexBuffer());
            //$$ }
        //$$ }
    //$$ }
//#else
    private static void drawEclipsedSun(AvelElementRenderer.Context context) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        float sunAngleDegrees = level.getTimeOfDay(context.partialTick()) * DEGREES_PER_DAY;
        Matrix4f pose = new Matrix4f(context.modelView()).rotateY((float) Math.toRadians(SUN_PATH_YAW_DEGREES)).rotateX((float) Math.toRadians(sunAngleDegrees));
        RenderSystem.enableBlend();
        blendOverWithCoverage();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        drawDiscAndCorona(pose, context.weight());
        restoreVanillaSkySpriteBlend();
    }

    private static void drawDiscAndCorona(Matrix4f pose, float weight) {
        BufferBuilder builder = beginTriangles();
        for (int segment = 0; segment < CIRCLE_SEGMENTS; segment++) {
            double startAngle = Math.PI * 2.0 * segment / CIRCLE_SEGMENTS;
            double endAngle = Math.PI * 2.0 * (segment + 1) / CIRCLE_SEGMENTS;
            addDiscSlice(builder, pose, startAngle, endAngle, weight);
            addCoronaSlice(builder, pose, startAngle, endAngle, weight);
        }
        drawBuilt(builder);
    }
//#endif

//#if MC >= 1.21.1 && MC < 26.3
    private static BufferBuilder beginTriangles() {
        return Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
    }

    private static void drawBuilt(BufferBuilder builder) {
        BufferUploader.drawWithShader(builder.buildOrThrow());
    }
//#elseif MC < 1.21.1
    //$$ private static BufferBuilder beginTriangles() {
        //$$ BufferBuilder builder = Tesselator.getInstance().getBuilder();
        //$$ builder.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        //$$ return builder;
    //$$ }
//$$
    //$$ private static void drawBuilt(BufferBuilder builder) {
        //$$ BufferUploader.drawWithShader(builder.end());
    //$$ }
//#endif

//#if MC < 26.3
    private static void blendOverWithCoverage() {
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
    }

    private static void restoreVanillaSkySpriteBlend() {
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE, GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
    }
//#endif
}
