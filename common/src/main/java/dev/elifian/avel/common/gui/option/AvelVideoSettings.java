package dev.elifian.avel.common.gui.option;

import dev.elifian.avel.common.compat.distanthorizons.AvelDistantHorizons;
import dev.elifian.avel.common.config.AvelConfig;
import dev.elifian.avel.common.config.AvelGpuTier;
import dev.elifian.avel.common.gui.screen.AvelButtonLayoutScreen;
import dev.elifian.avel.common.gui.screen.AvelColorCalibrationScreen;
import dev.elifian.avel.common.gui.screen.AvelModOverridesScreen;
import dev.elifian.avel.common.gui.screen.AvelOptionsScreen;
import dev.elifian.avel.common.gui.screen.AvelPackScreen;
import dev.elifian.avel.common.pack.AvelPack;
import dev.elifian.avel.common.profiler.AvelProfiler;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

public final class AvelVideoSettings {
    public static final int ADAPTIVE_RENDER_SCALE_STEP = 0;
    public static final int FIRST_RENDER_SCALE_STEP = 1;
    public static final int NATIVE_RENDER_SCALE_STEP = 51;
    public static final int MAX_SHADOW_CADENCE = 4;
    public static final int MAX_SHADOW_DISTANCE_CHUNKS = 32;
    public static final int UNLIMITED_SHADOW_DISTANCE_STEP = MAX_SHADOW_DISTANCE_CHUNKS + 1;
    public static final int BOOSTED_MONITOR_FRAME_PACING_STEP = 0;
    public static final int MONITOR_FRAME_PACING_STEP = 1;
    public static final int FRAME_PACING_TARGET_STEPS = 23;
    public static final int DEFAULT_SHADOW_CADENCE = AvelConfig.DEFAULT_SHADOW_CADENCE;
    public static final int DEFAULT_RENDER_SCALE_STEP = renderScaleToStep(AvelConfig.DEFAULT_RENDER_SCALE);
    public static final int MIN_UPSCALER_SHARPNESS = AvelConfig.MIN_UPSCALER_SHARPNESS;
    public static final int MAX_UPSCALER_SHARPNESS = AvelConfig.MAX_UPSCALER_SHARPNESS;
    public static final int DEFAULT_UPSCALER_SHARPNESS = AvelConfig.DEFAULT_UPSCALER_SHARPNESS;
    public static final int UPSCALER_SHARPNESS_STEP = 1;
    public static final int MIN_MENU_FPS = AvelConfig.MIN_MENU_FPS;
    public static final int MAX_MENU_FPS = AvelConfig.MAX_MENU_FPS;
    public static final int MIN_BACKGROUND_FPS = AvelConfig.MIN_BACKGROUND_FPS;
    public static final int MAX_BACKGROUND_FPS = AvelConfig.MAX_BACKGROUND_FPS;
    public static final int DEFAULT_MENU_FPS = AvelConfig.DEFAULT_MENU_FPS;
    public static final int DEFAULT_BACKGROUND_FPS = AvelConfig.DEFAULT_BACKGROUND_FPS;
    public static final int IDLE_FPS_STEP = 5;
    public static final int MIN_BRIGHTNESS_LIMIT = AvelConfig.MIN_BRIGHTNESS_LIMIT;
    public static final int MAX_BRIGHTNESS_LIMIT = AvelConfig.MAX_BRIGHTNESS_LIMIT;
    public static final int BRIGHTNESS_LIMIT_STEP = 5;
    public static final int MIN_SHADOW_REUSE_FRAMES = AvelConfig.MIN_SHADOW_REUSE_FRAMES;
    public static final int MAX_SHADOW_REUSE_FRAMES = AvelConfig.MAX_SHADOW_REUSE_FRAMES;
    public static final int DEFAULT_SHADOW_REUSE_FRAMES = AvelConfig.DEFAULT_SHADOW_REUSE_FRAMES;
    public static final int MIN_SHADOW_BLOCK_ENTITY_DISTANCE = AvelConfig.MIN_SHADOW_BLOCK_ENTITY_DISTANCE;
    public static final int MAX_SHADOW_BLOCK_ENTITY_DISTANCE = AvelConfig.MAX_SHADOW_BLOCK_ENTITY_DISTANCE;
    public static final int DEFAULT_SHADOW_BLOCK_ENTITY_DISTANCE = AvelConfig.DEFAULT_SHADOW_BLOCK_ENTITY_DISTANCE;
    public static final int SHADOW_BLOCK_ENTITY_DISTANCE_STEP = 8;
    public static final int MIN_SHADOW_ENTITY_DISTANCE = AvelConfig.MIN_SHADOW_ENTITY_DISTANCE;
    public static final int MAX_SHADOW_ENTITY_DISTANCE = AvelConfig.MAX_SHADOW_ENTITY_DISTANCE;
    public static final int DEFAULT_SHADOW_ENTITY_DISTANCE = AvelConfig.DEFAULT_SHADOW_ENTITY_DISTANCE;
    public static final int SHADOW_ENTITY_DISTANCE_STEP = 8;
    public static final int MIN_SHADOW_ENTITY_CADENCE = AvelConfig.MIN_SHADOW_ENTITY_CADENCE;
    public static final int MAX_SHADOW_ENTITY_CADENCE = AvelConfig.MAX_SHADOW_ENTITY_CADENCE;
    public static final int MIN_FAR_LEAVES_DISTANCE = AvelConfig.MIN_FAR_LEAVES_DISTANCE;
    public static final int MAX_FAR_LEAVES_DISTANCE = AvelConfig.MAX_FAR_LEAVES_DISTANCE;
    public static final int FAR_LEAVES_DISTANCE_STEP = 8;
    public static final int FPS_PROFILER_OVERLAY = AvelConfig.FPS_PROFILER_OVERLAY;
    public static final int DETAILED_PROFILER_OVERLAY = AvelConfig.DETAILED_PROFILER_OVERLAY;
    public static final int PROFILER_OVERLAY_MODES = DETAILED_PROFILER_OVERLAY + 1;

