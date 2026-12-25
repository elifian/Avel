package dev.elifian.avel.common.runtime.draw;

import dev.elifian.avel.common.api.material.AvelEmission;
import dev.elifian.avel.common.glsl.directive.AvelAlphaTest;
import dev.elifian.avel.common.glsl.layout.AvelFrameLayout;
import dev.elifian.avel.common.runtime.chunk.AvelBufferMotion;
import dev.elifian.avel.common.runtime.chunk.AvelChunkDrawTransform;
import dev.elifian.avel.common.runtime.host.AvelRuntime.TerrainLayer;
import dev.elifian.avel.common.runtime.material.AvelObjectDrawEffects;
import dev.elifian.avel.common.runtime.program.AvelUniformBlocks;
import dev.elifian.avel.common.runtime.texture.AvelPbrTextures;
import dev.elifian.avel.common.runtime.uniform.AvelFrameWriter;
import dev.elifian.avel.common.runtime.uniform.view.AvelChunkTransformUniforms;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector4fc;
//#if MC < 26.3
import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexBuffer;
import dev.elifian.avel.common.runtime.texture.target.AvelTextureSizes;
import dev.elifian.avel.common.runtime.uniform.AvelBlendTracker;
import java.nio.FloatBuffer;
import net.minecraft.client.renderer.ShaderInstance;
//#endif
//#if MC >= 26.3
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBlend;
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
//$$ import org.joml.Vector3fc;
//$$ import org.lwjgl.opengl.GL11;
//#endif

public final class AvelDrawUniforms {
    private static final Matrix4fc IDENTITY = new Matrix4f();
    private static final Matrix4fc FULLSCREEN_PROJECTION = new Matrix4f().setOrtho(0.0F, 1.0F, 0.0F, 1.0F, -1.0F, 1.0F);
    private static final int PACKED_WIDTH_SHIFT = 32;
    private static final int MODEL_VIEW = AvelFrameLayout.offset("modelViewMatrix");
    private static final int MODEL_VIEW_INVERSE = AvelFrameLayout.offset("modelViewMatrixInverse");
    private static final int NORMAL_MATRIX = AvelFrameLayout.offset("normalMatrix");
    private static final int PROJECTION = AvelFrameLayout.offset("projectionMatrix");
    private static final int PROJECTION_INVERSE = AvelFrameLayout.offset("projectionMatrixInverse");
    private static final int TEXTURE_MATRIX = AvelFrameLayout.offset("textureMatrix");
    private static final int PROJECTION_NEAR = AvelFrameLayout.offset("avelProjectionNear");
    private static final int PROJECTION_FAR = AvelFrameLayout.offset("avelProjectionFar");
    private static final int COLOR_MODULATOR = AvelFrameLayout.offset("avelColorModulator");
    private static final int BLEND_FUNC = AvelFrameLayout.offset("blendFunc");
    private static final int CHUNK_OFFSET = AvelFrameLayout.offset("chunkOffset");
    private static final int ALPHA_TEST_REF = AvelFrameLayout.offset("alphaTestRef");
    private static final int ALBEDO_SIZE = AvelFrameLayout.offset("gtextureSize");
    private static final int ATLAS_SIZE = AvelFrameLayout.offset("atlasSize");
    private static final int RENDER_STAGE = AvelFrameLayout.offset("renderStage");
    private static final int SKY_OBJECT = AvelFrameLayout.offset("avelSkyObject");
    private static final int ALPHA_FUNC = AvelFrameLayout.offset("avelAlphaFunc");
    private static final int SHADOW_PASS = AvelFrameLayout.offset("avelShadowPass");
    private static final int ENTITY_ID = AvelFrameLayout.offset("entityId");
    private static final int BLOCK_ENTITY_ID = AvelFrameLayout.offset("blockEntityId");
    private static final int ITEM_ID = AvelFrameLayout.offset("currentRenderedItemId");
    private static final int IS_INVISIBLE = AvelFrameLayout.offset("is_invisible");
    private static final int DRAW_EMISSION = AvelFrameLayout.offset("avelDrawEmission");
    private static final int DRAW_FLAGS = AvelFrameLayout.offset("avelDrawFlags");
    private static final int ENTITY_MOTION = AvelFrameLayout.offset("avelEntityMotion");
    private static final int HAND_MOTION = AvelFrameLayout.offset("avelHandMotion");
    private static final Matrix4fc UNKNOWN_HAND_MOTION = new Matrix4f().zero();
    private static final int OBJECT_GLOW = AvelFrameLayout.offset("avelObjectGlow");
    private static final int OBJECT_OUTLINE = AvelFrameLayout.offset("avelObjectOutline");
    private static final int OBJECT_DISSOLVE = AvelFrameLayout.offset("avelObjectDissolve");
    private static final int OBJECT_DISSOLVE_EDGE = AvelFrameLayout.offset("avelObjectDissolveEdge");

