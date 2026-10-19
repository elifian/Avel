package dev.elifian.avel.common.world.render;

//#if MC >= 26.3
//$$ import com.mojang.blaze3d.vertex.VertexConsumer;
//$$ import dev.elifian.avel.common.api.particle.AvelParticleControl;
//$$ import dev.elifian.avel.common.api.pass.AvelPhaseRenderer;
//$$ import dev.elifian.avel.common.mixin.render.client.feature.ParticleEngineAccessor;
//$$ import dev.elifian.avel.common.mixin.render.client.feature.ParticleGroupAccessor;
//$$ import dev.elifian.avel.common.mixin.render.client.feature.SingleQuadParticleInvoker;
//$$ import net.minecraft.client.Camera;
//$$ import net.minecraft.client.Minecraft;
//$$ import net.minecraft.client.particle.Particle;
//$$ import net.minecraft.client.particle.ParticleGroup;
//$$ import net.minecraft.client.particle.QuadParticleGroup;
//$$ import net.minecraft.client.particle.SingleQuadParticle;
//$$ import net.minecraft.client.renderer.state.level.QuadParticleRenderState;
//$$ import org.joml.Matrix4f;
//$$ import org.joml.Vector3f;
//$$
//$$ public final class AvelParticleShadowCasters implements AvelPhaseRenderer {
    //$$ private static final QuadParticleRenderState SHADOW_PARTICLES = new QuadParticleRenderState();
    //$$ private static final ShadowVertices SHADOW_VERTICES = new ShadowVertices();
//$$
    //$$ private final AvelParticleControl particles;
//$$
    //$$ public AvelParticleShadowCasters(AvelParticleControl particles) {
        //$$ this.particles = particles;
    //$$ }
//$$
    //$$ public static VertexConsumer vertexConsumerFor(QuadParticleRenderState particles, VertexConsumer builder) {
        //$$ return particles == SHADOW_PARTICLES ? SHADOW_VERTICES.wrap(builder) : builder;
    //$$ }
//$$
    //$$ @Override
    //$$ public void draw(Context context) {
        //$$ Minecraft minecraft = Minecraft.getInstance();
        //$$ if (!context.isShadowPass() || minecraft.particleEngine == null) return;
        //$$ SHADOW_PARTICLES.clear();
        //$$ Camera camera = context.camera();
        //$$ float partialTick = context.partialTick();
        //$$ for (ParticleGroup<?> group : ((ParticleEngineAccessor) minecraft.particleEngine).avel$getParticles().values()) {
            //$$ if (group instanceof QuadParticleGroup) {
                //$$ extractCasters((ParticleGroupAccessor<?>) group, camera, partialTick);
            //$$ }
        //$$ }
        //$$ if (!SHADOW_PARTICLES.isEmpty()) {
            //$$ SHADOW_VERTICES.pose.set(context.poseStack().last().pose());
            //$$ SHADOW_PARTICLES.submit(context.bufferSource(), minecraft.gameRenderer.gameRenderState().levelRenderState.cameraRenderState);
        //$$ }
    //$$ }
//$$
    //$$ private void extractCasters(ParticleGroupAccessor<?> group, Camera camera, float partialTick) {
        //$$ for (Particle particle : group.avel$getParticles()) {
            //$$ SingleQuadParticle quad = (SingleQuadParticle) particle;
            //$$ if (this.particles.flags(((SingleQuadParticleInvoker) quad).avel$getLayer()).castsShadow()) {
                //$$ quad.extract(SHADOW_PARTICLES, camera, partialTick);
            //$$ }
        //$$ }
    //$$ }
//$$
    //$$ private static final class ShadowVertices implements VertexConsumer {
        //$$ private final Matrix4f pose = new Matrix4f();
        //$$ private final Vector3f position = new Vector3f();
        //$$ private VertexConsumer target;
//$$
        //$$ VertexConsumer wrap(VertexConsumer target) {
            //$$ this.target = target;
            //$$ return this;
        //$$ }