    private static final int TIER_DEFAULT_STEP = 0;
    private static final int CUSTOM_PROFILE_INDEX = 0;
    private static final float PERCENT = 100.0f;
    private static final int RENDER_SCALE_PERCENT_BEFORE_FIRST_STEP = 49;
    private static final int RENDER_SCALE_PERCENT_PER_STEP = 1;
    private static final float RENDER_SCALE_BEFORE_FIRST_STEP = RENDER_SCALE_PERCENT_BEFORE_FIRST_STEP / PERCENT;
    private static final float RENDER_SCALE_PER_STEP = RENDER_SCALE_PERCENT_PER_STEP / PERCENT;
    private static final float TIER_DEFAULT_RENDER_SCALE = 0.0f;
    private static final int EVERY_FRAME = 1;
    private static final int FIRST_FIXED_FRAME_PACING_STEP = 2;
    private static final int FRAME_PACING_TARGET_FPS_PER_STEP = 10;
    private static final AvelVideoSettings INSTANCE = new AvelVideoSettings();

    private final List<String> loadedPackProfiles = new ArrayList<>();
    private AvelPack profilePack;
    private AvelOptionsState profilePackOptions;

    private int renderScaleStep;
    private int loadedRenderScaleStep;
    private boolean isRenderScaleAuto;
    private int shadowCadence;
    private int shadowDistanceStep;
    private int profileIndex;
    private int loadedProfileIndex;

    private AvelVideoSettings() {
    }

    public static AvelVideoSettings get() {
        return INSTANCE;
    }

    public static void openPackPicker(Screen parent, Runnable onReturn) {
        Minecraft.getInstance().setScreen(new AvelPackScreen(parent, onReturn));
    }

    public static void openPackSettings(Screen parent) {
        Minecraft.getInstance().setScreen(new AvelOptionsScreen(parent));
    }

