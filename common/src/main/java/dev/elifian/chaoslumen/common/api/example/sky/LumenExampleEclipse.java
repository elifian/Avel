package dev.elifian.chaoslumen.common.api.example.sky;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.elifian.chaoslumen.common.api.LumenApi;
import dev.elifian.chaoslumen.common.api.control.LumenElementRenderer;
import dev.elifian.chaoslumen.common.api.control.LumenOverride;
import dev.elifian.chaoslumen.common.api.control.LumenSceneValue;
import dev.elifian.chaoslumen.common.api.control.LumenSkyElement;
import dev.elifian.chaoslumen.common.api.example.LumenExample;
import java.time.Duration;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * Example {@code eclipse}: the moon covers the sun. A {@link LumenElementRenderer} replaces the sun with a black disc
 * inside a glowing corona, drawn unshaded with vanilla's {@code position_color} shader into the sky override buffer.
 * The disc writes alpha, so it hides the pack's own sun behind it instead of adding to it. Scene overrides darken the
 * sky and fog, switch off the pack's sun glare ({@link LumenSceneValue#SUN_GLOW}), show the stars in daylight and
 * lower the pack's exposure. Everything fades in and out over 3 s.
 */
public final class LumenExampleEclipse implements LumenExample {
    private static final String OWNER = "chaoslumen:example_eclipse";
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
    private static final float DEGREES_PER_DAY = 360.0f;
    private static final double SUN_PATH_YAW_DEGREES = -90.0;

    @Override
    public String id() {
        return "eclipse";
    }

    @Override
    public void enable(LumenApi api) {
        api.registerOwner(OWNER);
        LumenOverride eclipse = LumenOverride.of(OWNER).fading(FADE, FADE);
        api.sceneControl().setVec3(eclipse, LumenSceneValue.SKY_COLOR, ECLIPSE_SKY_COLOR);
        api.sceneControl().setVec3(eclipse, LumenSceneValue.FOG_COLOR, ECLIPSE_FOG_COLOR);
        api.sceneControl().setFloat(eclipse, LumenSceneValue.SUN_GLOW, NO_SUN_GLOW);
        api.sceneControl().setFloat(eclipse, LumenSceneValue.STAR_BRIGHTNESS, DAYTIME_STARS);
        api.sceneControl().setFloat(eclipse, LumenSceneValue.EXPOSURE, DIMMED_EXPOSURE);
        api.elementControl().setRenderer(eclipse, LumenSkyElement.SUN, LumenExampleEclipse::drawEclipsedSun, false);
    }

    @Override
    public void disable(LumenApi api) {
        api.clearOverrides(OWNER);
    }

    /**
     * Runs in place of vanilla's sun draw. The disc and corona blend "over" what lies behind them and write alpha:
     * in the sky override buffer that alpha is what covers the pack's sun (see {@link LumenElementRenderer}).
     * Vanilla draws the moon and stars next, so its additive sky sprite blend is set again afterwards.
     */
    private static void drawEclipsedSun(LumenElementRenderer.Context context) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        float sunAngleDegrees = level.getTimeOfDay(context.partialTick()) * DEGREES_PER_DAY;
        Matrix4f pose = new Matrix4f(context.modelView()).rotateY((float) Math.toRadians(SUN_PATH_YAW_DEGREES))
                .rotateX((float) Math.toRadians(sunAngleDegrees));
        RenderSystem.enableBlend();
        blendOverWithCoverage();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        drawDiscAndCorona(pose, context.weight());
        restoreVanillaSkySpriteBlend();
    }

    private static void drawDiscAndCorona(Matrix4f pose, float weight) {
//#if MC >= 1.21.1
        BufferBuilder builder =
                Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
//#else
        //$$ BufferBuilder builder = Tesselator.getInstance().getBuilder();
        //$$ builder.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
//#endif
        for (int segment = 0; segment < CIRCLE_SEGMENTS; segment++) {
            double startAngle = Math.PI * 2.0 * segment / CIRCLE_SEGMENTS;
            double endAngle = Math.PI * 2.0 * (segment + 1) / CIRCLE_SEGMENTS;
            addDiscSlice(builder, pose, startAngle, endAngle, weight);
            addCoronaSlice(builder, pose, startAngle, endAngle, weight);
        }
//#if MC >= 1.21.1
        BufferUploader.drawWithShader(builder.buildOrThrow());
//#else
        //$$ BufferUploader.drawWithShader(builder.end());
//#endif
    }

    private static void addDiscSlice(BufferBuilder builder, Matrix4f pose, double startAngle, double endAngle,
            float weight) {
        addVertex(builder, pose, 0.0, 0.0f, DISC_SHADE, DISC_SHADE, DISC_SHADE, weight);
        addVertex(builder, pose, startAngle, DISC_RADIUS, DISC_SHADE, DISC_SHADE, DISC_SHADE, weight);
        addVertex(builder, pose, endAngle, DISC_RADIUS, DISC_SHADE, DISC_SHADE, DISC_SHADE, weight);
    }

    private static void addCoronaSlice(BufferBuilder builder, Matrix4f pose, double startAngle, double endAngle,
            float weight) {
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

    private static void addVertex(BufferBuilder builder, Matrix4f pose, double angle, float radius, float red,
            float green, float blue, float alpha) {
        float x = (float) Math.cos(angle) * radius;
        float z = (float) Math.sin(angle) * radius;
//#if MC >= 1.21.1
        builder.addVertex(pose, x, SKY_SPRITE_DISTANCE, z).setColor(red, green, blue, alpha);
//#else
        //$$ builder.vertex(pose, x, SKY_SPRITE_DISTANCE, z).color(red, green, blue, alpha).endVertex();
//#endif
    }

    private static void blendOverWithCoverage() {
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA,
                GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ONE,
                GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
    }

    private static void restoreVanillaSkySpriteBlend() {
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
    }
}