    private final AvelUniformBlocks uniformBlocks;
    private final AvelFrameWriter frame;
    private final AvelPbrTextures pbrTextures;
    private final Matrix4f drawModelView = new Matrix4f();
    private final Matrix4f drawProjection = new Matrix4f();
    private final Matrix4f derivedMatrix = new Matrix4f();
    private final Matrix4f transformedModelView = new Matrix4f();
    private final AvelChunkTransformUniforms chunkTransformUniforms;
    private final AvelBufferMotion mainBufferMotion = new AvelBufferMotion();
    private final AvelBufferMotion regionBufferMotion = new AvelBufferMotion();
    private AvelBufferMotion bufferMotion = this.mainBufferMotion;
    private AvelRenderStage renderStage = AvelRenderStage.NONE;
    private final Matrix4f jitteredProjection = new Matrix4f();
    private boolean isShadowPass;
    private float jitterNdcX;
    private float jitterNdcY;
    private float jitterScaleX = 1.0F;
    private float jitterScaleY = 1.0F;

    public AvelDrawUniforms(AvelUniformBlocks uniformBlocks, AvelPbrTextures pbrTextures) {
        this.uniformBlocks = uniformBlocks;
        this.frame = uniformBlocks.frame();
        this.pbrTextures = pbrTextures;
        this.chunkTransformUniforms = new AvelChunkTransformUniforms(this.frame);
    }

    //#if MC >= 26.3
    //$$ public void resetForFrame(ChaosGpuTexture blockAtlas, Matrix4fc cameraView) {
    //#else
    public void resetForFrame(int blockAtlasTextureId, Matrix4fc cameraView) {
    //#endif
        this.pbrTextures.beginFrame();
        beginChunkTransformFrame(cameraView);
        this.frame.integerAt(IS_INVISIBLE, 0);
        writeShadowPassFlag(false);
        resetChunkOffset();
        resetColorModulator();
        this.frame.ivec4At(BLEND_FUNC, 0, 0, 0, 0);
        writeHandMotion(UNKNOWN_HAND_MOTION);
        //#if MC >= 26.3
        //$$ this.blockAtlas = blockAtlas;
        //#endif
        //#if MC >= 26.3
        //$$ writeAlbedoTexture(blockAtlas);
        //#else
        writeAlbedoTexture(blockAtlasTextureId);
        //#endif
        enterRenderStage(AvelRenderStage.NONE, AvelFrameLayout.SKY_OBJECT_NONE);
    }

    AvelRenderStage renderStage() {
        return this.renderStage;
    }

    public void enterRenderStage(AvelRenderStage stage, int skyObject) {
        this.renderStage = stage;
        writeDrawRenderStage(stage, skyObject);
    }

    public void writeDrawRenderStage(AvelRenderStage stage, int skyObject) {
        this.frame.integerAt(RENDER_STAGE, stage.macroValue());
        this.frame.integerAt(SKY_OBJECT, skyObject);
    }

    void writeVanillaDrawRenderStage(AvelRenderStage stage) {
        this.frame.integerAt(RENDER_STAGE, stage.macroValue());
    }

    public void setJitter(float ndcX, float ndcY) {
        this.jitterNdcX = ndcX;
        this.jitterNdcY = ndcY;
    }