    public static void openModOverrides(Screen parent) {
        Minecraft.getInstance().setScreen(new AvelModOverridesScreen(parent));
    }

    /** Previews the pause screen in a world and the title screen outside one, as the button sits on whichever the player opens. */
    public static void openButtonLayout(Screen parent) {
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.setScreen(new AvelButtonLayoutScreen(parent, minecraft.level == null ? new TitleScreen() : new PauseScreen(true)));
    }

    public static void openColorCalibration(Screen parent) {
        Minecraft.getInstance().setScreen(new AvelColorCalibrationScreen(parent));
    }

    public boolean areShadersEnabled() {
        AvelRuntimeManager manager = AvelRuntimeManager.get();
        return manager.canRunPacks() && manager.setting(AvelConfig.SHADERS_ENABLED);
    }

    public void toggleShaders() {
        AvelRuntimeManager manager = AvelRuntimeManager.get();
        if (manager.canRunPacks()) {
            manager.applyShadersEnabled(!areShadersEnabled());
            return;
        }
        manager.showUnsupportedBackend();
    }

    public int loadRenderScaleStep() {
        float configured = AvelRuntimeManager.get().setting(AvelConfig.RENDER_SCALE);
        boolean isAdaptive = AvelRuntimeManager.get().setting(AvelConfig.ADAPTIVE_RENDER_SCALE);
        this.isRenderScaleAuto = !isAdaptive && configured <= TIER_DEFAULT_RENDER_SCALE;
        float scale = this.isRenderScaleAuto ? AvelRuntimeManager.get().gpuTier().defaultRenderScale() : configured;
        this.renderScaleStep = isAdaptive ? ADAPTIVE_RENDER_SCALE_STEP : Mth.clamp(renderScaleToStep(scale), FIRST_RENDER_SCALE_STEP, NATIVE_RENDER_SCALE_STEP);
        this.loadedRenderScaleStep = this.renderScaleStep;
        return this.renderScaleStep;
    }

    public void stageRenderScaleStep(int value) {
        this.renderScaleStep = value;
    }

    public Component renderScaleLabel(int step) {
        if (step == ADAPTIVE_RENDER_SCALE_STEP) return Component.translatable("avel.video.render_scale.adaptive");
        int clampedStep = Math.max(FIRST_RENDER_SCALE_STEP, step);
        int percent = stepToRenderScalePercent(clampedStep);
        String preset = renderScalePreset(percent);
        Component label = preset == null ? percentLabel(percent) : Component.translatable("avel.video.render_scale.preset", percentLabel(percent), Component.translatable("avel.video.render_scale.preset." + preset));
        return markDefault(label, clampedStep == DEFAULT_RENDER_SCALE_STEP);
    }

    public int loadUpscalerSharpness() {
        return AvelRuntimeManager.get().setting(AvelConfig.UPSCALER_SHARPNESS);
    }

    public void applyUpscalerSharpness(int percent) {
        AvelRuntimeManager.get().setSetting(AvelConfig.UPSCALER_SHARPNESS, percent);
    }

    public Component upscalerSharpnessLabel(int percent) {
        return markDefault(percentLabel(percent), percent == DEFAULT_UPSCALER_SHARPNESS);
    }

    public int loadShadowCadence() {
        int configured = AvelRuntimeManager.get().setting(AvelConfig.SHADOW_CADENCE);
        this.shadowCadence = Mth.clamp(configured, TIER_DEFAULT_STEP, MAX_SHADOW_CADENCE);
        return this.shadowCadence;
    }

    public void stageShadowCadence(int value) {
        this.shadowCadence = value;
    }

    public Component shadowCadenceLabel(int cadence) {
        if (cadence <= TIER_DEFAULT_STEP) {
            int tierCadence = AvelRuntimeManager.get().gpuTier().defaultShadowCadence();
            return Component.translatable("avel.video.auto", shadowCadenceFramesLabel(tierCadence));
        }
        return markDefault(shadowCadenceFramesLabel(cadence), cadence == DEFAULT_SHADOW_CADENCE);
    }

