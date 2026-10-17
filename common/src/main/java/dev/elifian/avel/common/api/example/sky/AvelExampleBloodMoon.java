package dev.elifian.avel.common.api.example.sky;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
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
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;

public final class AvelExampleBloodMoon implements AvelExample, AvelListener {
    private static final String OWNER = "avel:example_blood_moon";
//#if MC >= 1.21.1
    private static final ResourceLocation MOON_PHASES_TEXTURE =
            ResourceLocation.withDefaultNamespace("textures/environment/moon_phases.png");
//#else
    //$$ private static final ResourceLocation MOON_PHASES_TEXTURE =
            //$$ new ResourceLocation("textures/environment/moon_phases.png");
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
    private static final float DEGREES_PER_DAY = 360.0f;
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
        if (level != null && AvelDayPhase.of(level.getDayTime()) == AvelDayPhase.NIGHT) {
            rise();
        }
    }

    @Override
    public void disable(AvelApi api) {
        api.unregisterListener(this);
        api.clearOverrides(OWNER);
    }

    @Override
    public void dayPhaseChanged(AvelDayPhase previous, AvelDayPhase current) {
        if (current == AvelDayPhase.NIGHT) {
            rise();
        } else if (previous == AvelDayPhase.NIGHT) {
            this.api.clearOverrides(OWNER);
        }
    }

    private void rise() {
        AvelOverride bloodMoon = AvelOverride.of(OWNER).withPriority(EVENT_PRIORITY).fading(FADE, FADE);
        this.api.sceneControl().setVec3(bloodMoon, AvelSceneValue.SKY_COLOR, BLOOD_SKY_COLOR);
        this.api.sceneControl().setVec3(bloodMoon, AvelSceneValue.FOG_COLOR, BLOOD_FOG_COLOR);
        this.api.sceneControl().setVec3(bloodMoon, AvelSceneValue.MOON_COLOR, BLOOD_MOON_COLOR);
        this.api.sceneControl().setFloat(bloodMoon, AvelSceneValue.SUN_GLOW, NO_SUN_GLOW);
        this.api.elementControl().setMode(bloodMoon, AvelSkyElement.SUN, AvelElementMode.HIDDEN);
        this.api.elementControl().setMode(bloodMoon, AvelSkyElement.CLOUDS, AvelElementMode.HIDDEN);
        this.api.elementControl().setRenderer(bloodMoon, AvelSkyElement.MOON, AvelExampleBloodMoon::drawFullMoon,
                false);
    }

    private static void drawFullMoon(AvelElementRenderer.Context context) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        Matrix4f pose = moonPathPose(context, level);
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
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
        return new Matrix4f(context.modelView()).rotateY((float) Math.toRadians(MOON_PATH_YAW_DEGREES))
                .rotateZ((float) Math.toRadians(context.sunPathRotation()))
                .rotateX((float) Math.toRadians(sunAngleDegrees));
    }

    private static void drawMoonQuad(Matrix4f pose) {
        float size = MOON_HALF_SIZE;
        float below = -SKY_SPRITE_DISTANCE;
//#if MC >= 1.21.1
        BufferBuilder builder = Tesselator.getInstance()
                .begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        builder.addVertex(pose, -size, below, size).setUv(FULL_MOON_U_END, FULL_MOON_V_END);
        builder.addVertex(pose, size, below, size).setUv(0.0f, FULL_MOON_V_END);
        builder.addVertex(pose, size, below, -size).setUv(0.0f, 0.0f);
        builder.addVertex(pose, -size, below, -size).setUv(FULL_MOON_U_END, 0.0f);
        BufferUploader.drawWithShader(builder.buildOrThrow());
//#else
        //$$ BufferBuilder builder = Tesselator.getInstance().getBuilder();
        //$$ builder.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        //$$ builder.vertex(pose, -size, below, size).uv(FULL_MOON_U_END, FULL_MOON_V_END).endVertex();
        //$$ builder.vertex(pose, size, below, size).uv(0.0f, FULL_MOON_V_END).endVertex();
        //$$ builder.vertex(pose, size, below, -size).uv(0.0f, 0.0f).endVertex();
        //$$ builder.vertex(pose, -size, below, -size).uv(FULL_MOON_U_END, 0.0f).endVertex();
        //$$ BufferUploader.drawWithShader(builder.end());
//#endif
    }
}
