package dev.elifian.avel.common.runtime.host;

import dev.elifian.avel.common.AvelWorldPhase;
import dev.elifian.avel.common.api.control.AvelSkyElement;
import dev.elifian.avel.common.profiler.AvelProfiler;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.avel.common.runtime.material.id.AvelMaterialIds;
import dev.elifian.avel.common.runtime.shadow.AvelUnmeshedBlockEntities;
import java.util.EnumSet;
import java.util.Set;
//#if MC < 26.3
import dev.elifian.avel.common.debug.AvelGlDebug;
//#endif

/** State of the world frame that the vanilla hooks drive and the runtime reads. Render thread only. */
public final class AvelWorldFrame {
    private static final AvelFrameInput FRAME_INPUT = new AvelFrameInput();
    private static final Set<AvelWorldPhase> REGION_PHASES = EnumSet.of(AvelWorldPhase.SKY, AvelWorldPhase.TERRAIN_OPAQUE, AvelWorldPhase.ENTITIES, AvelWorldPhase.BLOCK_ENTITIES, AvelWorldPhase.DESTROY_OVERLAY, AvelWorldPhase.TERRAIN_TRANSLUCENT, AvelWorldPhase.TRIPWIRE, AvelWorldPhase.PARTICLES, AvelWorldPhase.CLOUDS, AvelWorldPhase.WEATHER, AvelWorldPhase.WORLD_BORDER);
    private static final Set<AvelSkyElement> MOD_RENDERED_THIS_FRAME = EnumSet.noneOf(AvelSkyElement.class);
    private static final Set<AvelSkyElement> MAIN_CLAIMS = EnumSet.noneOf(AvelSkyElement.class);

    private static AvelFrameInput regionInput;
    private static boolean isInFrame;
    private static boolean hasEnteredFinalPhase;
    private static AvelWorldPhase phase = AvelWorldPhase.FRAME_END;

    private AvelWorldFrame() {
    }

    public static void begin() {
        isInFrame = true;
        hasEnteredFinalPhase = false;
        MOD_RENDERED_THIS_FRAME.clear();
    }

    public static void enterFinalPhase() {
        if (isInFrame && !hasEnteredFinalPhase) {
            hasEnteredFinalPhase = true;
            announcePhase(AvelWorldPhase.FINAL, null);
        }
    }

    public static void end() {
        isInFrame = false;
        announcePhase(AvelWorldPhase.FRAME_END, null);
    }

    /** The player left the level: drops every reference to it so the client can free it before the next one loads. */
    public static void leaveLevel() {
        FRAME_INPUT.level = null;
        AvelUnmeshedBlockEntities.forgetLevel();
        AvelWorld.terrainBackend().leaveLevel();
        AvelWorld.control().leaveLevel();
        AvelWorld.runtime().leaveLevel();
    }

    public static boolean isInFrame() {
        return isInFrame;
    }

    public static boolean isRenderingRegion() {
        return regionInput != null;
    }

    /** Region draws reuse the main frame's sky claims: the main ones are set aside and restored by {@link #exitRegion()}. */
    public static void enterRegion(AvelFrameInput input) {
        regionInput = input;
        MAIN_CLAIMS.clear();
        MAIN_CLAIMS.addAll(MOD_RENDERED_THIS_FRAME);
        MOD_RENDERED_THIS_FRAME.clear();
    }

    public static void exitRegion() {
        regionInput = null;
        MOD_RENDERED_THIS_FRAME.clear();
        MOD_RENDERED_THIS_FRAME.addAll(MAIN_CLAIMS);
    }

    public static AvelFrameInput frameInput() {
        return regionInput != null ? regionInput : FRAME_INPUT;
    }

    public static AvelFrameInput mainFrameInput() {
        return FRAME_INPUT;
    }

    public static AvelWorldPhase phase() {
        return phase;
    }

    /** Whether a mod renders the element for the first time this frame, and so claims it. */
    public static boolean claimSkyElement(AvelSkyElement element) {
        return isInFrame && MOD_RENDERED_THIS_FRAME.add(element);
    }

    public static void enterPhase(AvelWorldPhase worldPhase) {
        if (!isInFrame) return;
        if (regionInput != null && !REGION_PHASES.contains(worldPhase)) return;
        announcePhase(worldPhase, null);
    }

    /** Region views re-enter world phases inside the main view's hand phase; only main view phases are profiled as spans. */
    public static void announcePhase(AvelWorldPhase worldPhase, AvelFrameInput frameInput) {
//#if MC < 26.3
        AvelGlDebug.enterPhase(worldPhase);
//#endif
        AvelProfiler profiler = AvelRuntimeManager.get().profiler();
        boolean isProfiled = regionInput == null && profiler.isProfiling();
        if (isProfiled) profiler.beforeWorldPhase(worldPhase);
        phase = worldPhase;
        AvelWorld.control().enterPhase(worldPhase);
        AvelMaterialIds.resetAtPhaseBoundary();
        AvelWorld.runtime().enterPhase(worldPhase, frameInput);
        AvelWorld.control().phaseEntered(worldPhase);
        if (isProfiled) profiler.afterWorldPhase(worldPhase, AvelWorld.isActive());
    }
}
