package dev.elifian.chaoslumen.common.runtime.frame;

import dev.elifian.chaoslumen.common.api.control.LumenElementMode;
import dev.elifian.chaoslumen.common.api.control.LumenSceneValue;
import dev.elifian.chaoslumen.common.api.control.LumenSkyElement;
import dev.elifian.chaoslumen.common.api.pass.LumenPhase;
import dev.elifian.chaoslumen.common.runtime.LumenRuntimeManager;
import dev.elifian.chaoslumen.common.runtime.control.LumenEvents;
import dev.elifian.chaoslumen.common.runtime.control.LumenWorldStateEvents;
import dev.elifian.chaoslumen.common.runtime.control.override.LumenScopeCamera;
import dev.elifian.chaoslumen.common.runtime.material.LumenSurfaceEffects;
import dev.elifian.chaoslumen.common.world.LumenFrameInput;
import dev.elifian.chaoslumen.common.world.LumenWorldControl;
import dev.elifian.chaoslumen.common.world.LumenWorldPhase;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;

public final class LumenFrameControl implements LumenWorldControl {
    private final LumenRuntimeManager manager;
    private final LumenWorldStateEvents worldStateEvents = new LumenWorldStateEvents();
    private final LumenSurfaceEffects surfaceEffects = new LumenSurfaceEffects();
    private LumenScopeCamera scopeCamera;
    private LumenPhase phase;

    public LumenFrameControl(LumenRuntimeManager manager) {
        this.manager = manager;
    }

    @Override
    public void beginFrame(float partialTick) {
        this.manager.config();
        LumenEvents events = this.manager.events();
        Minecraft minecraft = Minecraft.getInstance();
        this.scopeCamera = LumenScopeCamera.capture(minecraft.level, minecraft.gameRenderer.getMainCamera(),
                this.scopeCamera);
        this.manager.scene().beginFrame(partialTick, this.scopeCamera);
        this.manager.elements().beginFrame(events, this.scopeCamera);
        this.manager.programs().beginFrame();
        this.manager.postEffects().beginFrame();
        this.manager.phaseRenderers().beginFrame();
        if (!events.isEmpty()) {
            events.frameBegin(partialTick);
        }
        this.worldStateEvents.update(minecraft.level, events);
        boolean needsSurfaceEffects = this.manager.materials().hasEmissions()
                || this.manager.objects().hasEverApplied();
        if (needsSurfaceEffects && this.surfaceEffects.activate()) {
            this.manager.registerInjectionProvider(this.surfaceEffects);
        }
    }

    @Override
    public void endFrame() {
        LumenEvents events = this.manager.events();
        if (!events.isEmpty()) {
            events.frameEnd();
        }
    }

    @Override
    public void enterPhase(LumenWorldPhase world) {
        LumenPhase next = apiPhase(world);
        LumenPhase previous = this.phase;
        if (next == previous) {
            return;
        }
        this.phase = next;
        this.manager.phaseRenderers().phaseEnding(previous, next);
        LumenEvents events = this.manager.events();
        if (events.isEmpty()) {
            return;
        }
        if (previous != null) {
            events.phaseEnd(previous);
        }
        if (next != null) {
            events.phaseBegin(next);
        }
    }

    @Override
    public void phaseEntered(LumenWorldPhase phase) {
        this.manager.phaseRenderers().phaseEntered(apiPhase(phase));
    }

    @Override
    public LumenElementMode mode(LumenSkyElement element) {
        return this.manager.elements().currentMode(element);
    }

    @Override
    public void renderModElement(LumenSkyElement element, LumenFrameInput frameInput) {
        this.manager.elements().render(element, frameInput, this.manager.profiler());
    }

    @Override
    public float[] spriteTint(LumenSkyElement element) {
        return this.manager.elements().spriteTint(element);
    }

    @Override
    public float overrideSceneFloat(LumenSceneValue value, float base) {
        return this.manager.scene().applyFloat(value, base);
    }

    @Override
    public int overrideSceneInt(LumenSceneValue value, int base) {
        return this.manager.scene().applyInt(value, base);
    }

    @Override
    public boolean overrideSceneVec3(LumenSceneValue value, float[] rgb) {
        if (!this.manager.scene().isOverridden(value)) {
            return false;
        }
        this.manager.scene().applyVec3(value, rgb);
        return true;
    }

    @Override
    public ResourceLocation overrideSceneTexture(LumenSceneValue value) {
        return this.manager.scene().texture(value);
    }

    @Override
    public int materialVersion() {
        return this.manager.materials().changeCount();
    }

    private static LumenPhase apiPhase(LumenWorldPhase world) {
        return switch (world) {
            case FRAME_BEGIN, FRAME_END -> null;
            case SKY -> LumenPhase.SKY;
            case TERRAIN_OPAQUE -> LumenPhase.TERRAIN_OPAQUE;
            case ENTITIES -> LumenPhase.ENTITIES;
            case BLOCK_ENTITIES -> LumenPhase.BLOCK_ENTITIES;
            case DESTROY_OVERLAY -> LumenPhase.DESTROY_OVERLAY;
            case HAND -> LumenPhase.HAND;
            case DEFERRED -> LumenPhase.DEFERRED;
            case ENTITIES_TRANSLUCENT -> LumenPhase.ENTITIES_TRANSLUCENT;
            case TERRAIN_TRANSLUCENT -> LumenPhase.TERRAIN_TRANSLUCENT;
            case TRIPWIRE -> LumenPhase.TRIPWIRE;
            case PARTICLES -> LumenPhase.PARTICLES;
            case CLOUDS -> LumenPhase.CLOUDS;
            case WEATHER -> LumenPhase.WEATHER;
            case WORLD_BORDER -> LumenPhase.WORLD_BORDER;
            case HAND_TRANSLUCENT -> LumenPhase.HAND_TRANSLUCENT;
            case COMPOSITE -> LumenPhase.COMPOSITE;
            case FINAL -> LumenPhase.FINAL;
        };
    }
}
