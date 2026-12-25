package dev.elifian.avel.common.runtime.frame;

import dev.elifian.avel.common.AvelWorldPhase;
import dev.elifian.avel.common.api.control.AvelElementMode;
import dev.elifian.avel.common.api.control.AvelSceneValue;
import dev.elifian.avel.common.api.control.AvelSkyElement;
import dev.elifian.avel.common.api.pass.AvelPhase;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.avel.common.runtime.control.AvelEvents;
import dev.elifian.avel.common.runtime.control.AvelWorldStateEvents;
import dev.elifian.avel.common.runtime.control.override.AvelScopeCamera;
import dev.elifian.avel.common.runtime.host.AvelFrameInput;
import dev.elifian.avel.common.runtime.host.AvelWorldControl;
import dev.elifian.avel.common.runtime.material.AvelSurfaceEffects;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
//#if MC >= 26.3
//$$ import com.mojang.renderpearl.api.commands.RenderPass;
//#endif

public final class AvelFrameControl implements AvelWorldControl {
    private final AvelRuntimeManager manager;
    private final AvelWorldStateEvents worldStateEvents = new AvelWorldStateEvents();
    private final AvelSurfaceEffects surfaceEffects = new AvelSurfaceEffects();
    private AvelScopeCamera scopeCamera;
    private AvelPhase phase;

    public AvelFrameControl(AvelRuntimeManager manager) {
        this.manager = manager;
    }

    @Override
    public void beginFrame(float partialTick) {
        this.manager.config();
        AvelEvents events = this.manager.events();
        Minecraft minecraft = Minecraft.getInstance();
        this.scopeCamera = AvelScopeCamera.capture(minecraft.level, minecraft.gameRenderer.getMainCamera(), this.scopeCamera);
        this.manager.scene().beginFrame(partialTick, this.scopeCamera);
        this.manager.elements().beginFrame(events, this.scopeCamera);
        this.manager.programs().beginFrame();
        this.manager.postEffects().beginFrame();
        this.manager.phaseRenderers().beginFrame();
        if (!events.isEmpty()) events.frameBegin(partialTick);
        this.worldStateEvents.update(minecraft.level, events);
        boolean needsSurfaceEffects = this.manager.materials().hasEmissions() || this.manager.objects().hasEverApplied();
        if (needsSurfaceEffects && this.surfaceEffects.activate()) {
            this.manager.registerInjectionProvider(this.surfaceEffects);
        }
    }

    @Override
    public void leaveLevel() {
        this.worldStateEvents.forgetLevel();
        this.scopeCamera = null;
    }

    @Override
    public void endFrame() {
        //#if MC >= 26.3
        //$$ this.manager.phaseRenderers().endFrame();
        //#endif
        AvelEvents events = this.manager.events();
        if (!events.isEmpty()) events.frameEnd();
    }

    @Override
    public void enterPhase(AvelWorldPhase world) {
        AvelPhase next = apiPhase(world);
        AvelPhase previous = this.phase;
        if (next == previous) return;
        this.phase = next;
        this.manager.phaseRenderers().phaseEnding(previous, next);
        AvelEvents events = this.manager.events();
        if (events.isEmpty()) return;
        if (previous != null) events.phaseEnd(previous);
        if (next != null) events.phaseBegin(next);
    }

    @Override
    public void phaseEntered(AvelWorldPhase phase) {
        this.manager.phaseRenderers().phaseEntered(apiPhase(phase));
    }

    @Override
    public AvelElementMode mode(AvelSkyElement element) {
        return this.manager.elements().currentMode(element);
    }

    @Override
    public float[] spriteTint(AvelSkyElement element) {
        return this.manager.elements().spriteTint(element);
    }

    @Override
    public float overrideSceneFloat(AvelSceneValue value, float base) {
        return this.manager.scene().applyFloat(value, base);
    }

    @Override
    public int overrideSceneInt(AvelSceneValue value, int base) {
        return this.manager.scene().applyInt(value, base);
    }

    @Override
    public boolean overrideSceneVec3(AvelSceneValue value, float[] rgb) {
        if (!this.manager.scene().isOverridden(value)) return false;
        this.manager.scene().applyVec3(value, rgb);
        return true;
    }

    @Override
    public ResourceLocation overrideSceneTexture(AvelSceneValue value) {
        return this.manager.scene().texture(value);
    }

    @Override
    public int materialVersion() {
        return this.manager.materials().changeCount();
    }

    private static AvelPhase apiPhase(AvelWorldPhase world) {
        return switch (world) {
            case FRAME_BEGIN, FRAME_END -> null;
            case SKY -> AvelPhase.SKY;
            case TERRAIN_OPAQUE -> AvelPhase.TERRAIN_OPAQUE;
            case ENTITIES -> AvelPhase.ENTITIES;
            case BLOCK_ENTITIES -> AvelPhase.BLOCK_ENTITIES;
            case DESTROY_OVERLAY -> AvelPhase.DESTROY_OVERLAY;
            case HAND -> AvelPhase.HAND;
            case DEFERRED -> AvelPhase.DEFERRED;
            case ENTITIES_TRANSLUCENT -> AvelPhase.ENTITIES_TRANSLUCENT;
            case TERRAIN_TRANSLUCENT -> AvelPhase.TERRAIN_TRANSLUCENT;
            case TRIPWIRE -> AvelPhase.TRIPWIRE;
            case PARTICLES -> AvelPhase.PARTICLES;
            case CLOUDS -> AvelPhase.CLOUDS;
            case WEATHER -> AvelPhase.WEATHER;
            case WORLD_BORDER -> AvelPhase.WORLD_BORDER;
            case HAND_TRANSLUCENT -> AvelPhase.HAND_TRANSLUCENT;
            case COMPOSITE -> AvelPhase.COMPOSITE;
            case FINAL -> AvelPhase.FINAL;
        };
    }

    //#if MC >= 26.3
    //$$ @Override
    //$$ public void prepareModElements(AvelFrameInput frameInput) {
        //$$ this.manager.elements().prepare(frameInput, this.manager.profiler());
    //$$ }
//$$
    //$$ @Override
    //$$ public void renderModElement(AvelSkyElement element, AvelFrameInput frameInput, RenderPass renderPass) {
        //$$ this.manager.elements().render(element, frameInput, renderPass, this.manager.profiler());
    //$$ }
    //#else
    @Override
    public void renderModElement(AvelSkyElement element, AvelFrameInput frameInput) {
        this.manager.elements().render(element, frameInput, this.manager.profiler());
    }
    //#endif
}