    public boolean isJittered() {
        return this.jitterNdcX != 0.0F || this.jitterNdcY != 0.0F;
    }

    public void writeShadowPassFlag(boolean isShadowPass) {
        this.isShadowPass = isShadowPass;
        this.frame.integerAt(SHADOW_PASS, isShadowPass ? 1 : 0);
    }

    public void writeDrawEmission(AvelEmission emission) {
        this.frame.vec4At(DRAW_EMISSION, emission.strength(), emission.brightnessThreshold(), 0.0f, 0.0f);
    }

    void writeDrawFlags(int flags) {
        this.frame.integerAt(DRAW_FLAGS, flags);
    }

    public void writeObjectEffects(AvelObjectDrawEffects effects) {
        writeVec4(OBJECT_GLOW, effects.glow());
        writeVec4(OBJECT_OUTLINE, effects.outline());
        writeVec4(OBJECT_DISSOLVE, effects.dissolve());
        writeVec4(OBJECT_DISSOLVE_EDGE, effects.dissolveEdge());
    }

    public void writeEntityMotion(float x, float y, float z) {
        this.frame.vec3At(ENTITY_MOTION, x, y, z);
    }

    /** Writes the motion of the first-person hand draws that follow; a zero matrix marks their pose as unknown. */
    public void writeHandMotion(Matrix4fc motion) {
        this.frame.mat4At(HAND_MOTION, motion);
    }

    private void writeVec4(int offset, Vector4fc value) {
        this.frame.vec4At(offset, value.x(), value.y(), value.z(), value.w());
    }

    public void resetChunkOffset() {
        this.frame.vec3At(CHUNK_OFFSET, 0.0f, 0.0f, 0.0f);
        AvelChunkDrawTransform.clearSection();
    }

    /** Writes the draw state of a terrain layer's batches: its render stage, no chunk offset and the layer's alpha test. */
    void writeTerrainDraw(TerrainLayer layer) {
        writeDrawRenderStage(AvelRenderStage.forTerrainLayer(layer), AvelFrameLayout.SKY_OBJECT_NONE);
        resetChunkOffset();
        writeAlphaTest(AvelDrawClass.terrainAlphaTest(layer));
    }

    public void writeAlphaTest(AvelAlphaTest test) {
        this.frame.integerAt(ALPHA_FUNC, test.function().ordinal());
        this.frame.scalarAt(ALPHA_TEST_REF, test.reference());
    }

    public void writeMaterialIds(int entityId, int blockEntityId, int itemId) {
        this.frame.integerAt(ENTITY_ID, entityId);
        this.frame.integerAt(BLOCK_ENTITY_ID, blockEntityId);
        this.frame.integerAt(ITEM_ID, itemId);
    }

    private void writeAtlasSize(long atlasSize) {
        this.frame.ivec2At(ATLAS_SIZE, packedWidth(atlasSize), packedHeight(atlasSize));
    }

    /** Sends the values written so far to the frame block; a draw reads them only after this. */
    void upload() {
        this.uniformBlocks.uploadFrameChanges();
    }

    void writeDrawMatrices(Matrix4fc modelView, Matrix4fc projection) {
        writeMatrices(modelView, projection);
        this.uniformBlocks.uploadFrameChanges();
    }

    public void writeFullscreenState() {
        writeDrawRenderStage(AvelRenderStage.NONE, AvelFrameLayout.SKY_OBJECT_NONE);
        writeUntransformedModelView(IDENTITY);
        writeProjection(FULLSCREEN_PROJECTION);
        this.frame.mat4At(TEXTURE_MATRIX, IDENTITY);
        this.uniformBlocks.uploadFrameChanges();
    }

    public void beginRegion(Matrix4fc cameraView, Vec3 camera, float scaleX, float scaleY) {
        AvelChunkDrawTransform.beginRegion(camera.x, camera.y, camera.z);
        this.bufferMotion = this.regionBufferMotion;
        this.bufferMotion.beginFrame(cameraView, camera.x, camera.y, camera.z);
        this.jitterScaleX = 1.0F / scaleX;
        this.jitterScaleY = 1.0F / scaleY;
        this.chunkTransformUniforms.forgetWrittenValues();
        this.chunkTransformUniforms.writeCurrentTransform();
        resetChunkOffset();
    }

