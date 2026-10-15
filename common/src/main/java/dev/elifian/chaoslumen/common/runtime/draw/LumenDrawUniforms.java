package dev.elifian.chaoslumen.common.runtime.draw;

import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexBuffer;
import dev.elifian.chaoslumen.common.api.material.LumenEmission;
import dev.elifian.chaoslumen.common.pack.properties.directive.LumenAlphaTest;
import dev.elifian.chaoslumen.common.runtime.chunk.LumenBufferMotion;
import dev.elifian.chaoslumen.common.runtime.chunk.LumenChunkDrawTransform;
import dev.elifian.chaoslumen.common.runtime.material.LumenObjectDrawEffects;
import dev.elifian.chaoslumen.common.runtime.pass.LumenRenderStage;
import dev.elifian.chaoslumen.common.runtime.program.LumenUniformBlocks;
import dev.elifian.chaoslumen.common.runtime.texture.LumenPbrTextures;
import dev.elifian.chaoslumen.common.runtime.texture.target.LumenTextureSizes;
import dev.elifian.chaoslumen.common.runtime.uniform.LumenBlendTracker;
import dev.elifian.chaoslumen.common.runtime.uniform.LumenFrameLayout;
import dev.elifian.chaoslumen.common.runtime.uniform.LumenFrameWriter;
import dev.elifian.chaoslumen.common.runtime.uniform.view.LumenChunkTransformUniforms;
import java.nio.FloatBuffer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector4fc;

public final class LumenDrawUniforms {
    private static final Matrix4fc IDENTITY = new Matrix4f();
    private static final Matrix4fc FULLSCREEN_PROJECTION = new Matrix4f().setOrtho(0.0F, 1.0F, 0.0F, 1.0F, -1.0F, 1.0F);
    private static final int PACKED_WIDTH_SHIFT = 32;
    private static final int MODEL_VIEW = LumenFrameLayout.offset("modelViewMatrix");
    private static final int MODEL_VIEW_INVERSE = LumenFrameLayout.offset("modelViewMatrixInverse");
    private static final int NORMAL_MATRIX = LumenFrameLayout.offset("normalMatrix");
    private static final int PROJECTION = LumenFrameLayout.offset("projectionMatrix");
    private static final int PROJECTION_INVERSE = LumenFrameLayout.offset("projectionMatrixInverse");
    private static final int TEXTURE_MATRIX = LumenFrameLayout.offset("textureMatrix");
    private static final int PROJECTION_NEAR = LumenFrameLayout.offset("lumenProjectionNear");
    private static final int PROJECTION_FAR = LumenFrameLayout.offset("lumenProjectionFar");
    private static final int COLOR_MODULATOR = LumenFrameLayout.offset("lumenColorModulator");
    private static final int BLEND_FUNC = LumenFrameLayout.offset("blendFunc");
    private static final int CHUNK_OFFSET = LumenFrameLayout.offset("chunkOffset");
    private static final int ALPHA_TEST_REF = LumenFrameLayout.offset("alphaTestRef");
    private static final int ALBEDO_SIZE = LumenFrameLayout.offset("gtextureSize");
    private static final int ATLAS_SIZE = LumenFrameLayout.offset("atlasSize");
    private static final int RENDER_STAGE = LumenFrameLayout.offset("renderStage");
    private static final int SKY_OBJECT = LumenFrameLayout.offset("lumenSkyObject");
    private static final int ALPHA_FUNC = LumenFrameLayout.offset("lumenAlphaFunc");
    private static final int SHADOW_PASS = LumenFrameLayout.offset("lumenShadowPass");
    private static final int ENTITY_ID = LumenFrameLayout.offset("entityId");
    private static final int BLOCK_ENTITY_ID = LumenFrameLayout.offset("blockEntityId");
    private static final int ITEM_ID = LumenFrameLayout.offset("currentRenderedItemId");
    private static final int IS_INVISIBLE = LumenFrameLayout.offset("is_invisible");
    private static final int DRAW_EMISSION = LumenFrameLayout.offset("lumenDrawEmission");
    private static final int DRAW_FLAGS = LumenFrameLayout.offset("lumenDrawFlags");
    private static final int ENTITY_MOTION = LumenFrameLayout.offset("lumenEntityMotion");
    private static final int OBJECT_GLOW = LumenFrameLayout.offset("lumenObjectGlow");
    private static final int OBJECT_OUTLINE = LumenFrameLayout.offset("lumenObjectOutline");
    private static final int OBJECT_DISSOLVE = LumenFrameLayout.offset("lumenObjectDissolve");
    private static final int OBJECT_DISSOLVE_EDGE = LumenFrameLayout.offset("lumenObjectDissolveEdge");

