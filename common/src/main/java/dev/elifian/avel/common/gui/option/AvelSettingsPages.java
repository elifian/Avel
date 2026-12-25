package dev.elifian.avel.common.gui.option;

import static dev.elifian.avel.common.gui.option.AvelImpact.Load.CPU;
import static dev.elifian.avel.common.gui.option.AvelImpact.Load.GPU;
import static dev.elifian.avel.common.gui.option.AvelImpact.Load.GPU_CPU;
import static dev.elifian.avel.common.gui.option.AvelImpact.high;
import static dev.elifian.avel.common.gui.option.AvelImpact.low;
import static dev.elifian.avel.common.gui.option.AvelImpact.medium;
import static dev.elifian.avel.common.gui.option.AvelImpact.saves;
import static dev.elifian.avel.common.gui.option.AvelImpact.varies;

import dev.elifian.avel.common.api.settings.AvelSettingsEntry;
import dev.elifian.avel.common.api.settings.AvelSettingsPage;
import dev.elifian.avel.common.compat.sodium.AvelSodiumCompat;
import dev.elifian.avel.common.config.AvelConfig;
import dev.elifian.avel.common.gui.screen.AvelPackScreen;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.chaoslib.core.screen.ChaosPagedSettingsScreen.Page;
import dev.elifian.chaoslib.core.screen.ChaosSettingsChanges;
import dev.elifian.chaoslib.core.screen.ChaosSettingsChanges.Value;
import dev.elifian.chaoslib.core.screen.ChaosSettingsOption;
import dev.elifian.chaoslib.core.screen.ChaosSettingsOption.Action;
import dev.elifian.chaoslib.core.screen.ChaosSettingsOption.Cycle;
import dev.elifian.chaoslib.core.screen.ChaosSettingsOption.Slider;
import dev.elifian.chaoslib.core.screen.ChaosSettingsOption.Toggle;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import java.util.function.Supplier;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class AvelSettingsPages {
    private static final int SLIDER_MIN = 0;
    private static final int SLIDER_STEP = 1;
    private static final int FIRST_PROFILE = 1;
    private static final BooleanSupplier ALWAYS = () -> true;
    private static final BooleanSupplier NEVER = () -> false;
    private static final Component OPEN = Component.translatable("avel.settings.open");

    private AvelSettingsPages() {
    }

    public static List<Page> create(ChaosSettingsChanges changes) {
        AvelVideoSettings settings = AvelVideoSettings.get();
        List<Page> pages = new ArrayList<>(List.of(shadersPage(settings, changes), renderingPage(settings, changes), toolsPage(settings, changes), specialPage(settings, changes), experimentalPage(settings, changes)));
        if (settings.hasDistantHorizons()) pages.add(distantHorizonsPage(settings, changes));
        for (AvelSettingsPage page : AvelRuntimeManager.get().settingsIntegrations().pages()) {
            pages.add(integrationPage(page, changes));
        }
        return pages;
    }

    private static Page shadersPage(AvelVideoSettings settings, ChaosSettingsChanges changes) {
        List<ChaosSettingsOption> shaderPack = List.of(packAction(settings, changes), profileCycle(settings, changes), action("pack_settings", null, settings::isPackLoaded, () -> OPEN, AvelVideoSettings::openPackSettings));
        List<ChaosSettingsOption> loading = List.of(toggle(changes, "show_loading_progress", AvelImpact.NONE, settings::loadShowLoadingProgress, settings::applyShowLoadingProgress));
        return page("shaders", shaderPack, loading);
    }

    private static Action packAction(AvelVideoSettings settings, ChaosSettingsChanges changes) {
        Value<Boolean> isEnabled = changes.track(settings.areShadersEnabled(), enabled -> {
            if (enabled != settings.areShadersEnabled()) settings.toggleShaders();
        });
        return new Action(text("pack"), tooltip("pack"), high(GPU), ALWAYS, AvelPackScreen::currentPackLabel, parent -> AvelVideoSettings.openPackPicker(parent, () -> {
                }), isEnabled::get, () -> isEnabled.set(!isEnabled.get()), true, isEnabled::isChanged);
    }

    private static Cycle profileCycle(AvelVideoSettings settings, ChaosSettingsChanges changes) {
        Value<Integer> profile = changes.track(settings.loadProfile(), settings::stageProfile);
        return new Cycle(text("profile"), tooltip("profile"), varies(GPU), () -> settings.profileCount() > 0, () -> settings.profileLabel(profile.get()), direction -> {
                    if (profile.get() < FIRST_PROFILE) {
                        profile.set(direction > 0 ? FIRST_PROFILE : settings.profileCount());
                    } else {
                        int offset = profile.get() - FIRST_PROFILE + direction;
                        profile.set(Math.floorMod(offset, settings.profileCount()) + FIRST_PROFILE);
                    }
                }, null, null, profile::isChanged);
    }

    private static Page renderingPage(AvelVideoSettings settings, ChaosSettingsChanges changes) {
        List<ChaosSettingsOption> resolution = resolutionOptions(settings, changes);
        List<ChaosSettingsOption> shadows = shadowOptions(settings, changes);
        List<ChaosSettingsOption> framePacing = framePacingOptions(settings, changes);
        if (!AvelConfig.HAS_VANILLA_WORLD_OPTIMIZATIONS) return page("rendering", resolution, shadows, framePacing);
        List<ChaosSettingsOption> unshadedScaling = List.of(toggle(changes, "render_scale_without_shaders", high(GPU), settings::loadRenderScaleWithoutShaders, settings::applyRenderScaleWithoutShaders));
        return page("rendering", resolution, unshadedScaling, shadows, framePacing);
    }

    private static List<ChaosSettingsOption> resolutionOptions(AvelVideoSettings settings, ChaosSettingsChanges changes) {
        return List.of(previewed(slider(changes, "render_scale", "render_scale", high(GPU), AvelVideoSettings.ADAPTIVE_RENDER_SCALE_STEP, AvelVideoSettings.NATIVE_RENDER_SCALE_STEP, SLIDER_STEP, settings.loadRenderScaleStep(), settings::stageRenderScaleStep, settings::renderScaleLabel), AvelVideoSettings.ADAPTIVE_RENDER_SCALE_STEP, AvelVideoSettings.NATIVE_RENDER_SCALE_STEP, SLIDER_STEP, step -> AvelRuntimeManager.get().settingsPreview().showRenderScale(AvelVideoSettings.renderScaleOfStep(step))), previewed(slider(changes, "upscaler_sharpness", "upscaler_sharpness", low(GPU), AvelVideoSettings.MIN_UPSCALER_SHARPNESS, AvelVideoSettings.MAX_UPSCALER_SHARPNESS, AvelVideoSettings.UPSCALER_SHARPNESS_STEP, settings.loadUpscalerSharpness(), settings::applyUpscalerSharpness, settings::upscalerSharpnessLabel), AvelVideoSettings.MIN_UPSCALER_SHARPNESS, AvelVideoSettings.MAX_UPSCALER_SHARPNESS, AvelVideoSettings.UPSCALER_SHARPNESS_STEP, AvelRuntimeManager.get().settingsPreview()::showUpscalerSharpness));
    }

    private static List<ChaosSettingsOption> shadowOptions(AvelVideoSettings settings, ChaosSettingsChanges changes) {
        return List.of(slider(changes, "shadow_cadence", "shadow_cadence", high(GPU_CPU), SLIDER_MIN, AvelVideoSettings.MAX_SHADOW_CADENCE, SLIDER_STEP, settings.loadShadowCadence(), settings::stageShadowCadence, settings::shadowCadenceLabel), checked(changes, slider(changes, "shadow_reuse", "shadow_reuse", saves(GPU_CPU), AvelVideoSettings.MIN_SHADOW_REUSE_FRAMES, AvelVideoSettings.MAX_SHADOW_REUSE_FRAMES, SLIDER_STEP, settings.loadShadowReuseFrames(), settings::applyShadowReuseFrames, settings::shadowReuseFramesLabel), settings::loadShadowReuse, settings::applyShadowReuse), slider(changes, "shadow_distance", "shadow_distance", high(GPU_CPU), SLIDER_MIN, AvelVideoSettings.UNLIMITED_SHADOW_DISTANCE_STEP, SLIDER_STEP, settings.loadShadowDistanceStep(), settings::stageShadowDistanceStep, settings::shadowDistanceLabel), slider(changes, "shadow_block_entities", "shadow_block_entities", medium(CPU), AvelVideoSettings.MIN_SHADOW_BLOCK_ENTITY_DISTANCE, AvelVideoSettings.MAX_SHADOW_BLOCK_ENTITY_DISTANCE, AvelVideoSettings.SHADOW_BLOCK_ENTITY_DISTANCE_STEP, settings.loadShadowBlockEntityDistance(), settings::applyShadowBlockEntityDistance, settings::shadowBlockEntityDistanceLabel), slider(changes, "shadow_entities", "shadow_entities", medium(CPU), AvelVideoSettings.MIN_SHADOW_ENTITY_DISTANCE, AvelVideoSettings.MAX_SHADOW_ENTITY_DISTANCE, AvelVideoSettings.SHADOW_ENTITY_DISTANCE_STEP, settings.loadShadowEntityDistance(), settings::applyShadowEntityDistance, settings::shadowEntityDistanceLabel), slider(changes, "shadow_entity_cadence", "shadow_entity_cadence", saves(CPU), AvelVideoSettings.MIN_SHADOW_ENTITY_CADENCE, AvelVideoSettings.MAX_SHADOW_ENTITY_CADENCE, SLIDER_STEP, settings.loadShadowEntityCadence(), settings::applyShadowEntityCadence, settings::shadowEntityCadenceLabel));
    }

    private static List<ChaosSettingsOption> framePacingOptions(AvelVideoSettings settings, ChaosSettingsChanges changes) {
        return List.of(toggle(changes, "frame_pacing_without_shaders", saves(GPU), settings::loadFramePacingWithoutShaders, settings::applyFramePacingWithoutShaders), checked(changes, slider(changes, "adaptive_frame_pacing", "frame_pacing", saves(GPU), AvelVideoSettings.BOOSTED_MONITOR_FRAME_PACING_STEP, AvelVideoSettings.FRAME_PACING_TARGET_STEPS, SLIDER_STEP, settings.loadFramePacingTargetStep(), settings::applyFramePacingTargetStep, settings::framePacingTargetLabel), settings::loadAdaptiveFramePacingEnabled, settings::applyAdaptiveFramePacingEnabled), checked(changes, slider(changes, "menu_fps", "menu_fps_limit", saves(GPU_CPU), AvelVideoSettings.MIN_MENU_FPS, AvelVideoSettings.MAX_MENU_FPS, AvelVideoSettings.IDLE_FPS_STEP, settings.loadMenuFps(), settings::applyMenuFps, settings::menuFpsLabel), settings::loadMenuThrottlingEnabled, settings::applyMenuThrottlingEnabled), checked(changes, slider(changes, "background_fps", "background_fps_limit", saves(GPU_CPU), AvelVideoSettings.MIN_BACKGROUND_FPS, AvelVideoSettings.MAX_BACKGROUND_FPS, AvelVideoSettings.IDLE_FPS_STEP, settings.loadBackgroundFps(), settings::applyBackgroundFps, settings::backgroundFpsLabel), settings::loadBackgroundThrottlingEnabled, settings::applyBackgroundThrottlingEnabled));
    }

    private static Page toolsPage(AvelVideoSettings settings, ChaosSettingsChanges changes) {
        List<ChaosSettingsOption> profiler = List.of(profilerOverlayCycle(settings, changes), toggle(changes, "profiler_recording", medium(CPU), settings::loadProfilerRecording, settings::applyProfilerRecording));
        List<ChaosSettingsOption> modOverrides = List.of(action("mod_overrides", null, ALWAYS, () -> OPEN, AvelVideoSettings::openModOverrides));
        return page("tools", profiler, modOverrides);
    }

    private static Cycle profilerOverlayCycle(AvelVideoSettings settings, ChaosSettingsChanges changes) {
        Value<Integer> mode = changes.track(settings.loadProfilerOverlayMode(), settings::applyProfilerOverlayMode);
        Value<Boolean> isShown = changes.track(settings.loadProfilerOverlayEnabled(), settings::applyProfilerOverlayEnabled);
        return new Cycle(text("profiler_overlay"), tooltip("profiler_overlay"), low(CPU), ALWAYS, () -> settings.profilerOverlayModeLabel(mode.get()), direction -> mode.set(Math.floorMod(mode.get() + direction, AvelVideoSettings.PROFILER_OVERLAY_MODES)), isShown::get, isShown::set, () -> mode.isChanged() || isShown.isChanged());
    }

    private static Page specialPage(AvelVideoSettings settings, ChaosSettingsChanges changes) {
        return page("special", List.of(toggle(changes, "menu_follows_cursor", AvelImpact.NONE, settings::loadMenuFollowsCursor, settings::applyMenuFollowsCursor), action("button_position", null, () -> !AvelSodiumCompat.isSodiumPresent(), () -> OPEN, AvelVideoSettings::openButtonLayout), action("color_calibration", low(GPU), ALWAYS, () -> text("color_calibration.button"), AvelVideoSettings::openColorCalibration), toggle(changes, "flash_protection", low(GPU), settings::loadFlashProtection, settings::applyFlashProtection), slider(changes, "brightness_limit", "brightness_limit", low(GPU), AvelVideoSettings.MIN_BRIGHTNESS_LIMIT, AvelVideoSettings.MAX_BRIGHTNESS_LIMIT, AvelVideoSettings.BRIGHTNESS_LIMIT_STEP, settings.loadBrightnessLimit(), settings::applyBrightnessLimit, settings::brightnessLimitLabel)));
    }

    private static Page experimentalPage(AvelVideoSettings settings, ChaosSettingsChanges changes) {
        ChaosSettingsOption spreadEntityTicks = toggle(changes, "spread_entity_ticks", saves(CPU), settings::loadSpreadEntityTicks, settings::applySpreadEntityTicks);
        if (!AvelConfig.HAS_VANILLA_WORLD_OPTIMIZATIONS) return page("experimental", List.of(spreadEntityTicks));
        ChaosSettingsOption textMeshCache = toggle(changes, "text_mesh_cache", saves(CPU), settings::loadTextMeshCache, settings::applyTextMeshCache);
        ChaosSettingsOption farOpaqueLeaves = checked(changes, slider(changes, "far_opaque_leaves", "far_opaque_leaves", saves(GPU), AvelVideoSettings.MIN_FAR_LEAVES_DISTANCE, AvelVideoSettings.MAX_FAR_LEAVES_DISTANCE, AvelVideoSettings.FAR_LEAVES_DISTANCE_STEP, settings.loadFarLeavesDistance(), settings::applyFarLeavesDistance, settings::farLeavesDistanceLabel), settings::loadFarOpaqueLeaves, settings::applyFarOpaqueLeaves);
        return page("experimental", List.of(spreadEntityTicks, textMeshCache, farOpaqueLeaves));
    }

    private static Page distantHorizonsPage(AvelVideoSettings settings, ChaosSettingsChanges changes) {
        return new Page(Component.translatable("avel.video.page.distant_horizons"), List.of(List.of(toggle(changes, "distant_horizons_shadows", high(GPU_CPU), settings::loadDistantHorizonsShadows, settings::applyDistantHorizonsShadows), toggle(changes, "distant_horizons_translucent", low(GPU), settings::loadDistantHorizonsTranslucent, settings::applyDistantHorizonsTranslucent))), true);
    }

    private static Page integrationPage(AvelSettingsPage page, ChaosSettingsChanges changes) {
        List<List<ChaosSettingsOption>> groups = new ArrayList<>();
        for (List<AvelSettingsEntry> group : page.groups()) {
            groups.add(group.stream().map(entry -> integrationOption(entry, changes)).toList());
        }
        return new Page(page.title(), groups, true);
    }

    private static ChaosSettingsOption integrationOption(AvelSettingsEntry entry, ChaosSettingsChanges changes) {
        if (entry instanceof AvelSettingsEntry.Toggle toggle) {
            return toggle(changes, toggle.name(), toggle.tooltip(), null, toggle.load(), toggle.apply());
        }
        if (entry instanceof AvelSettingsEntry.Cycle cycle) return cycle(changes, cycle);
        if (entry instanceof AvelSettingsEntry.Slider slider) {
            return slider(changes, slider.name(), slider.tooltip(), null, slider.min(), slider.max(), slider.step(), slider.load().getAsInt(), slider.apply(), slider.label());
        }
        if (entry instanceof AvelSettingsEntry.CheckedSlider slider) {
            Slider option = slider(changes, slider.name(), slider.tooltip(), null, slider.min(), slider.max(), slider.step(), slider.load().getAsInt(), slider.apply(), slider.label());
            return checked(changes, option, slider.loadEnabled(), slider.applyEnabled());
        }
        AvelSettingsEntry.Action action = (AvelSettingsEntry.Action) entry;
        return action(action.name(), action.tooltip(), null, ALWAYS, action::button, action.open());
    }

    private static Cycle cycle(ChaosSettingsChanges changes, AvelSettingsEntry.Cycle cycle) {
        Value<Integer> value = changes.track(cycle.load().getAsInt(), cycle.apply()::accept);
        return new Cycle(cycle.name(), cycle.tooltip(), null, ALWAYS, () -> cycle.label().apply(value.get()), direction -> value.set(Math.floorMod(value.get() + direction, cycle.count())), null, null, value::isChanged);
    }

    private static Toggle toggle(ChaosSettingsChanges changes, String key, AvelImpact impact, BooleanSupplier load, Consumer<Boolean> apply) {
        return toggle(changes, text(key), tooltip(key), impact, load, apply);
    }

    private static Toggle toggle(ChaosSettingsChanges changes, Component name, Component tooltip, AvelImpact impact, BooleanSupplier load, Consumer<Boolean> apply) {
        Value<Boolean> value = changes.track(load.getAsBoolean(), apply);
        return new Toggle(name, tooltip, impact, value::get, value::set, value::isChanged);
    }

    private static Action action(String key, AvelImpact impact, BooleanSupplier active, Supplier<Component> label, Consumer<Screen> open) {
        return action(text(key), tooltip(key), impact, active, label, open);
    }

    private static Action action(Component name, Component tooltip, AvelImpact impact, BooleanSupplier active, Supplier<Component> label, Consumer<Screen> open) {
        return new Action(name, tooltip, impact, active, label, open, null, null, false, NEVER);
    }

    private static Slider slider(ChaosSettingsChanges changes, String nameKey, String tooltipKey, AvelImpact impact, int min, int max, int step, int initial, IntConsumer apply, IntFunction<Component> label) {
        return slider(changes, text(nameKey), tooltip(tooltipKey), impact, min, max, step, initial, apply, label);
    }

    private static Slider slider(ChaosSettingsChanges changes, Component name, Component tooltip, AvelImpact impact, int min, int max, int step, int initial, IntConsumer apply, IntFunction<Component> label) {
        Value<Integer> value = changes.track(initial, apply::accept);
        return new Slider(name, tooltip, impact, ALWAYS, () -> (value.get() - min) / (double) (max - min), position -> label.apply(Slider.valueAt(position, min, max, step)), min, max, step, position -> value.set(Slider.valueAt(position, min, max, step)), null, null, null, value::isChanged);
    }

    private static Slider checked(ChaosSettingsChanges changes, Slider slider, BooleanSupplier load, Consumer<Boolean> apply) {
        Value<Boolean> isChecked = changes.track(load.getAsBoolean(), apply);
        return new Slider(slider.name(), slider.tooltip(), slider.impact(), slider.active(), slider.position(), slider.label(), slider.min(), slider.max(), slider.step(), slider.apply(), isChecked::get, isChecked::set, slider.preview(),
                () -> slider.isChanged() || isChecked.isChanged());
    }

    private static Slider previewed(Slider slider, int min, int max, int step, IntConsumer preview) {
        return new Slider(slider.name(), slider.tooltip(), slider.impact(), slider.active(), slider.position(), slider.label(), slider.min(), slider.max(), slider.step(), slider.apply(), null, null, position -> preview.accept(Slider.valueAt(position, min, max, step)), slider.changed());
    }

    @SafeVarargs
    private static Page page(String id, List<ChaosSettingsOption>... groups) {
        return new Page(Component.translatable("avel.video.page." + id), List.of(groups), false);
    }

    private static Component text(String key) {
        return Component.translatable("avel.video." + key);
    }

    private static Component tooltip(String key) {
        return Component.translatable("avel.video." + key + ".tooltip");
    }
}
