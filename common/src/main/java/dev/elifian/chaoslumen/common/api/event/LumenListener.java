package dev.elifian.chaoslumen.common.api.event;

import dev.elifian.chaoslumen.common.api.LumenApi;
import dev.elifian.chaoslumen.common.api.control.LumenElementMode;
import dev.elifian.chaoslumen.common.api.control.LumenSkyElement;
import dev.elifian.chaoslumen.common.api.pack.LumenPackInfo;
import dev.elifian.chaoslumen.common.api.pack.LumenPackOptions;
import dev.elifian.chaoslumen.common.api.pass.LumenPhase;
import dev.elifian.chaoslumen.common.api.pass.LumenStage;
import java.util.List;
import java.util.Map;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4fc;

/**
 * ChaosLumen events, registered through {@link LumenApi#registerListener}. Every method has an empty default, so a
 * listener implements only what it needs. Called on the render thread; an exception thrown by a listener is logged
 * and reported in the pack diagnostics, never propagated into rendering. Change events ({@link #dayPhaseChanged},
 * {@link #skyElementModeChanged}, …) fire only when the value changes and cost nothing while no listener is
 * registered.
 */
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

    /**
     * A render phase of the level frame starts, with or without a pack, right after {@link #phaseEnd} of the previous
     * one and before the pack's passes of that phase run.
     */
    default void phaseBegin(LumenPhase phase) {
    }

    /** The render phase ends: the next phase begins, or the level frame ends (before {@link #frameEnd}). */
    default void phaseEnd(LumenPhase phase) {
    }

    /**
     * Before pack pass {@code pass} runs ({@code shadow}, {@code prepare1}, {@code gbuffers}, {@code deferred},
     * {@code composite3}, {@code final}, …). Pack targets are bound like for the pass; a listener may draw into them.
     *
     * @return {@code false} cancels the pack's pass for this frame (mod passes inserted around it still run;
     *         cancelling {@code final} copies {@code colortex0} to the screen instead, cancelling {@code gbuffers}
     *         or {@code gbuffers_translucent} has no effect)
     */
    default boolean beforePass(String pass, LumenStage stage) {
        return true;
    }

    /** After pack pass {@code pass} ran or was cancelled. */
    default void afterPass(String pass, LumenStage stage) {
    }

    /**
     * A pack finished loading and renders from the next frame.
     *
     * @param isReload whether the same pack was loaded before (options changed, {@link LumenApi#reload()})
     */
    default void packLoaded(LumenPackInfo pack, boolean isReload) {
    }

    /** The pack stops rendering (shaders switched off, another pack selected, or before a reload). */
    default void packUnloaded(LumenPackInfo pack) {
    }

    /**
     * An option of the loaded pack is about to change ({@link LumenPackOptions#set}, the options screen, or a
     * profile).
     *
     * @return {@code false} vetoes the change
     */
    default boolean optionChanging(String option, String oldValue, String newValue) {
        return true;
    }

    /** Option values were stored; the pack reloads with them. {@code changed} maps option to new value. */
    default void optionsChanged(Map<String, String> changed) {
    }

    /** The selected pack failed to load or start; vanilla rendering continues. */
    default void packFailed(String packName, List<String> problems) {
    }

    /**
     * The player switched shaders on or off (video settings, pack screen, {@link LumenApi#selectPack}); the pack
     * loads or unloads before the next frame.
     */
    default void shadersToggled(boolean enabled) {
    }

    /**
     * The pack now renders a level of another dimension; {@code packFolder} is the pack folder whose programs draw it
     * ({@code world0}, {@code world-1}, {@code world1}, a modded dimension's folder, or the fallback).
     */
    default void dimensionChanged(ResourceLocation dimension, String packFolder) {
    }

    /** The pack's screen-sized targets were recreated at a new internal size (window resized or render scale changed). */
    default void targetsResized(int width, int height) {
    }

    /**
     * The shadow pass starts, after {@link #beforePass} of {@code shadow}; the matrices are the ones the pack sees as
     * {@code shadowModelView}/{@code shadowProjection} this frame (valid during the call only).
     */
    default void shadowPassBegin(Matrix4fc shadowModelView, Matrix4fc shadowProjection) {
    }

    /** The shadow pass finished drawing, before {@link #afterPass} of {@code shadow} and the shadowcomp passes. */
    default void shadowPassEnd() {
    }

    /** Pack pass {@code pass} did not run this frame (no {@link #afterPass} follows). */
    default void passSkipped(String pass, LumenStage stage, LumenPassSkipReason reason) {
    }

    /**
     * The effective mode of a sky element changed: an override started, ended, faded past half weight, or the player
     * blocked it.
     */
    default void skyElementModeChanged(LumenSkyElement element, LumenElementMode previous, LumenElementMode current) {
    }

    /**
     * The pack switched to programs compiled with other option values because sky element modes changed (pack compat
     * mappings, e.g. Complementary's clouds); the maps hold the option values each variant forces (empty = the
     * player's own values).
     */
    default void elementVariantSwitched(Map<String, String> previousOptions, Map<String, String> currentOptions) {
    }

    /**
     * The part of the day changed, checked once per game tick. {@code previous} is {@code null} on the first tick of
     * a level.
     */
    default void dayPhaseChanged(LumenDayPhase previous, LumenDayPhase current) {
    }

    /** The weather changed, checked once per game tick. {@code previous} is {@code null} on the first tick of a level. */
    default void weatherChanged(LumenWeather previous, LumenWeather current) {
    }

    /**
     * The client level advanced by a game tick, checked once per frame before {@link #dayPhaseChanged} and
     * {@link #weatherChanged}: the place for world queries that are too costly per frame (nearby blocks, the biome at
     * the camera). Several ticks that pass within one frame are reported once; nothing is reported while the game
     * time stands still (paused single player).
     */
    default void levelTicked(ClientLevel level) {
    }

    /**
     * Vanilla is about to spawn a rain splash where rain hits a block near the camera: {@code particle} is
     * {@code ParticleTypes.RAIN}, or {@code ParticleTypes.SMOKE} on lava, magma and lit campfires. Return
     * {@code false} to drop it, e.g. when the mod spawns its own splash or ripple there. Client thread, up to about a
     * hundred calls per tick in heavy rain; the hit sounds are not affected.
     */
    default boolean rainSplash(ClientLevel level, ParticleOptions particle, double x, double y, double z) {
        return true;
    }
}