    public int loadShadowDistanceStep() {
        int configured = AvelRuntimeManager.get().setting(AvelConfig.SHADOW_DISTANCE);
        this.shadowDistanceStep = Mth.clamp(configured, TIER_DEFAULT_STEP, UNLIMITED_SHADOW_DISTANCE_STEP);
        return this.shadowDistanceStep;
    }

    public void stageShadowDistanceStep(int value) {
        this.shadowDistanceStep = value;
    }

    public Component shadowDistanceLabel(int step) {
        if (step <= TIER_DEFAULT_STEP) {
            int tierChunks = AvelRuntimeManager.get().gpuTier().defaultShadowRenderDistanceChunks();
            return Component.translatable("avel.video.auto", shadowDistanceChunksLabel(tierChunks));
        }
        return shadowDistanceChunksLabel(step);
    }

    public boolean loadAdaptiveFramePacingEnabled() {
        return AvelRuntimeManager.get().setting(AvelConfig.ADAPTIVE_FRAME_PACING);
    }

    public void applyAdaptiveFramePacingEnabled(boolean value) {
        AvelRuntimeManager.get().setSetting(AvelConfig.ADAPTIVE_FRAME_PACING, value);
    }

    public boolean loadSpreadEntityTicks() {
        return AvelRuntimeManager.get().setting(AvelConfig.SPREAD_ENTITY_TICKS);
    }

    public void applySpreadEntityTicks(boolean value) {
        AvelRuntimeManager.get().setSetting(AvelConfig.SPREAD_ENTITY_TICKS, value);
    }

    public boolean loadTextMeshCache() {
        return AvelRuntimeManager.get().setting(AvelConfig.TEXT_MESH_CACHE);
    }

    public void applyTextMeshCache(boolean value) {
        AvelRuntimeManager.get().setSetting(AvelConfig.TEXT_MESH_CACHE, value);
    }

    public boolean loadRenderScaleWithoutShaders() {
        return AvelRuntimeManager.get().setting(AvelConfig.RENDER_SCALE_WITHOUT_SHADERS);
    }

    public void applyRenderScaleWithoutShaders(boolean value) {
        AvelRuntimeManager.get().setSetting(AvelConfig.RENDER_SCALE_WITHOUT_SHADERS, value);
    }

    public boolean loadFramePacingWithoutShaders() {
        return AvelRuntimeManager.get().setting(AvelConfig.FRAME_PACING_WITHOUT_SHADERS);
    }

    public void applyFramePacingWithoutShaders(boolean value) {
        AvelRuntimeManager.get().setSetting(AvelConfig.FRAME_PACING_WITHOUT_SHADERS, value);
    }

    public boolean loadFarOpaqueLeaves() {
        return AvelRuntimeManager.get().setting(AvelConfig.FAR_OPAQUE_LEAVES);
    }

    public void applyFarOpaqueLeaves(boolean value) {
        AvelRuntimeManager.get().setSetting(AvelConfig.FAR_OPAQUE_LEAVES, value);
    }

    public int loadFarLeavesDistance() {
        return AvelRuntimeManager.get().setting(AvelConfig.FAR_LEAVES_DISTANCE);
    }

    public void applyFarLeavesDistance(int blocks) {
        AvelRuntimeManager.get().setSetting(AvelConfig.FAR_LEAVES_DISTANCE, blocks);
    }

    public Component farLeavesDistanceLabel(int blocks) {
        return markDefault(Component.translatable("avel.video.far_leaves.blocks", blocks), blocks == AvelConfig.DEFAULT_FAR_LEAVES_DISTANCE);
    }

    public boolean loadMenuThrottlingEnabled() {
        return AvelRuntimeManager.get().setting(AvelConfig.MENU_THROTTLING);
    }

