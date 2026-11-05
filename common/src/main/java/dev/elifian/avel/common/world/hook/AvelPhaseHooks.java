package dev.elifian.avel.common.world.hook;


import dev.elifian.avel.common.world.AvelWorld;
import dev.elifian.avel.common.world.AvelWorldPhase;
import java.util.EnumSet;
import java.util.Set;
//#if MC >= 26.3
//$$ import com.mojang.renderpearl.api.commands.RenderPass;
//$$ import dev.elifian.avel.common.runtime.AvelRuntimeManager;
//#endif
//#if MC < 26.3
import dev.elifian.avel.common.runtime.material.AvelTranslucentEntityDraws;
import dev.elifian.avel.common.runtime.material.AvelTranslucentEntityDraws.Order;
import dev.elifian.avel.common.world.render.AvelEntityBatching;
import dev.elifian.avel.common.world.render.AvelParticles;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
//#endif
//#if MC < 1.21.1
//$$ import com.mojang.blaze3d.vertex.PoseStack;
//#endif

public final class AvelPhaseHooks {
    private static final Set<AvelWorldPhase> REGION_PHASES = EnumSet.of(AvelWorldPhase.SKY, AvelWorldPhase.TERRAIN_OPAQUE, AvelWorldPhase.ENTITIES, AvelWorldPhase.BLOCK_ENTITIES, AvelWorldPhase.DESTROY_OVERLAY, AvelWorldPhase.TERRAIN_TRANSLUCENT, AvelWorldPhase.TRIPWIRE, AvelWorldPhase.PARTICLES, AvelWorldPhase.CLOUDS, AvelWorldPhase.WEATHER, AvelWorldPhase.WORLD_BORDER);

    private AvelPhaseHooks() {
    }

    public static void enterPhase(AvelWorldPhase phase) {
        if (!AvelFrameHooks.isInFrame()) return;
        if (AvelFrameHooks.isRenderingRegion() && !REGION_PHASES.contains(phase)) return;
        AvelFrameHooks.announcePhase(phase, null);
    }

    public static void onTerrainSetupSection() {
        if (AvelFrameHooks.isInFrame()) AvelWorld.runtime().beginTerrainSetup();
    }

//#if MC < 26.3
    public static void onEntitiesSection() {
        enterPhase(AvelWorldPhase.ENTITIES);
        if (AvelFrameHooks.isRenderingRegion()) return;
        AvelTranslucentEntityDraws.beginCapture();
        AvelEntityBatching.begin();
    }

    private static void finishOpaqueGeometry() {
        AvelHandHooks.drawSolidHands();
        enterPhase(AvelWorldPhase.DEFERRED);
        drawHeldEntities(Order.AFTER_DEFERRED);
        enterPhase(AvelWorldPhase.TERRAIN_TRANSLUCENT);
    }

    private static void drawHeldEntities(Order order) {
        if (!AvelWorld.isActive() || AvelFrameHooks.isRenderingRegion() || !AvelTranslucentEntityDraws.holds(order)) return;
        enterPhase(AvelWorldPhase.ENTITIES_TRANSLUCENT);
        AvelTranslucentEntityDraws.drawHeld(order);
    }
//#else
    //$$ public static void onEntitiesSection() {
        //$$ enterPhase(AvelWorldPhase.ENTITIES);
    //$$ }
//#endif

//#if MC >= 26.3
    //$$ public static void prepareMainPass() {
        //$$ if (AvelFrameHooks.isInFrame() && AvelWorld.runtime().isActive()) {
            //$$ AvelRuntimeManager.get().phaseRenderers().prepareMainPass();
        //$$ }
    //$$ }
//$$
    //$$ public static void onSolidSection(RenderPass renderPass) {
        //$$ AvelRuntimeManager.get().phaseRenderers().beginMainPass(renderPass);
        //$$ enterPhase(AvelWorldPhase.TERRAIN_OPAQUE);
    //$$ }
//$$
    //$$ public static void onTranslucentSection(RenderPass renderPass) {
        //$$ AvelHandHooks.drawSolidHands(renderPass);
        //$$ enterPhase(AvelWorldPhase.DEFERRED);
        //$$ enterPhase(AvelWorldPhase.ENTITIES_TRANSLUCENT);
    //$$ }
//$$
    //$$ public static void onParticlesSection() {
        //$$ enterPhase(AvelWorldPhase.PARTICLES);
    //$$ }
//$$
    //$$ public static void onLevelRenderEnd(RenderPass renderPass) {
        //$$ AvelHandHooks.drawTranslucentHands(renderPass);
        //$$ enterPhase(AvelWorldPhase.COMPOSITE);
        //$$ AvelRuntimeManager.get().phaseRenderers().endMainPass();
    //$$ }
//#else
    public static void onLevelRenderEnd() {
        AvelHandHooks.drawTranslucentHands();
        enterPhase(AvelWorldPhase.COMPOSITE);
    }
//#endif

//#if MC < 26.3 && MC >= 1.21.1
    public static void onLoaderSolidParticlesSection() {
        enterPhase(AvelWorldPhase.PARTICLES);
        if (!AvelFrameHooks.isRenderingRegion()) AvelParticles.onLoaderSolidParticlesSection();
    }

    public static void onTranslucentSection(LightTexture lightTexture, Camera camera, float partialTick) {
        boolean isRegion = AvelFrameHooks.isRenderingRegion();
        if (!isRegion) AvelTranslucentEntityDraws.endCapture();
        if (!isRegion && AvelParticles.selectParticlesBeforeDeferred()) {
            enterPhase(AvelWorldPhase.PARTICLES);
            Minecraft.getInstance().particleEngine.render(lightTexture, camera, partialTick);
        }
        finishOpaqueGeometry();
    }

    public static void onParticlesSection() {
        drawHeldEntities(Order.AFTER_TRANSLUCENT_TERRAIN);
        enterPhase(AvelWorldPhase.PARTICLES);
        if (!AvelFrameHooks.isRenderingRegion()) AvelParticles.onParticlesSection();
    }
//#elseif MC < 26.3
    //$$ public static void onLoaderSolidParticlesSection() {
        //$$ enterPhase(AvelWorldPhase.PARTICLES);
        //$$ if (!AvelFrameHooks.isRenderingRegion()) AvelParticles.onLoaderSolidParticlesSection();
    //$$ }
//$$
    //$$ public static void onTranslucentSection(PoseStack poseStack, LightTexture lightTexture, Camera camera, float partialTick) {
        //$$ boolean isRegion = AvelFrameHooks.isRenderingRegion();
        //$$ if (!isRegion) AvelTranslucentEntityDraws.endCapture();
        //$$ if (!isRegion && AvelParticles.selectParticlesBeforeDeferred()) {
            //$$ enterPhase(AvelWorldPhase.PARTICLES);
            //$$ Minecraft minecraft = Minecraft.getInstance();
            //$$ minecraft.particleEngine.render(poseStack, minecraft.renderBuffers().bufferSource(), lightTexture, camera, partialTick);
        //$$ }
        //$$ finishOpaqueGeometry();
    //$$ }
//$$
    //$$ public static void onParticlesSection() {
        //$$ drawHeldEntities(Order.AFTER_TRANSLUCENT_TERRAIN);
        //$$ enterPhase(AvelWorldPhase.PARTICLES);
        //$$ if (!AvelFrameHooks.isRenderingRegion()) AvelParticles.onParticlesSection();
    //$$ }
//#endif
}