    private final LumenUniformBlocks uniformBlocks;
    private final LumenFrameWriter frame;
    private final LumenPbrTextures pbrTextures;
    private final Matrix4f drawModelView = new Matrix4f();
    private final Matrix4f drawProjection = new Matrix4f();
    private final Matrix4f derivedMatrix = new Matrix4f();
    private final Matrix4f transformedModelView = new Matrix4f();
    private final LumenChunkTransformUniforms chunkTransformUniforms;
    private final LumenBufferMotion bufferMotion = new LumenBufferMotion();
    private LumenRenderStage renderStage = LumenRenderStage.NONE;
    private ShaderInstance capturedShader;
    private final Matrix4f jitteredProjection = new Matrix4f();
    private boolean isShadowPass;
    private float jitterNdcX;
    private float jitterNdcY;

    public LumenDrawUniforms(LumenUniformBlocks uniformBlocks, LumenPbrTextures pbrTextures) {
        this.uniformBlocks = uniformBlocks;
        this.frame = uniformBlocks.frame();
        this.pbrTextures = pbrTextures;
        this.chunkTransformUniforms = new LumenChunkTransformUniforms(this.frame);
    }

    public void resetForFrame(int blockAtlasTextureId, Matrix4fc cameraView) {
        this.pbrTextures.beginFrame();
        beginChunkTransformFrame(cameraView);
        this.frame.integerAt(IS_INVISIBLE, 0);
        writeShadowPassFlag(false);
        resetChunkOffset();
        resetColorModulator();
        this.frame.ivec4At(BLEND_FUNC, 0, 0, 0, 0);
        writeAlbedoTexture(blockAtlasTextureId);
        enterRenderStage(LumenRenderStage.NONE, LumenFrameLayout.SKY_OBJECT_NONE);
    }

    LumenRenderStage renderStage() {
        return this.renderStage;
    }

    public void enterRenderStage(LumenRenderStage stage, int skyObject) {
        this.renderStage = stage;
        writeDrawRenderStage(stage, skyObject);
    }

    public void writeDrawRenderStage(LumenRenderStage stage, int skyObject) {
        this.frame.integerAt(RENDER_STAGE, stage.macroValue());
        this.frame.integerAt(SKY_OBJECT, skyObject);
    }

    void writeVanillaDrawRenderStage(LumenRenderStage stage) {
        this.frame.integerAt(RENDER_STAGE, stage.macroValue());
    }

    public void setJitter(float ndcX, float ndcY) {
        this.jitterNdcX = ndcX;
        this.jitterNdcY = ndcY;
    }

    public boolean isJittered() {
        return this.jitterNdcX != 0.0F || this.jitterNdcY != 0.0F;
    }

    public void jitterProjection(Uniform projection) {
        Matrix4f unjittered = RenderSystem.getProjectionMatrix();
        if (!this.isShadowPass && unjittered.m23() != 0.0F && isJittered()) {
            projection.set(unjittered.translateLocal(this.jitterNdcX, this.jitterNdcY, 0.0F, this.jitteredProjection));
        }
    }

    public void writeShadowPassFlag(boolean isShadowPass) {
        this.isShadowPass = isShadowPass;
        this.frame.integerAt(SHADOW_PASS, isShadowPass ? 1 : 0);
    }

    public void writeDrawEmission(LumenEmission emission) {
        this.frame.vec4At(DRAW_EMISSION, emission.strength(), emission.brightnessThreshold(), 0.0f, 0.0f);
    }

    void writeDrawFlags(int flags) {
        this.frame.integerAt(DRAW_FLAGS, flags);
    }

