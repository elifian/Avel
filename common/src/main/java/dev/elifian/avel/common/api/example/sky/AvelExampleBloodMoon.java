package dev.elifian.avel.common.api.example.sky;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import dev.elifian.avel.common.api.AvelApi;
import dev.elifian.avel.common.api.control.AvelElementMode;
import dev.elifian.avel.common.api.control.AvelElementRenderer;
import dev.elifian.avel.common.api.control.AvelOverride;
import dev.elifian.avel.common.api.control.AvelSceneValue;
import dev.elifian.avel.common.api.control.AvelSkyElement;
import dev.elifian.avel.common.api.event.AvelDayPhase;
import dev.elifian.avel.common.api.event.AvelListener;
import dev.elifian.avel.common.api.example.AvelExample;
import java.time.Duration;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;
//#if MC >= 26.3
//$$ import com.mojang.blaze3d.vertex.ByteBufferBuilder;
//$$ import com.mojang.blaze3d.vertex.MeshData;
//$$ import com.mojang.renderpearl.api.GpuFormat;
//$$ import com.mojang.renderpearl.api.buffers.GpuBuffer;
//$$ import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
//$$ import com.mojang.renderpearl.api.commands.RenderPass;
//$$ import com.mojang.renderpearl.api.pipeline.BlendFunction;
//$$ import com.mojang.renderpearl.api.pipeline.ColorTargetState;
//$$ import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
//$$ import com.mojang.renderpearl.api.pipeline.RenderPipeline;
//$$ import java.util.Optional;
//$$ import net.minecraft.client.renderer.BindGroupLayouts;
//$$ import net.minecraft.client.renderer.texture.TextureAtlas;
//$$ import net.minecraft.client.renderer.texture.TextureAtlasSprite;
//$$ import net.minecraft.data.AtlasIds;
//$$ import net.minecraft.world.attribute.EnvironmentAttributes;
//$$ import org.joml.Vector4f;
//#else
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.GameRenderer;
//#endif

public final class AvelExampleBloodMoon implements AvelExample, AvelListener {
    private static final String OWNER = "avel:example_blood_moon";
//#if MC >= 26.3
    //$$ private static final ResourceLocation FULL_MOON_SPRITE = ResourceLocation.withDefaultNamespace("moon/full_moon");
    //$$ private static final RenderPipeline MOON_PIPELINE = RenderPipeline.builder()
            //$$ .withBindGroupLayout(BindGroupLayouts.GLOBALS)
            //$$ .withBindGroupLayout(BindGroupLayouts.PROJECTION)
            //$$ .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
            //$$ .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            //$$ .withLocation(ResourceLocation.fromNamespaceAndPath("avel", "pipeline/example_blood_moon"))
            //$$ .withVertexShader("core/position_tex")
            //$$ .withFragmentShader("core/position_tex")
            //$$ .withColorTargetState(new ColorTargetState(Optional.of(BlendFunction.OVERLAY), GpuFormat.RGBA8_UNORM, ColorTargetState.WRITE_COLOR))
            //$$ .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX)
            //$$ .withPrimitiveTopology(PrimitiveTopology.QUADS)
            //$$ .build();
    //$$ private static final Vector4f MOON_COLOR_MODULATOR = new Vector4f();
    //$$ private static final Matrix4f MOON_POSE = new Matrix4f();
    //$$ private static TextureAtlasSprite moonQuadSprite;
    //$$ private static GpuBuffer moonQuad;
//#elseif MC >= 1.21.1
    private static final ResourceLocation MOON_PHASES_TEXTURE = ResourceLocation.withDefaultNamespace("textures/environment/moon_phases.png");
//#else
    //$$ private static final ResourceLocation MOON_PHASES_TEXTURE = new ResourceLocation("textures/environment/moon_phases.png");
//#endif
    private static final Duration FADE = Duration.ofSeconds(3);
    private static final int EVENT_PRIORITY = 100;

    private static final Vector3fc BLOOD_SKY_COLOR = new Vector3f(0.45f, 0.04f, 0.04f);
    private static final Vector3fc BLOOD_FOG_COLOR = new Vector3f(0.30f, 0.03f, 0.03f);
    private static final Vector3fc BLOOD_MOON_COLOR = new Vector3f(1.0f, 0.15f, 0.10f);
    private static final float NO_SUN_GLOW = 0.0f;

