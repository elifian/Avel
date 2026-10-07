package dev.elifian.chaoslumen.common.world.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.Tesselator;
import dev.elifian.chaoslumen.common.api.particle.LumenParticleControl;
import dev.elifian.chaoslumen.common.api.pass.LumenPhaseRenderer;
import java.util.Map;
import java.util.Queue;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.renderer.texture.TextureManager;
import org.joml.Matrix4f;
//#if MC >= 1.21.1
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.MeshData;
import org.joml.Matrix4fStack;
//#else
//$$ import com.mojang.blaze3d.vertex.PoseStack;
//#endif

public final class LumenParticleShadowCasters implements LumenPhaseRenderer {
    private final LumenParticleControl particles;

    public LumenParticleShadowCasters(LumenParticleControl particles) {
        this.particles = particles;
    }

    @Override
    public void draw(Context context) {
        Minecraft minecraft = Minecraft.getInstance();
        if (!context.isShadowPass() || !(minecraft.particleEngine instanceof LumenParticleQueues queues)) {
            return;
        }
        pushModelView(context.poseStack().last().pose());
        try {
            drawShadowCastingTypes(queues.chaoslumen$particlesByRenderType(), context.camera(), context.partialTick(),
                    minecraft.getTextureManager());
        } finally {
            popModelView();
        }
    }

    private void drawShadowCastingTypes(Map<ParticleRenderType, Queue<Particle>> particlesByRenderType, Camera camera,
            float partialTick, TextureManager textureManager) {
        for (Map.Entry<ParticleRenderType, Queue<Particle>> entry : particlesByRenderType.entrySet()) {
            Queue<Particle> queue = entry.getValue();
            if (!queue.isEmpty() && this.particles.flags(entry.getKey()).castsShadow()) {
                drawRenderType(entry.getKey(), queue, camera, partialTick, textureManager);
            }
        }
    }

//#if MC >= 1.21.1
    private static void drawRenderType(ParticleRenderType renderType, Queue<Particle> queue, Camera camera,
            float partialTick, TextureManager textureManager) {
        BufferBuilder builder = renderType.begin(Tesselator.getInstance(), textureManager);
        if (builder == null) {
            return;
        }
        for (Particle particle : queue) {
            particle.render(builder, camera, partialTick);
        }
        MeshData mesh = builder.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }
    }

    private static void pushModelView(Matrix4f pose) {
        Matrix4fStack modelView = RenderSystem.getModelViewStack();
        modelView.pushMatrix();
        modelView.mul(pose);
        RenderSystem.applyModelViewMatrix();
    }

    private static void popModelView() {
        RenderSystem.getModelViewStack().popMatrix();
        RenderSystem.applyModelViewMatrix();
    }
//#else
    //$$ private static void drawRenderType(ParticleRenderType renderType, Queue<Particle> queue, Camera camera,
            //$$ float partialTick, TextureManager textureManager) {
        //$$ Tesselator tesselator = Tesselator.getInstance();
        //$$ BufferBuilder builder = tesselator.getBuilder();
        //$$ renderType.begin(builder, textureManager);
        //$$ for (Particle particle : queue) {
            //$$ particle.render(builder, camera, partialTick);
        //$$ }
        //$$ renderType.end(tesselator);
    //$$ }
//$$
    //$$ private static void pushModelView(Matrix4f pose) {
        //$$ PoseStack modelView = RenderSystem.getModelViewStack();
        //$$ modelView.pushPose();
        //$$ modelView.mulPoseMatrix(pose);
        //$$ RenderSystem.applyModelViewMatrix();
    //$$ }
//$$
    //$$ private static void popModelView() {
        //$$ RenderSystem.getModelViewStack().popPose();
        //$$ RenderSystem.applyModelViewMatrix();
    //$$ }
//#endif
}