    public void writeObjectEffects(LumenObjectDrawEffects effects) {
        writeVec4(OBJECT_GLOW, effects.glow());
        writeVec4(OBJECT_OUTLINE, effects.outline());
        writeVec4(OBJECT_DISSOLVE, effects.dissolve());
        writeVec4(OBJECT_DISSOLVE_EDGE, effects.dissolveEdge());
    }

    public void writeEntityMotion(float x, float y, float z) {
        this.frame.vec3At(ENTITY_MOTION, x, y, z);
    }

    private void writeVec4(int offset, Vector4fc value) {
        this.frame.vec4At(offset, value.x(), value.y(), value.z(), value.w());
    }

    public void resetChunkOffset() {
        this.frame.vec3At(CHUNK_OFFSET, 0.0f, 0.0f, 0.0f);
        LumenChunkDrawTransform.clearSection();
    }

    public void writeAlphaTest(LumenAlphaTest test) {
        this.frame.integerAt(ALPHA_FUNC, test.function().ordinal());
        this.frame.scalarAt(ALPHA_TEST_REF, test.reference());
    }

    public void writeMaterialIds(int entityId, int blockEntityId, int itemId) {
        this.frame.integerAt(ENTITY_ID, entityId);
        this.frame.integerAt(BLOCK_ENTITY_ID, blockEntityId);
        this.frame.integerAt(ITEM_ID, itemId);
    }

    void writeAlbedoTexture(int albedoTextureId) {
        long albedoSize = LumenTextureSizes.size(albedoTextureId);
        this.frame.ivec2At(ALBEDO_SIZE, packedWidth(albedoSize), packedHeight(albedoSize));
        long atlasSize = this.pbrTextures.atlasSize(albedoTextureId);
        this.frame.ivec2At(ATLAS_SIZE, packedWidth(atlasSize), packedHeight(atlasSize));
    }