    public void applyMenuThrottlingEnabled(boolean value) {
        AvelRuntimeManager.get().setSetting(AvelConfig.MENU_THROTTLING, value);
    }

    public boolean loadBackgroundThrottlingEnabled() {
        return AvelRuntimeManager.get().setting(AvelConfig.BACKGROUND_THROTTLING);
    }

    public void applyBackgroundThrottlingEnabled(boolean value) {
        AvelRuntimeManager.get().setSetting(AvelConfig.BACKGROUND_THROTTLING, value);
    }

    public boolean loadShowLoadingProgress() {
        return AvelRuntimeManager.get().setting(AvelConfig.SHOW_LOADING_PROGRESS);
    }

    public void applyShowLoadingProgress(boolean value) {
        AvelRuntimeManager.get().setSetting(AvelConfig.SHOW_LOADING_PROGRESS, value);
    }

    public int loadFramePacingTargetStep() {
        int targetFps = AvelRuntimeManager.get().setting(AvelConfig.FRAME_PACING_TARGET_FPS);
        if (targetFps == AvelConfig.BOOSTED_MONITOR_FRAME_PACING_TARGET) return BOOSTED_MONITOR_FRAME_PACING_STEP;
        if (targetFps == AvelConfig.MONITOR_FRAME_PACING_TARGET) return MONITOR_FRAME_PACING_STEP;
        return FIRST_FIXED_FRAME_PACING_STEP + (targetFps - AvelConfig.MIN_FRAME_PACING_TARGET_FPS) / FRAME_PACING_TARGET_FPS_PER_STEP;
    }

    public void applyFramePacingTargetStep(int step) {
        AvelRuntimeManager.get().setSetting(AvelConfig.FRAME_PACING_TARGET_FPS, stepToFramePacingTargetFps(step));
    }

    public Component framePacingTargetLabel(int step) {
        if (step <= BOOSTED_MONITOR_FRAME_PACING_STEP) {
            return markDefault(Component.translatable("avel.video.frame_pacing_target.monitor_boosted"), true);
        }
        if (step == MONITOR_FRAME_PACING_STEP) return Component.translatable("avel.video.frame_pacing_target.monitor");
        return fpsLabel(stepToFramePacingTargetFps(step));
    }

    public int loadMenuFps() {
        return AvelRuntimeManager.get().setting(AvelConfig.MENU_FPS);
    }

    public void applyMenuFps(int framesPerSecond) {
        AvelRuntimeManager.get().setSetting(AvelConfig.MENU_FPS, framesPerSecond);
    }

    public int loadBackgroundFps() {
        return AvelRuntimeManager.get().setting(AvelConfig.BACKGROUND_FPS);
    }

    public void applyBackgroundFps(int framesPerSecond) {
        AvelRuntimeManager.get().setSetting(AvelConfig.BACKGROUND_FPS, framesPerSecond);
    }

    public Component menuFpsLabel(int framesPerSecond) {
        return markDefault(fpsLabel(framesPerSecond), framesPerSecond == DEFAULT_MENU_FPS);
    }

    public Component backgroundFpsLabel(int framesPerSecond) {
        return markDefault(fpsLabel(framesPerSecond), framesPerSecond == DEFAULT_BACKGROUND_FPS);
    }

    public boolean hasDistantHorizons() {
        return AvelDistantHorizons.isPresent();
    }

    public boolean loadDistantHorizonsShadows() {
        return AvelRuntimeManager.get().setting(AvelConfig.DISTANT_HORIZONS_SHADOWS);
    }

    public void applyDistantHorizonsShadows(boolean value) {
        AvelRuntimeManager.get().setSetting(AvelConfig.DISTANT_HORIZONS_SHADOWS, value);
    }

    public boolean loadDistantHorizonsTranslucent() {
        return AvelRuntimeManager.get().setting(AvelConfig.DISTANT_HORIZONS_TRANSLUCENT);
    }