    public void endRegion() {
        AvelChunkDrawTransform.restoreHistory();
        this.bufferMotion = this.mainBufferMotion;
        this.jitterScaleX = 1.0F;
        this.jitterScaleY = 1.0F;
        this.chunkTransformUniforms.forgetWrittenValues();
        this.chunkTransformUniforms.writeCurrentTransform();
        resetChunkOffset();
    }

    private void beginChunkTransformFrame(Matrix4fc cameraView) {
        Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        AvelChunkDrawTransform.beginFrame(camera.x, camera.y, camera.z);
        this.bufferMotion.beginFrame(cameraView, camera.x, camera.y, camera.z);
        this.chunkTransformUniforms.forgetWrittenValues();
        this.chunkTransformUniforms.writeCurrentTransform();
    }

    private void resetColorModulator() {
        this.frame.vec4At(COLOR_MODULATOR, 1.0f, 1.0f, 1.0f, 1.0f);
    }

    private void writeMatrices(Matrix4fc modelView, Matrix4fc projection) {
        writeModelView(modelView);
        writeProjection(projection);
    }

    private void writeModelView(Matrix4fc drawModelView) {
        this.chunkTransformUniforms.writeCurrentTransform();
        if (!AvelChunkDrawTransform.isTransformed()) {
            writeUntransformedModelView(drawModelView);
            return;
        }
        writeUntransformedModelView(drawModelView.mul(AvelChunkDrawTransform.cameraRelativeModel(), this.transformedModelView));
    }

    private void writeUntransformedModelView(Matrix4fc modelView) {
        if (this.frame.mat4Equals(MODEL_VIEW, modelView)) return;
        this.frame.mat4At(MODEL_VIEW, modelView);
        this.derivedMatrix.set(modelView).invert();
        this.frame.mat4At(MODEL_VIEW_INVERSE, this.derivedMatrix);
        this.frame.mat4At(NORMAL_MATRIX, this.derivedMatrix.transpose());
    }

    private void writeProjection(Matrix4fc unjittered) {
        Matrix4fc projection = unjittered;
        if (!this.isShadowPass && unjittered.m23() != 0.0F && (this.jitterNdcX != 0.0F || this.jitterNdcY != 0.0F)) {
            projection = unjittered.translateLocal(this.jitterNdcX * this.jitterScaleX, this.jitterNdcY * this.jitterScaleY, 0.0F, this.jitteredProjection);
        }
        if (this.frame.mat4Equals(PROJECTION, projection)) return;
        this.frame.mat4At(PROJECTION, projection);
        this.derivedMatrix.set(projection).invert();
        this.frame.mat4At(PROJECTION_INVERSE, this.derivedMatrix);
        if (unjittered.m23() != 0.0F) {
            this.frame.scalarAt(PROJECTION_NEAR, unjittered.m32() / (unjittered.m22() - 1.0F));
            this.frame.scalarAt(PROJECTION_FAR, unjittered.m32() / (unjittered.m22() + 1.0F));
        }
    }

    private static int packedWidth(long packedSize) {
        return (int) (packedSize >>> PACKED_WIDTH_SHIFT);
    }

    private static int packedHeight(long packedSize) {
        return (int) packedSize;
    }

    //#if MC < 26.3
    private final Matrix4f drawTextureMatrix = new Matrix4f();
    private ShaderInstance capturedShader;

    public void jitterProjection(Uniform projection) {
        Matrix4f unjittered = RenderSystem.getProjectionMatrix();
        if (!this.isShadowPass && unjittered.m23() != 0.0F && isJittered()) {
            projection.set(unjittered.translateLocal(this.jitterNdcX, this.jitterNdcY, 0.0F, this.jitteredProjection));
        }
    }

    void writeVanillaShaderUniforms(ShaderInstance shader) {
        this.capturedShader = shader;
        readModelViewOf(shader);
        readProjectionOf(shader);
        selectSectionOf(shader);
        writeMatrices(this.drawModelView, this.drawProjection);
        writeColorModulatorOf(shader);
        writeTextureMatrixOf(shader);
        writeChunkOffsetOf(shader);
        writeAlbedoTexture(RenderSystem.getShaderTexture(0));
        writeBlendFunction();
    }