    void writeVanillaShaderUniforms(ShaderInstance shader) {
        this.capturedShader = shader;
        readModelViewOf(shader);
        readProjectionOf(shader);
        selectSectionOf(shader);
        writeMatrices(this.drawModelView, this.drawProjection);
        writeColorModulatorOf(shader);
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
        }
    }

    public void writeBufferMotion(VertexBuffer drawnStaticBuffer) {
        Uniform chunkOffset = this.capturedShader == null ? null : this.capturedShader.CHUNK_OFFSET;
        Matrix4fc motion = drawnStaticBuffer == null || this.isShadowPass || LumenChunkDrawTransform.isTransformed()
                ? null : this.bufferMotion.motionOf(drawnStaticBuffer, this.drawModelView,
                        chunkOffset == null ? null : chunkOffset.getFloatBuffer());
        if (motion == null) {
            this.chunkTransformUniforms.writeCurrentTransform();
        } else {
            this.chunkTransformUniforms.writeMotion(motion);
        }
    }

    void writeDrawMatrices(Matrix4fc modelView, Matrix4fc projection) {
        writeMatrices(modelView, projection);
        this.uniformBlocks.uploadFrameChanges();
    }

    public void writeFullscreenState() {
        writeDrawRenderStage(LumenRenderStage.NONE, LumenFrameLayout.SKY_OBJECT_NONE);
        writeUntransformedModelView(IDENTITY);
        writeProjection(FULLSCREEN_PROJECTION);
        this.frame.mat4At(TEXTURE_MATRIX, IDENTITY);
        this.uniformBlocks.uploadFrameChanges();
    }

    private void beginChunkTransformFrame(Matrix4fc cameraView) {
        Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        LumenChunkDrawTransform.beginFrame(camera.x, camera.y, camera.z);
        this.bufferMotion.beginFrame(cameraView, camera.x, camera.y, camera.z);
        this.chunkTransformUniforms.forgetWrittenValues();
        this.chunkTransformUniforms.writeCurrentTransform();
    }

    private void selectSectionOf(ShaderInstance shader) {
        Uniform chunkOffset = shader.CHUNK_OFFSET;
        if (chunkOffset == null) {
            LumenChunkDrawTransform.clearSection();
            return;
        }
        LumenChunkDrawTransform.selectSectionAt(chunkOffset.getFloatBuffer());
    }

    private void selectSectionAt(FloatBuffer chunkOffset) {
        if (LumenChunkDrawTransform.selectSectionAt(chunkOffset)) {
            writeModelView(this.drawModelView);
        }
    }

    private void readModelViewOf(ShaderInstance shader) {
        if (shader.MODEL_VIEW_MATRIX != null) {
            this.drawModelView.set(0, shader.MODEL_VIEW_MATRIX.getFloatBuffer());
        } else {
            this.drawModelView.set(RenderSystem.getModelViewMatrix());
        }
    }

    private void readProjectionOf(ShaderInstance shader) {
        if (shader.PROJECTION_MATRIX != null) {
            this.drawProjection.set(0, shader.PROJECTION_MATRIX.getFloatBuffer());
        } else {
            this.drawProjection.set(RenderSystem.getProjectionMatrix());
        }
    }

    private void writeColorModulatorOf(ShaderInstance shader) {
        Uniform colorModulator = shader.COLOR_MODULATOR;
        if (colorModulator != null) {
            writeColorModulator(colorModulator.getFloatBuffer());
        } else {
            resetColorModulator();
        }
    }

    private void writeChunkOffsetOf(ShaderInstance shader) {
        Uniform chunkOffset = shader.CHUNK_OFFSET;
        if (chunkOffset != null) {
            writeChunkOffset(chunkOffset.getFloatBuffer());
        } else {
            resetChunkOffset();
        }
    }

    private void writeColorModulator(FloatBuffer rgba) {
        this.frame.vec4At(COLOR_MODULATOR, rgba.get(0), rgba.get(1), rgba.get(2), rgba.get(3));
    }

    private void resetColorModulator() {
        this.frame.vec4At(COLOR_MODULATOR, 1.0f, 1.0f, 1.0f, 1.0f);
    }

    private void writeChunkOffset(FloatBuffer xyz) {
        this.frame.vec3At(CHUNK_OFFSET, xyz.get(0), xyz.get(1), xyz.get(2));
    }

    private void writeBlendFunction() {
        if (LumenBlendTracker.isEnabled()) {
            this.frame.ivec4At(BLEND_FUNC, LumenBlendTracker.sourceRgb(), LumenBlendTracker.destinationRgb(),
                    LumenBlendTracker.sourceAlpha(), LumenBlendTracker.destinationAlpha());
        } else {
            this.frame.ivec4At(BLEND_FUNC, 0, 0, 0, 0);
        }
    }

    private void writeMatrices(Matrix4fc modelView, Matrix4fc projection) {
        writeModelView(modelView);
        writeProjection(projection);
    }

    private void writeModelView(Matrix4fc drawModelView) {
        this.chunkTransformUniforms.writeCurrentTransform();
        if (!LumenChunkDrawTransform.isTransformed()) {
            writeUntransformedModelView(drawModelView);
            return;
        }
        writeUntransformedModelView(drawModelView.mul(LumenChunkDrawTransform.cameraRelativeModel(),
                this.transformedModelView));
    }

    private void writeUntransformedModelView(Matrix4fc modelView) {
        if (this.frame.mat4Equals(MODEL_VIEW, modelView)) {
            return;
        }
        this.frame.mat4At(MODEL_VIEW, modelView);
        this.derivedMatrix.set(modelView).invert();
        this.frame.mat4At(MODEL_VIEW_INVERSE, this.derivedMatrix);
        this.frame.mat4At(NORMAL_MATRIX, this.derivedMatrix.transpose());
    }

    private void writeProjection(Matrix4fc unjittered) {
        Matrix4fc projection = unjittered;
        if (!this.isShadowPass && unjittered.m23() != 0.0F && (this.jitterNdcX != 0.0F || this.jitterNdcY != 0.0F)) {
            projection = unjittered.translateLocal(this.jitterNdcX, this.jitterNdcY, 0.0F, this.jitteredProjection);
        }
        if (this.frame.mat4Equals(PROJECTION, projection)) {
            return;
        }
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
}
