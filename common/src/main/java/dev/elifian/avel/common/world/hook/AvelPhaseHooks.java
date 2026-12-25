package dev.elifian.avel.common.world.hook;

import dev.elifian.avel.common.AvelWorldPhase;
import dev.elifian.avel.common.profiler.AvelCpuWork;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.avel.common.runtime.host.AvelWorld;
import dev.elifian.avel.common.runtime.host.AvelWorldFrame;
//#if MC >= 26.3
//$$ import com.mojang.renderpearl.api.commands.RenderPass;
//#endif
//#if MC < 26.3
import dev.elifian.avel.common.runtime.draw.AvelParticles;
import dev.elifian.avel.common.runtime.material.AvelTranslucentEntityDraws;
import dev.elifian.avel.common.runtime.material.AvelTranslucentEntityDraws.Order;
import dev.elifian.avel.common.world.render.AvelEntityBatching;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
//#endif
//#if MC < 1.21.1
//$$ import com.mojang.blaze3d.vertex.PoseStack;
//#endif

public final class AvelPhaseHooks {
    private AvelPhaseHooks() {
    }

    public static void onTerrainSetupSection() {
        if (AvelWorldFrame.isInFrame() && !AvelWorldFrame.isRenderingRegion()) {
            AvelRuntimeManager.get().profiler().continuePhaseAs(AvelCpuWork.TERRAIN_SETUP);
        }
    }

//#if MC < 26.3
    public static void onEntitiesSection() {
        AvelWorldFrame.enterPhase(AvelWorldPhase.ENTITIES);
        if (AvelWorldFrame.isRenderingRegion()) return;
        AvelTranslucentEntityDraws.beginCapture();
        AvelEntityBatching.begin();
    }

    private static void finishOpaqueGeometry() {
        AvelHandHooks.drawSolidHands();
        AvelWorldFrame.enterPhase(AvelWorldPhase.DEFERRED);
        drawHeldEntities(Order.AFTER_DEFERRED);
        AvelWorldFrame.enterPhase(AvelWorldPhase.TERRAIN_TRANSLUCENT);
    }

    private static void drawHeldEntities(Order order) {
        if (!AvelWorld.isActive() || AvelWorldFrame.isRenderingRegion() || !AvelTranslucentEntityDraws.holds(order)) {
            return;
        }
        AvelWorldFrame.enterPhase(AvelWorldPhase.ENTITIES_TRANSLUCENT);
        AvelTranslucentEntityDraws.drawHeld(order);
    }
//#else
    //$$ public static void onEntitiesSection() {
        //$$ AvelWorldFrame.enterPhase(AvelWorldPhase.ENTITIES);
    //$$ }
//#endif

//#if MC >= 26.3
    //$$ public static void prepareMainPass() {
        //$$ if (AvelWorldFrame.isInFrame() && AvelWorld.runtime().isActive()) {
            //$$ AvelRuntimeManager.get().phaseRenderers().prepareMainPass();
        //$$ }
    //$$ }
//$$
    //$$ public static void onSolidSection(RenderPass renderPass) {
        //$$ AvelRuntimeManager.get().phaseRenderers().beginMainPass(renderPass);
        //$$ AvelWorldFrame.enterPhase(AvelWorldPhase.TERRAIN_OPAQUE);
    //$$ }
//$$
    //$$ public static void onTranslucentSection(RenderPass renderPass) {
        //$$ AvelHandHooks.drawSolidHands(renderPass);
        //$$ AvelWorldFrame.enterPhase(AvelWorldPhase.DEFERRED);
        //$$ AvelWorldFrame.enterPhase(AvelWorldPhase.ENTITIES_TRANSLUCENT);
    //$$ }
//$$
    //$$ public static void onParticlesSection() {
        //$$ AvelWorldFrame.enterPhase(AvelWorldPhase.PARTICLES);
    //$$ }
//$$
    //$$ public static void onLevelRenderEnd(RenderPass renderPass) {
        //$$ AvelHandHooks.drawTranslucentHands(renderPass);
        //$$ AvelWorldFrame.enterPhase(AvelWorldPhase.COMPOSITE);
        //$$ AvelRuntimeManager.get().phaseRenderers().endMainPass();
    //$$ }
//#else
    public static void onLevelRenderEnd() {
        AvelHandHooks.drawTranslucentHands();
        AvelWorldFrame.enterPhase(AvelWorldPhase.COMPOSITE);
    }
//#endif

//#if MC < 26.3 && MC >= 1.21.1
    public static void onLoaderSolidParticlesSection() {
        AvelWorldFrame.enterPhase(AvelWorldPhase.PARTICLES);
        if (!AvelWorldFrame.isRenderingRegion()) AvelParticles.onLoaderSolidParticlesSection();
    }

    public static void onTranslucentSection(LightTexture lightTexture, Camera camera, float partialTick) {
        boolean isRegion = AvelWorldFrame.isRenderingRegion();
        if (!isRegion) AvelTranslucentEntityDraws.endCapture();
        if (!isRegion && AvelParticles.selectParticlesBeforeDeferred()) {
            AvelWorldFrame.enterPhase(AvelWorldPhase.PARTICLES);
            Minecraft.getInstance().particleEngine.render(lightTexture, camera, partialTick);
        }
        finishOpaqueGeometry();
    }

    public static void onParticlesSection() {
        drawHeldEntities(Order.AFTER_TRANSLUCENT_TERRAIN);
        AvelWorldFrame.enterPhase(AvelWorldPhase.PARTICLES);
        if (!AvelWorldFrame.isRenderingRegion()) AvelParticles.onParticlesSection();
    }
//#elseif MC < 26.3
    //$$ public static void onLoaderSolidParticlesSection() {
        //$$ AvelWorldFrame.enterPhase(AvelWorldPhase.PARTICLES);
        //$$ if (!AvelWorldFrame.isRenderingRegion()) AvelParticles.onLoaderSolidParticlesSection();
    //$$ }
//$$
    //$$ public static void onTranslucentSection(PoseStack poseStack, LightTexture lightTexture, Camera camera, float partialTick) {
        //$$ boolean isRegion = AvelWorldFrame.isRenderingRegion();
        //$$ if (!isRegion) AvelTranslucentEntityDraws.endCapture();
        //$$ if (!isRegion && AvelParticles.selectParticlesBeforeDeferred()) {
            //$$ AvelWorldFrame.enterPhase(AvelWorldPhase.PARTICLES);
            //$$ Minecraft minecraft = Minecraft.getInstance();
            //$$ minecraft.particleEngine.render(poseStack, minecraft.renderBuffers().bufferSource(), lightTexture, camera, partialTick);
        //$$ }
        //$$ finishOpaqueGeometry();
    //$$ }
//$$
    //$$ public static void onParticlesSection() {
        //$$ drawHeldEntities(Order.AFTER_TRANSLUCENT_TERRAIN);
        //$$ AvelWorldFrame.enterPhase(AvelWorldPhase.PARTICLES);
        //$$ if (!AvelWorldFrame.isRenderingRegion()) AvelParticles.onParticlesSection();
    //$$ }
//#endif
}
