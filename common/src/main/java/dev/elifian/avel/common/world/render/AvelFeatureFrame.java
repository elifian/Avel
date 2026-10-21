//#file-if MC >= 26.3
package dev.elifian.avel.common.world.render;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.RenderPass;
import dev.elifian.avel.common.mixin.render.client.feature.FeatureRenderDispatcherAccessor;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import org.joml.Matrix4fStack;

public final class AvelFeatureFrame {
    private final String label;
    private final int initialBytes;
    private final SubmitNodeStorage submitNodeStorage = new SubmitNodeStorage();
    private FeatureRenderDispatcher dispatcher;
    private StagedVertexBuffer stagedVertexBuffer;
    private FeatureRenderDispatcher.PreparedFrame preparedFrame;

    public AvelFeatureFrame(String label, int initialBytes) {
        this.label = label;
        this.initialBytes = initialBytes;
    }

    public SubmitNodeStorage submits() {
        return this.submitNodeStorage;
    }

    public FeatureRenderDispatcher.PreparedFrame prepare() {
        if (this.dispatcher == null) {
            Minecraft minecraft = Minecraft.getInstance();
            GameRenderer gameRenderer = minecraft.gameRenderer;
            this.dispatcher = new FeatureRenderDispatcher(gameRenderer.renderBuffers(), minecraft.getModelManager(), minecraft.getAtlasManager(), minecraft.font, gameRenderer.gameRenderState());
            this.stagedVertexBuffer = new StagedVertexBuffer(() -> this.label, this.initialBytes);
            ((FeatureRenderDispatcherAccessor) this.dispatcher).avel$setStagedVertexBuffer(this.stagedVertexBuffer);
        }
        this.preparedFrame = this.dispatcher.prepareFrame(this.submitNodeStorage);
        return this.preparedFrame;
    }

    public void prepareInWorldSpace(ProjectionType projectionType) {
        Matrix4fStack modelViewStack = RenderSystem.getModelViewStack();
        modelViewStack.pushMatrix().identity();
        RenderSystem.backupProjectionMatrix();
        RenderSystem.setProjectionMatrix(RenderSystem.getProjectionMatrixBuffer(), projectionType);
        try {
            prepare();
        } finally {
            RenderSystem.restoreProjectionMatrix();
            modelViewStack.popMatrix();
        }
    }

    public void execute(RenderPass renderPass) {
        if (this.preparedFrame != null) FeatureRenderDispatcher.renderAllFeatures(renderPass, this.preparedFrame);
    }

    public void drawToMainTarget(Supplier<String> passLabel, ProjectionType projectionType) {
        prepareInWorldSpace(projectionType);
        RenderTarget target = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        try (RenderPass renderPass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(passLabel, target.getColorTextureView(), Optional.empty(), target.getDepthTextureView(), OptionalDouble.empty())) {
            RenderSystem.bindDefaultUniforms(renderPass);
            execute(renderPass);
        } finally {
            close();
        }
    }

    public void close() {
        if (this.preparedFrame != null) {
            this.preparedFrame.close();
            this.preparedFrame = null;
        }
    }

    public void endFrame() {
        if (this.stagedVertexBuffer != null) this.stagedVertexBuffer.endFrame();
    }

    public void release() {
        close();
        if (this.dispatcher != null) {
            this.dispatcher.close();
            this.stagedVertexBuffer.close();
            this.dispatcher = null;
            this.stagedVertexBuffer = null;
        }
    }
}