    public void applyDistantHorizonsTranslucent(boolean value) {
        AvelRuntimeManager.get().setSetting(AvelConfig.DISTANT_HORIZONS_TRANSLUCENT, value);
    }

    public boolean loadMenuFollowsCursor() {
        return AvelRuntimeManager.get().setting(AvelConfig.MENU_FOLLOWS_CURSOR);
    }

    public void applyMenuFollowsCursor(boolean value) {
        AvelRuntimeManager.get().setSetting(AvelConfig.MENU_FOLLOWS_CURSOR, value);
    }

    public boolean loadShadowReuse() {
        return AvelRuntimeManager.get().setting(AvelConfig.SHADOW_REUSE);
    }

    public void applyShadowReuse(boolean value) {
        AvelRuntimeManager.get().setSetting(AvelConfig.SHADOW_REUSE, value);
    }

    public int loadShadowReuseFrames() {
        return AvelRuntimeManager.get().setting(AvelConfig.SHADOW_REUSE_FRAMES);
    }

    public void applyShadowReuseFrames(int frames) {
        AvelRuntimeManager.get().setSetting(AvelConfig.SHADOW_REUSE_FRAMES, frames);
    }

    public Component shadowReuseFramesLabel(int frames) {
        return markDefault(Component.translatable("avel.video.shadow_reuse_frames.frames", frames), frames == DEFAULT_SHADOW_REUSE_FRAMES);
    }

    public int loadShadowBlockEntityDistance() {
        return AvelRuntimeManager.get().setting(AvelConfig.SHADOW_BLOCK_ENTITY_DISTANCE);
    }

    public void applyShadowBlockEntityDistance(int blocks) {
        AvelRuntimeManager.get().setSetting(AvelConfig.SHADOW_BLOCK_ENTITY_DISTANCE, blocks);
    }

    public Component shadowBlockEntityDistanceLabel(int blocks) {
        return markDefault(casterDistanceLabel(blocks), blocks == DEFAULT_SHADOW_BLOCK_ENTITY_DISTANCE);
    }

    public int loadShadowEntityDistance() {
        return AvelRuntimeManager.get().setting(AvelConfig.SHADOW_ENTITY_DISTANCE);
    }

    public void applyShadowEntityDistance(int blocks) {
        AvelRuntimeManager.get().setSetting(AvelConfig.SHADOW_ENTITY_DISTANCE, blocks);
    }

    public Component shadowEntityDistanceLabel(int blocks) {
        return markDefault(casterDistanceLabel(blocks), blocks == DEFAULT_SHADOW_ENTITY_DISTANCE);
    }

    public int loadShadowEntityCadence() {
        return AvelRuntimeManager.get().setting(AvelConfig.SHADOW_ENTITY_CADENCE);
    }

    public void applyShadowEntityCadence(int updates) {
        AvelRuntimeManager.get().setSetting(AvelConfig.SHADOW_ENTITY_CADENCE, updates);
    }

    public Component shadowEntityCadenceLabel(int updates) {
        Component label = updates <= MIN_SHADOW_ENTITY_CADENCE ? Component.translatable("avel.video.shadow_entity_cadence.every_update") : Component.translatable("avel.video.shadow_entity_cadence.updates", updates);
        return markDefault(label, updates == MIN_SHADOW_ENTITY_CADENCE);
    }

    public boolean loadFlashProtection() {
        return AvelRuntimeManager.get().setting(AvelConfig.FLASH_PROTECTION);
    }

    public void applyFlashProtection(boolean value) {
        AvelRuntimeManager.get().setSetting(AvelConfig.FLASH_PROTECTION, value);
    }

    public int loadBrightnessLimit() {
        return AvelRuntimeManager.get().setting(AvelConfig.BRIGHTNESS_LIMIT);
    }

    public void applyBrightnessLimit(int percent) {
        AvelRuntimeManager.get().setSetting(AvelConfig.BRIGHTNESS_LIMIT, percent);
    }

