package dev.elifian.chaoslumen.common.runtime.uniform.view;

import dev.elifian.chaoslumen.common.pack.properties.LumenPackConstants;
import dev.elifian.chaoslumen.common.runtime.uniform.LumenFrameWriter;
import dev.elifian.chaoslumen.common.runtime.uniform.LumenSmoothedFloat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;

public final class LumenViewUniforms {
    private static final float NEAR_PLANE = 0.05f;
    private static final float BLOCKS_PER_CHUNK = 16.0f;
    private static final float NO_END_FLASH_BEFORE_1_21_9 = 0.0f;
    private static final float ALPHA_TEST_REFERENCE = 0.1f;
    private static final int SRGB_COLOR_SPACE = 0;
    private static final int TERRAIN_ICON_SIZE = 16;
    private static final float UNSAMPLED_CENTER_DEPTH = 0.5f;
    private static final Matrix4fc IDENTITY = new Matrix4f();

    private final float centerDepthDecayRate;
    private final LumenSmoothedFloat centerDepthSmooth = new LumenSmoothedFloat();
    private float centerDepth = UNSAMPLED_CENTER_DEPTH;
    private TextureAtlasSprite measuredAtlasSprite;
    private int blockAtlasWidth;
    private int blockAtlasHeight;
    private float far;

    public LumenViewUniforms(LumenPackConstants constants) {
        this.centerDepthDecayRate = LumenSmoothedFloat.decayRateForHalfLife(
                constants.number("centerDepthHalflife", 1.0f));
    }

    public void recordCenterDepth(float rawDepth) {
        this.centerDepth = rawDepth;
    }

    public void resetCenterDepthSmoothing() {
        this.centerDepthSmooth.reset();
    }

    public void writeDrawDefaults(LumenFrameWriter frame) {
        frame.mat4("modelViewMatrix", IDENTITY);
        frame.mat4("modelViewMatrixInverse", IDENTITY);
        frame.mat4("projectionMatrix", IDENTITY);
        frame.mat4("projectionMatrixInverse", IDENTITY);
        frame.mat4("normalMatrix", IDENTITY);
        frame.mat4("textureMatrix", IDENTITY);
        frame.vec4("lumenColorModulator", 1.0f, 1.0f, 1.0f, 1.0f);
        frame.vec4("entityColor", 0.0f, 0.0f, 0.0f, 0.0f);
    }

    public void write(LumenFrameWriter frame, Minecraft minecraft, float renderScale, int viewWidth, int viewHeight) {
        writeViewSize(frame, viewWidth, viewHeight);
        frame.scalar("near", NEAR_PLANE);
        this.far = minecraft.options.getEffectiveRenderDistance() * BLOCKS_PER_CHUNK;
        frame.scalar("far", this.far);
        frame.scalar("lumenRenderScale", renderScale);
        frame.scalar("endFlashIntensity", NO_END_FLASH_BEFORE_1_21_9);
        frame.scalar("alphaTestRef", ALPHA_TEST_REFERENCE);
        frame.integer("colorSpace", SRGB_COLOR_SPACE);
        frame.integer("currentColorSpace", SRGB_COLOR_SPACE);
        frame.integer("terrainIconSize", TERRAIN_ICON_SIZE);
        updateBlockAtlasSize(minecraft);
        frame.ivec2("atlasSize", this.blockAtlasWidth, this.blockAtlasHeight);
    }

    public float far() {
        return this.far;
    }

    public void writeCenterDepth(LumenFrameWriter frame, float frameSeconds) {
        frame.scalar("centerDepthSmooth",
                this.centerDepthSmooth.update(this.centerDepth, this.centerDepthDecayRate, frameSeconds));
    }

    private static void writeViewSize(LumenFrameWriter frame, int viewWidth, int viewHeight) {
        float width = Math.max(1, viewWidth);
        float height = Math.max(1, viewHeight);
        frame.scalar("viewWidth", width);
        frame.scalar("viewHeight", height);
        frame.scalar("aspectRatio", width / height);
        frame.vec2("texelSize", 1.0f / width, 1.0f / height);
    }

    private void updateBlockAtlasSize(Minecraft minecraft) {
        TextureAtlas blockAtlas = minecraft.getModelManager().getAtlas(TextureAtlas.LOCATION_BLOCKS);
        TextureAtlasSprite missingSprite = blockAtlas.getSprite(MissingTextureAtlasSprite.getLocation());
        if (missingSprite == this.measuredAtlasSprite) {
            return;
        }
        this.measuredAtlasSprite = missingSprite;
        measureAtlasFromSpriteExtent(missingSprite);
    }

    private void measureAtlasFromSpriteExtent(TextureAtlasSprite sprite) {
        float spriteWidthInUv = sprite.getU1() - sprite.getU0();
        float spriteHeightInUv = sprite.getV1() - sprite.getV0();
        if (spriteWidthInUv <= 0.0f || spriteHeightInUv <= 0.0f) {
            this.blockAtlasWidth = 0;
            this.blockAtlasHeight = 0;
            return;
        }
        this.blockAtlasWidth = Math.round(sprite.contents().width() / spriteWidthInUv);
        this.blockAtlasHeight = Math.round(sprite.contents().height() / spriteHeightInUv);
    }
}