    void captureVanillaUniform(Uniform uniform) {
        ShaderInstance shader = this.capturedShader;
        if (uniform == shader.CHUNK_OFFSET) {
            writeChunkOffset(uniform.getFloatBuffer());
            selectSectionAt(uniform.getFloatBuffer());
        } else if (uniform == shader.MODEL_VIEW_MATRIX) {
            this.drawModelView.set(0, uniform.getFloatBuffer());
            writeModelView(this.drawModelView);
        } else if (uniform == shader.PROJECTION_MATRIX) {
            this.drawProjection.set(0, uniform.getFloatBuffer());
            writeProjection(this.drawProjection);
        } else if (uniform == shader.COLOR_MODULATOR) {
            writeColorModulator(uniform.getFloatBuffer());
        } else if (uniform == shader.TEXTURE_MATRIX) {
            writeTextureMatrix(uniform.getFloatBuffer());
        }
    }

    public void writeBufferMotion(VertexBuffer drawnStaticBuffer) {
        Uniform chunkOffset = this.capturedShader == null ? null : this.capturedShader.CHUNK_OFFSET;
        Matrix4fc motion = drawnStaticBuffer == null || this.isShadowPass || AvelChunkDrawTransform.isTransformed() ? null : this.bufferMotion.motionOf(drawnStaticBuffer, this.drawModelView, chunkOffset == null ? null : chunkOffset.getFloatBuffer());
        if (motion == null) this.chunkTransformUniforms.writeCurrentTransform();
        else this.chunkTransformUniforms.writeMotion(motion);
    }

    private void selectSectionOf(ShaderInstance shader) {
        Uniform chunkOffset = shader.CHUNK_OFFSET;
        if (chunkOffset == null) {
            AvelChunkDrawTransform.clearSection();
            return;
        }
        AvelChunkDrawTransform.selectSectionAt(chunkOffset.getFloatBuffer());
    }

    private void selectSectionAt(FloatBuffer chunkOffset) {
        if (AvelChunkDrawTransform.selectSectionAt(chunkOffset)) writeModelView(this.drawModelView);
    }

    private void readModelViewOf(ShaderInstance shader) {
        if (shader.MODEL_VIEW_MATRIX != null) this.drawModelView.set(0, shader.MODEL_VIEW_MATRIX.getFloatBuffer());
        else this.drawModelView.set(RenderSystem.getModelViewMatrix());
    }

    private void readProjectionOf(ShaderInstance shader) {
        if (shader.PROJECTION_MATRIX != null) this.drawProjection.set(0, shader.PROJECTION_MATRIX.getFloatBuffer());
        else this.drawProjection.set(RenderSystem.getProjectionMatrix());
    }

    private void writeColorModulatorOf(ShaderInstance shader) {
        Uniform colorModulator = shader.COLOR_MODULATOR;
        if (colorModulator != null) writeColorModulator(colorModulator.getFloatBuffer());
        else resetColorModulator();
    }

    private void writeTextureMatrixOf(ShaderInstance shader) {
        Uniform textureMatrix = shader.TEXTURE_MATRIX;
        if (textureMatrix != null) writeTextureMatrix(textureMatrix.getFloatBuffer());
        else this.frame.mat4At(TEXTURE_MATRIX, IDENTITY);
    }

    private void writeTextureMatrix(FloatBuffer matrix) {
        this.frame.mat4At(TEXTURE_MATRIX, this.drawTextureMatrix.set(0, matrix));
    }

    private void writeChunkOffsetOf(ShaderInstance shader) {
        Uniform chunkOffset = shader.CHUNK_OFFSET;
        if (chunkOffset != null) writeChunkOffset(chunkOffset.getFloatBuffer());
        else resetChunkOffset();
    }

    private void writeColorModulator(FloatBuffer rgba) {
        this.frame.vec4At(COLOR_MODULATOR, rgba.get(0), rgba.get(1), rgba.get(2), rgba.get(3));
    }