    private static final Vector3fc MOON_SPRITE_TINT = new Vector3f(1.0f, 0.25f, 0.2f);
    private static final float MOON_HALF_SIZE = 40.0f;
    private static final float SKY_SPRITE_DISTANCE = 100.0f;
    private static final float FULL_MOON_U_END = 0.25f;
    private static final float FULL_MOON_V_END = 0.5f;
//#if MC < 26.3
    private static final float DEGREES_PER_DAY = 360.0f;
//#endif
    private static final double MOON_PATH_YAW_DEGREES = -90.0;

    private AvelApi api;

    @Override
    public String id() {
        return "blood_moon";
    }

    @Override
    public void enable(AvelApi api) {
        this.api = api;
        api.registerOwner(OWNER);
        api.registerListener(this);
        ClientLevel level = Minecraft.getInstance().level;
        if (level != null && isNight(level)) rise();
    }

    private static boolean isNight(ClientLevel level) {
        //#if MC >= 26.3
        //$$ return AvelDayPhase.of(level.getOverworldClockTime()) == AvelDayPhase.NIGHT;
        //#else
        return AvelDayPhase.of(level.getDayTime()) == AvelDayPhase.NIGHT;
        //#endif
    }

    @Override
    public void disable(AvelApi api) {
        api.unregisterListener(this);
        api.clearOverrides(OWNER);
    }

    @Override
    public void dayPhaseChanged(AvelDayPhase previous, AvelDayPhase current) {
        if (current == AvelDayPhase.NIGHT) rise();
        else if (previous == AvelDayPhase.NIGHT) this.api.clearOverrides(OWNER);
    }

    private void rise() {
        AvelOverride bloodMoon = AvelOverride.of(OWNER).withPriority(EVENT_PRIORITY).fading(FADE, FADE);
        this.api.sceneControl().setVec3(bloodMoon, AvelSceneValue.SKY_COLOR, BLOOD_SKY_COLOR);
        this.api.sceneControl().setVec3(bloodMoon, AvelSceneValue.FOG_COLOR, BLOOD_FOG_COLOR);
        this.api.sceneControl().setVec3(bloodMoon, AvelSceneValue.MOON_COLOR, BLOOD_MOON_COLOR);
        this.api.sceneControl().setFloat(bloodMoon, AvelSceneValue.SUN_GLOW, NO_SUN_GLOW);
        this.api.elementControl().setMode(bloodMoon, AvelSkyElement.SUN, AvelElementMode.HIDDEN);
        this.api.elementControl().setMode(bloodMoon, AvelSkyElement.CLOUDS, AvelElementMode.HIDDEN);
        this.api.elementControl().setRenderer(bloodMoon, AvelSkyElement.MOON, AvelExampleBloodMoon::drawFullMoon, false);
    }

//#if MC >= 26.3
    //$$ private static void drawFullMoon(AvelElementRenderer.Context context) {
        //$$ if (Minecraft.getInstance().level == null) return;
        //$$ TextureAtlas atlas = Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(AtlasIds.CELESTIALS);
        //$$ TextureAtlasSprite sprite = atlas.getSprite(FULL_MOON_SPRITE);
        //$$ if (sprite != moonQuadSprite) buildMoonQuad(sprite);
        //$$ MOON_POSE.set(context.modelView());
        //$$ applyMoonPath(MOON_POSE, context);
        //$$ MOON_COLOR_MODULATOR.set(MOON_SPRITE_TINT.x(), MOON_SPRITE_TINT.y(), MOON_SPRITE_TINT.z(), context.weight());
        //$$ GpuBufferSlice transforms = RenderSystem.getDynamicUniforms().writeTransform(MOON_POSE, MOON_COLOR_MODULATOR);
        //$$ RenderSystem.AutoStorageIndexBuffer quadIndices = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
        //$$ RenderPass renderPass = context.renderPass();
        //$$ renderPass.setPipeline(RenderSystem.getCompiledPipeline(MOON_PIPELINE));
        //$$ renderPass.setUniform("DynamicTransforms", transforms);
        //$$ renderPass.setUniform("Sampler0", atlas.getTextureView(), atlas.getSampler());
        //$$ renderPass.setVertexBuffer(0, moonQuad.slice());
        //$$ renderPass.setIndexBuffer(quadIndices.getBuffer(6), quadIndices.type());
        //$$ renderPass.drawIndexed(6, 1, 0, 0, 0);
    //$$ }
//$$
    //$$ private static void buildMoonQuad(TextureAtlasSprite sprite) {
        //$$ float size = MOON_HALF_SIZE;
        //$$ float below = -SKY_SPRITE_DISTANCE;
        //$$ try (ByteBufferBuilder bytes = ByteBufferBuilder.exactlySized(4 * DefaultVertexFormat.POSITION_TEX.getVertexSize())) {
            //$$ BufferBuilder builder = new BufferBuilder(bytes, PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION_TEX);
            //$$ builder.addVertex(-size, below, size).setUv(sprite.getU1(), sprite.getV1());
            //$$ builder.addVertex(size, below, size).setUv(sprite.getU0(), sprite.getV1());
            //$$ builder.addVertex(size, below, -size).setUv(sprite.getU0(), sprite.getV0());
            //$$ builder.addVertex(-size, below, -size).setUv(sprite.getU1(), sprite.getV0());
            //$$ try (MeshData mesh = builder.buildOrThrow()) {
                //$$ if (moonQuad != null) moonQuad.close();
                //$$ moonQuad = RenderSystem.getDevice().createBuffer(() -> "Avel example blood moon", GpuBuffer.USAGE_VERTEX, mesh.vertexBuffer());
                //$$ moonQuadSprite = sprite;
            //$$ }
        //$$ }
    //$$ }
//$$
    //$$ private static void applyMoonPath(Matrix4f pose, AvelElementRenderer.Context context) {
        //$$ float sunAngleDegrees = Minecraft.getInstance().gameRenderer.getMainCamera().attributeProbe().getValue(EnvironmentAttributes.SUN_ANGLE, context.partialTick());
        //$$ pose.rotateY((float) Math.toRadians(MOON_PATH_YAW_DEGREES)).rotateZ((float) Math.toRadians(context.sunPathRotation())).rotateX((float) Math.toRadians(sunAngleDegrees));
    //$$ }
//#else
    private static void drawFullMoon(AvelElementRenderer.Context context) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        Matrix4f pose = moonPathPose(context, level);
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE, GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0, MOON_PHASES_TEXTURE);
        RenderSystem.setShaderColor(MOON_SPRITE_TINT.x(), MOON_SPRITE_TINT.y(), MOON_SPRITE_TINT.z(), context.weight());
        RenderSystem.colorMask(true, true, true, false);
        drawMoonQuad(pose);
        RenderSystem.colorMask(true, true, true, true);
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
    }

    private static Matrix4f moonPathPose(AvelElementRenderer.Context context, ClientLevel level) {
        float sunAngleDegrees = level.getTimeOfDay(context.partialTick()) * DEGREES_PER_DAY;
        return new Matrix4f(context.modelView()).rotateY((float) Math.toRadians(MOON_PATH_YAW_DEGREES)).rotateZ((float) Math.toRadians(context.sunPathRotation())).rotateX((float) Math.toRadians(sunAngleDegrees));
    }