    public Component brightnessLimitLabel(int percent) {
        return percent >= MAX_BRIGHTNESS_LIMIT ? markDefault(Component.translatable("avel.video.brightness_limit.off"), true) : percentLabel(percent);
    }

    public boolean loadProfilerOverlayEnabled() {
        return AvelRuntimeManager.get().setting(AvelConfig.PROFILER_OVERLAY);
    }

    public void applyProfilerOverlayEnabled(boolean value) {
        AvelRuntimeManager.get().setSetting(AvelConfig.PROFILER_OVERLAY, value);
    }

    public int loadProfilerOverlayMode() {
        return AvelRuntimeManager.get().setting(AvelConfig.PROFILER_OVERLAY_MODE);
    }

    public void applyProfilerOverlayMode(int mode) {
        AvelRuntimeManager.get().setSetting(AvelConfig.PROFILER_OVERLAY_MODE, mode);
    }

    public Component profilerOverlayModeLabel(int mode) {
        return switch (mode) {
            case AvelConfig.FPS_PROFILER_OVERLAY -> Component.translatable("avel.video.profiler_overlay.fps");
            case AvelConfig.COMPACT_PROFILER_OVERLAY -> Component.translatable("avel.video.profiler_overlay.compact");
            default -> Component.translatable("avel.video.profiler_overlay.detailed");
        };
    }

    public boolean loadProfilerRecording() {
        return AvelRuntimeManager.get().profiler().isRecordingToFile();
    }

    public void applyProfilerRecording(boolean value) {
        AvelProfiler profiler = AvelRuntimeManager.get().profiler();
        if (value != profiler.isRecordingToFile()) profiler.toggleRecordingToFile();
    }

    public int loadProfile() {
        AvelPack loaded = AvelRuntimeManager.get().loadedPack();
        if (loaded != this.profilePack) this.readProfilesOf(loaded);
        else if (this.profilePackOptions != null) this.profilePackOptions.refreshLanguage();
        this.profileIndex = this.profilePackOptions == null ? CUSTOM_PROFILE_INDEX : this.loadedPackProfiles.indexOf(this.profilePackOptions.profile()) + 1;
        this.loadedProfileIndex = this.profileIndex;
        return this.profileIndex;
    }

    public void stageProfile(int index) {
        this.profileIndex = index;
    }

    public int profileCount() {
        return this.loadedPackProfiles.size();
    }

    public boolean isPackLoaded() {
        return AvelRuntimeManager.get().loadedPack() != null;
    }

    public Component profileLabel(int index) {
        if (this.profilePackOptions == null) return Component.translatable("avel.video.profile.no_pack");
        return this.profilePackOptions.profileName(this.profileAt(index));
    }

    private boolean isRenderScaleChanged() {
        return this.renderScaleStep != this.loadedRenderScaleStep;
    }

    private boolean isProfileChanged() {
        return this.profileIndex != this.loadedProfileIndex;
    }

    public void commit() {
        AvelRuntimeManager manager = AvelRuntimeManager.get();
        if (this.isStagedProfileApplicable(manager)) this.applyStagedProfile();
        boolean keepsAuto = this.isRenderScaleAuto && !this.isRenderScaleChanged();
        float renderScale = keepsAuto ? TIER_DEFAULT_RENDER_SCALE : renderScaleOfStep(this.renderScaleStep);
        manager.applyRendererSettings(manager.configuredPackName(), renderScale, this.renderScaleStep == ADAPTIVE_RENDER_SCALE_STEP, this.shadowCadence, shadowDistanceChunks(this.shadowDistanceStep));
        this.isRenderScaleAuto = keepsAuto;
        this.loadedRenderScaleStep = this.renderScaleStep;
    }

    private void readProfilesOf(AvelPack pack) {
        this.profilePack = pack;
        this.profilePackOptions = pack == null ? null : new AvelOptionsState(pack);
        this.loadedPackProfiles.clear();
        if (pack != null) this.loadedPackProfiles.addAll(pack.properties().profiles().keySet());
    }