//$$
        //$$ @Override
        //$$ public VertexConsumer addVertex(float x, float y, float z) {
            //$$ this.pose.transformPosition(x, y, z, this.position);
            //$$ this.target.addVertex(this.position.x, this.position.y, this.position.z);
            //$$ return this;
        //$$ }
//$$
        //$$ @Override
        //$$ public VertexConsumer setColor(int red, int green, int blue, int alpha) {
            //$$ this.target.setColor(red, green, blue, alpha);
            //$$ return this;
        //$$ }
//$$
        //$$ @Override
        //$$ public VertexConsumer setColor(int color) {
            //$$ this.target.setColor(color);
            //$$ return this;
        //$$ }
//$$
        //$$ @Override
        //$$ public VertexConsumer setUv(float u, float v) {
            //$$ this.target.setUv(u, v);
            //$$ return this;
        //$$ }
//$$
        //$$ @Override
        //$$ public VertexConsumer setUv1(int u, int v) {
            //$$ this.target.setUv1(u, v);
            //$$ return this;
        //$$ }
//$$
        //$$ @Override
        //$$ public VertexConsumer setUv2(int u, int v) {
            //$$ this.target.setUv2(u, v);
            //$$ return this;
        //$$ }
//$$
        //$$ @Override
        //$$ public VertexConsumer setUv3(float u, float v) {
            //$$ this.target.setUv3(u, v);
            //$$ return this;
        //$$ }
//$$
        //$$ @Override
        //$$ public VertexConsumer setNormal(float x, float y, float z) {
            //$$ this.target.setNormal(x, y, z);
            //$$ return this;
        //$$ }
//$$
        //$$ @Override
        //$$ public VertexConsumer setLineWidth(float width) {
            //$$ this.target.setLineWidth(width);
            //$$ return this;
        //$$ }
    //$$ }
//$$ }
//#else
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.Tesselator;
import dev.elifian.avel.common.api.particle.AvelParticleControl;
import dev.elifian.avel.common.api.pass.AvelPhaseRenderer;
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

public final class AvelParticleShadowCasters implements AvelPhaseRenderer {
    private final AvelParticleControl particles;

    public AvelParticleShadowCasters(AvelParticleControl particles) {
        this.particles = particles;
    }

    @Override
    public void draw(Context context) {
        Minecraft minecraft = Minecraft.getInstance();
        if (!context.isShadowPass() || !(minecraft.particleEngine instanceof AvelParticleQueues queues)) {
            return;
        }
        pushModelView(context.poseStack().last().pose());
        try {
            drawShadowCastingTypes(queues.avel$particlesByRenderType(), context.camera(), context.partialTick(), minecraft.getTextureManager());
        } finally {
            popModelView();
        }
    }

    private void drawShadowCastingTypes(Map<ParticleRenderType, Queue<Particle>> particlesByRenderType, Camera camera, float partialTick, TextureManager textureManager) {
        for (Map.Entry<ParticleRenderType, Queue<Particle>> entry : particlesByRenderType.entrySet()) {
            Queue<Particle> queue = entry.getValue();
            if (!queue.isEmpty() && this.particles.flags(entry.getKey()).castsShadow()) {
                drawRenderType(entry.getKey(), queue, camera, partialTick, textureManager);
            }
        }
    }

//#if MC >= 1.21.1
    private static void drawRenderType(ParticleRenderType renderType, Queue<Particle> queue, Camera camera, float partialTick, TextureManager textureManager) {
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
    //$$ private static void drawRenderType(ParticleRenderType renderType, Queue<Particle> queue, Camera camera, float partialTick, TextureManager textureManager) {
        //$$ Tesselator tesselator = Tesselator.getInstance();
        //$$ BufferBuilder builder = tesselator.getBuilder();
        //$$ renderType.begin(builder, textureManager);
        //$$ for (Particle particle : queue) particle.render(builder, camera, partialTick);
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
//#endif