//#endif

//#if MC < 26.3 && MC >= 1.21.1
    private static void drawMoonQuad(Matrix4f pose) {
        float size = MOON_HALF_SIZE;
        float below = -SKY_SPRITE_DISTANCE;
        BufferBuilder builder = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        builder.addVertex(pose, -size, below, size).setUv(FULL_MOON_U_END, FULL_MOON_V_END);
        builder.addVertex(pose, size, below, size).setUv(0.0f, FULL_MOON_V_END);
        builder.addVertex(pose, size, below, -size).setUv(0.0f, 0.0f);
        builder.addVertex(pose, -size, below, -size).setUv(FULL_MOON_U_END, 0.0f);
        BufferUploader.drawWithShader(builder.buildOrThrow());
    }
//#elseif MC < 26.3
    //$$ private static void drawMoonQuad(Matrix4f pose) {
        //$$ float size = MOON_HALF_SIZE;
        //$$ float below = -SKY_SPRITE_DISTANCE;
        //$$ BufferBuilder builder = Tesselator.getInstance().getBuilder();
        //$$ builder.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        //$$ builder.vertex(pose, -size, below, size).uv(FULL_MOON_U_END, FULL_MOON_V_END).endVertex();
        //$$ builder.vertex(pose, size, below, size).uv(0.0f, FULL_MOON_V_END).endVertex();
        //$$ builder.vertex(pose, size, below, -size).uv(0.0f, 0.0f).endVertex();
        //$$ builder.vertex(pose, -size, below, -size).uv(FULL_MOON_U_END, 0.0f).endVertex();
        //$$ BufferUploader.drawWithShader(builder.end());
//#endif
    }
//#endif
}