    private String profileAt(int index) {
        boolean isNamedProfile = index > CUSTOM_PROFILE_INDEX && index <= this.loadedPackProfiles.size();
        return isNamedProfile ? this.loadedPackProfiles.get(index - 1) : null;
    }

    private boolean isStagedProfileApplicable(AvelRuntimeManager manager) {
        boolean wasProfileChanged = this.isProfileChanged();
        boolean isSamePackStillLoaded = this.profilePackOptions != null && this.profilePack == manager.loadedPack();
        return wasProfileChanged && isSamePackStillLoaded;
    }

    private void applyStagedProfile() {
        String profile = this.profileAt(this.profileIndex);
        if (profile == null) this.profilePackOptions.clearProfile();
        else this.profilePackOptions.selectProfile(profile);
        this.profilePackOptions.apply();
        this.loadedProfileIndex = this.profileIndex;
    }

    public static float renderScaleOfStep(int step) {
        int fixedStep = step == ADAPTIVE_RENDER_SCALE_STEP ? NATIVE_RENDER_SCALE_STEP : Mth.clamp(step, FIRST_RENDER_SCALE_STEP, NATIVE_RENDER_SCALE_STEP);
        return stepToRenderScalePercent(fixedStep) / PERCENT;
    }

    private static int renderScaleToStep(float renderScale) {
        return Math.round((renderScale - RENDER_SCALE_BEFORE_FIRST_STEP) / RENDER_SCALE_PER_STEP);
    }

    private static int stepToRenderScalePercent(int step) {
        return RENDER_SCALE_PERCENT_BEFORE_FIRST_STEP + step * RENDER_SCALE_PERCENT_PER_STEP;
    }

    private static String renderScalePreset(int percent) {
        return switch (percent) {
            case 50 -> "performance";
            case 58 -> "balanced";
            case 67 -> "quality";
            case 77 -> "ultra_quality";
            case 100 -> "native";
            default -> null;
        };
    }

    private static int stepToFramePacingTargetFps(int step) {
        if (step <= BOOSTED_MONITOR_FRAME_PACING_STEP) return AvelConfig.BOOSTED_MONITOR_FRAME_PACING_TARGET;
        if (step == MONITOR_FRAME_PACING_STEP) return AvelConfig.MONITOR_FRAME_PACING_TARGET;
        return AvelConfig.MIN_FRAME_PACING_TARGET_FPS + (step - FIRST_FIXED_FRAME_PACING_STEP) * FRAME_PACING_TARGET_FPS_PER_STEP;
    }

    private static Component markDefault(Component label, boolean isDefault) {
//#if MC >= 1.21.1
        return label;
//#else
        //$$ return isDefault ? Component.translatable("avel.video.default", label) : label;
//#endif
    }

    private static Component fpsLabel(int framesPerSecond) {
        return Component.translatable("avel.video.fps", framesPerSecond);
    }

    private static Component percentLabel(int percent) {
        return Component.translatable("avel.video.percent", percent);
    }

    private static Component shadowCadenceFramesLabel(int frames) {
        if (frames <= EVERY_FRAME) return Component.translatable("avel.video.shadow_cadence.every_frame");
        return Component.translatable("avel.video.shadow_cadence.frames", frames);
    }

    private static Component casterDistanceLabel(int blocks) {
        return blocks <= 0 ? Component.translatable("avel.video.shadow_block_entities.off") : Component.translatable("avel.video.shadow_block_entities.blocks", blocks);
    }

    private static int shadowDistanceChunks(int step) {
        return step >= UNLIMITED_SHADOW_DISTANCE_STEP ? AvelGpuTier.UNLIMITED : step;
    }

    private static Component shadowDistanceChunksLabel(int chunks) {
        if (chunks > MAX_SHADOW_DISTANCE_CHUNKS) return Component.translatable("avel.video.shadow_distance.unlimited");
        return Component.translatable("avel.video.shadow_distance.chunks", chunks);
    }
}
