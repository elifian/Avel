package dev.elifian.chaoslumen.common.api.event;

import dev.elifian.chaoslib.common.api.ChaosApi;
import dev.elifian.chaoslumen.common.api.LumenApi;
import dev.elifian.chaoslumen.common.api.control.LumenElementMode;
import dev.elifian.chaoslumen.common.api.control.LumenSkyElement;
import dev.elifian.chaoslumen.common.api.pack.LumenPackInfo;
import dev.elifian.chaoslumen.common.api.pass.LumenPhase;
import dev.elifian.chaoslumen.common.api.pass.LumenStage;
import java.util.List;
import java.util.Map;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4fc;

/**
 * Rendering and shader-pack events. Callbacks run on the render thread unless stated otherwise; failures are reported
 * without escaping into rendering.
 */
@ChaosApi.Since("0.1.0")
public interface LumenListener {
    /**
     * A level frame starts, with or without a pack; the frame's scene and element overrides are already resolved, and
     * overrides set here apply from this frame on.
     */
    default void frameBegin(float partialTick) {
    }

    /** The level frame finished (after the pack's final pass when one is active). */
    default void frameEnd() {
    }

    /** Called before a render phase and before that phase's pack passes. */
    default void phaseBegin(LumenPhase phase) {
    }

    /** Called after a render phase, before the next phase or frame end. */
    default void phaseEnd(LumenPhase phase) {
    }

    /**
     * Called before a pack pass with that pass's targets bound.
     *
     * @return false to cancel the pass for this frame; surrounding mod passes still run
     */
    default boolean beforePass(String pass, LumenStage stage) {
        return true;
    }

    /** After pack pass pass ran or was cancelled. */
    default void afterPass(String pass, LumenStage stage) {
    }

    /**
     * A pack finished loading and renders from the next frame.
     *
     * @param isReload whether the same pack was loaded before (options changed, LumenApi.reload())
     */
    default void packLoaded(LumenPackInfo pack, boolean isReload) {
    }

    /** The pack stops rendering (shaders switched off, another pack selected, or before a reload). */
    default void packUnloaded(LumenPackInfo pack) {
    }

    /**
     * Called before a pack option or profile changes.
     *
     * @return false to reject the change
     */
    default boolean optionChanging(String option, String oldValue, String newValue) {
        return true;
    }

    /** Option values were stored; the pack reloads with them. changed maps option to new value. */
    default void optionsChanged(Map<String, String> changed) {
    }

    /** The selected pack failed to load or start; vanilla rendering continues. */
    default void packFailed(String packName, List<String> problems) {
    }

    /**
     * The player switched shaders on or off (video settings, pack screen, LumenApi.selectPack); the pack
     * loads or unloads before the next frame.
     */
    default void shadersToggled(boolean enabled) {
    }

    /**
     * The pack now renders a level of another dimension; packFolder is the pack folder whose programs draw it
     * (world0, world-1, world1, a modded dimension's folder, or the fallback).
     */
    default void dimensionChanged(ResourceLocation dimension, String packFolder) {
    }

    /**
     * The pack's screen-sized targets were recreated at a new internal size (window resized or render scale changed).
     */
    default void targetsResized(int width, int height) {
    }

    /** Called after the shadow pass begins, with the matrices visible to pack shaders for this frame. */
    default void shadowPassBegin(Matrix4fc shadowModelView, Matrix4fc shadowProjection) {
    }

    /** The shadow pass finished drawing, before .afterPass of shadow and the shadowcomp passes. */
    default void shadowPassEnd() {
    }

    /** Pack pass pass did not run this frame (no .afterPass follows). */
    default void passSkipped(String pass, LumenStage stage, LumenPassSkipReason reason) {
    }

    /** Called when the effective renderer mode of a sky element changes. */
    default void skyElementModeChanged(LumenSkyElement element, LumenElementMode previous, LumenElementMode current) {
    }

    /** Called when element compatibility rules switch the pack to programs compiled with different option values. */
    default void elementVariantSwitched(Map<String, String> previousOptions, Map<String, String> currentOptions) {
    }

    /** Called when the day phase changes. previous is null on the first tick of a level. */
    default void dayPhaseChanged(LumenDayPhase previous, LumenDayPhase current) {
    }

    /** The weather changed, checked once per game tick. previous is null on the first tick of a level. */
    default void weatherChanged(LumenWeather previous, LumenWeather current) {
    }

    /**
     * Called once when the client level advances by one or more ticks. Use it for world queries that are too expensive
     * per frame. No callback occurs while paused single-player time is stationary.
     */
    default void levelTicked(ClientLevel level) {
    }

    /**
     * Called before vanilla creates a nearby rain splash or smoke puff. Return false when the mod replaces that
     * particle. This client-thread callback may run about one hundred times per tick in heavy rain.
     */
    default boolean rainSplash(ClientLevel level, ParticleOptions particle, double x, double y, double z) {
        return true;
    }
}