    private void writeChunkOffset(FloatBuffer xyz) {
        this.frame.vec3At(CHUNK_OFFSET, xyz.get(0), xyz.get(1), xyz.get(2));
    }

    private void writeBlendFunction() {
        if (AvelBlendTracker.isEnabled()) {
            this.frame.ivec4At(BLEND_FUNC, AvelBlendTracker.sourceRgb(), AvelBlendTracker.destinationRgb(), AvelBlendTracker.sourceAlpha(), AvelBlendTracker.destinationAlpha());
        } else {
            this.frame.ivec4At(BLEND_FUNC, 0, 0, 0, 0);
        }
    }
    //#endif

    //#if MC >= 26.3
    //$$ void writeAlbedoTexture(ChaosGpuTexture albedo) {
        //$$ this.frame.ivec2At(ALBEDO_SIZE, albedo.width(), albedo.height());
        //$$ writeAtlasSize(this.pbrTextures.atlasSize(albedo));
    //$$ }
//$$
    //$$ private static final int[] GL_BLEND_FACTORS = {GL11.GL_ZERO, GL11.GL_ONE, GL11.GL_SRC_COLOR, GL11.GL_ONE_MINUS_SRC_COLOR, GL11.GL_DST_COLOR, GL11.GL_ONE_MINUS_DST_COLOR, GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_DST_ALPHA, GL11.GL_ONE_MINUS_DST_ALPHA, GL11.GL_SRC_ALPHA_SATURATE};
//$$
    //$$ private final Matrix4f shadowProjection = new Matrix4f();
    //$$ private ChaosGpuTexture blockAtlas;
//$$
    //$$ public void setShadowProjection(Matrix4fc projection) {
        //$$ this.shadowProjection.set(projection);
    //$$ }
//$$
    //$$ void writeHostDraw(Matrix4fc modelView, Matrix4fc projection, Matrix4fc textureMatrix, Vector4fc colorModulator, Vector3fc chunkOffset, ChaosGpuTexture albedo, ChaosGpuBlend blend) {
        //$$ this.frame.vec3At(CHUNK_OFFSET, chunkOffset.x(), chunkOffset.y(), chunkOffset.z());
        //$$ writeVec4(COLOR_MODULATOR, colorModulator);
        //$$ this.frame.mat4At(TEXTURE_MATRIX, textureMatrix);
        //$$ if (albedo != null) writeAlbedoTexture(albedo);
        //$$ writeBlendFunction(blend);
        //$$ writeMatrices(modelView, this.isShadowPass ? this.shadowProjection : projection);
        //$$ this.uniformBlocks.uploadFrameChanges();
    //$$ }
//$$
    //$$ void writeTerrainDraw(ChaosGpuBlend blend) {
        //$$ resetColorModulator();
        //$$ this.frame.mat4At(TEXTURE_MATRIX, IDENTITY);
        //$$ writeAlbedoTexture(this.blockAtlas);
        //$$ writeBlendFunction(blend);
    //$$ }
//$$
    //$$ private void writeBlendFunction(ChaosGpuBlend blend) {
        //$$ if (blend == null || !blend.enabled()) {
            //$$ this.frame.ivec4At(BLEND_FUNC, 0, 0, 0, 0);
            //$$ return;
        //$$ }
        //$$ this.frame.ivec4At(BLEND_FUNC, GL_BLEND_FACTORS[blend.srcRgb().ordinal()], GL_BLEND_FACTORS[blend.dstRgb().ordinal()], GL_BLEND_FACTORS[blend.srcAlpha().ordinal()], GL_BLEND_FACTORS[blend.dstAlpha().ordinal()]);
    //$$ }
    //#else
    void writeAlbedoTexture(int albedoTextureId) {
        long albedoSize = AvelTextureSizes.size(albedoTextureId);
        this.frame.ivec2At(ALBEDO_SIZE, packedWidth(albedoSize), packedHeight(albedoSize));
        writeAtlasSize(this.pbrTextures.atlasSize(albedoTextureId));
    }
    //#endif
}
