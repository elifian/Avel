package dev.elifian.chaoslumen.common.gui.option;

import dev.elifian.chaoslumen.common.compat.distanthorizons.LumenDistantHorizons;
import dev.elifian.chaoslumen.common.config.LumenConfig;
import dev.elifian.chaoslumen.common.features.colorblindness.LumenColorCalibrationScreen;
import dev.elifian.chaoslumen.common.gui.screen.LumenModOverridesScreen;
import dev.elifian.chaoslumen.common.gui.screen.LumenOptionsScreen;
import dev.elifian.chaoslumen.common.gui.screen.LumenPackScreen;
import dev.elifian.chaoslumen.common.pack.LumenPack;
import dev.elifian.chaoslumen.common.profiler.LumenProfiler;
import dev.elifian.chaoslumen.common.runtime.LumenGpuTier;
import dev.elifian.chaoslumen.common.runtime.LumenRuntimeManager;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class LumenVideoSettings {
    public static final int RENDER_SCALE_STEPS = 51;
    public static final int FIRST_RENDER_SCALE_STEP = 1;
    public static final int MAX_SHADOW_CADENCE = 4;
    public static final int MAX_SHADOW_DISTANCE_CHUNKS = 32;
    public static final int UNLIMITED_SHADOW_DISTANCE_STEP = MAX_SHADOW_DISTANCE_CHUNKS + 1;
    public static final int BOOSTED_MONITOR_FRAME_PACING_STEP = 0;
    public static final int MONITOR_FRAME_PACING_STEP = 1;
    public static final int FRAME_PACING_TARGET_STEPS = 23;
    public static final int DEFAULT_SHADOW_CADENCE = LumenConfig.DEFAULT_SHADOW_CADENCE;
    public static final int DEFAULT_RENDER_SCALE_STEP = renderScaleToStep(LumenConfig.DEFAULT_RENDER_SCALE);
    public static final int MIN_UPSCALER_SHARPNESS = LumenConfig.MIN_UPSCALER_SHARPNESS;
    public static final int MAX_UPSCALER_SHARPNESS = LumenConfig.MAX_UPSCALER_SHARPNESS;
    public static final int DEFAULT_UPSCALER_SHARPNESS = LumenConfig.DEFAULT_UPSCALER_SHARPNESS;
    public static final int UPSCALER_SHARPNESS_STEP = 1;
    public static final int MIN_MENU_FPS = LumenConfig.MIN_MENU_FPS;
    public static final int MAX_MENU_FPS = LumenConfig.MAX_MENU_FPS;
    public static final int MIN_BACKGROUND_FPS = LumenConfig.MIN_BACKGROUND_FPS;
    public static final int MAX_BACKGROUND_FPS = LumenConfig.MAX_BACKGROUND_FPS;
    public static final int DEFAULT_MENU_FPS = LumenConfig.DEFAULT_MENU_FPS;
    public static final int DEFAULT_BACKGROUND_FPS = LumenConfig.DEFAULT_BACKGROUND_FPS;
    public static final int IDLE_FPS_STEP = 5;
    public static final int MIN_BRIGHTNESS_LIMIT = LumenConfig.MIN_BRIGHTNESS_LIMIT;
    public static final int MAX_BRIGHTNESS_LIMIT = LumenConfig.MAX_BRIGHTNESS_LIMIT;
    public static final int BRIGHTNESS_LIMIT_STEP = 5;
    public static final int MIN_SHADOW_REUSE_FRAMES = LumenConfig.MIN_SHADOW_REUSE_FRAMES;
    public static final int MAX_SHADOW_REUSE_FRAMES = LumenConfig.MAX_SHADOW_REUSE_FRAMES;
    public static final int DEFAULT_SHADOW_REUSE_FRAMES = LumenConfig.DEFAULT_SHADOW_REUSE_FRAMES;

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
    private static final LumenVideoSettings INSTANCE = new LumenVideoSettings();

    private final List<String> loadedPackProfiles = new ArrayList<>();
    private LumenPack profilePack;
    private LumenOptionsState profilePackOptions;

    private int renderScaleStep;
    private int loadedRenderScaleStep;
    private boolean isRenderScaleAuto;
    private int shadowCadence;
    private int shadowDistanceStep;
    private int profileIndex;
    private int loadedProfileIndex;

    private LumenVideoSettings() {
    }

    public static LumenVideoSettings get() {
        return INSTANCE;
    }

    public static void openPackPicker(Screen parent, Runnable onReturn) {
        Minecraft.getInstance().setScreen(new LumenPackScreen(parent, onReturn));
    }

    public static void openPackSettings(Screen parent) {
        Minecraft.getInstance().setScreen(new LumenOptionsScreen(parent));
    }

    public static void openModOverrides(Screen parent) {
        Minecraft.getInstance().setScreen(new LumenModOverridesScreen(parent));
    }

    public static void openColorCalibration(Screen parent) {
        Minecraft.getInstance().setScreen(new LumenColorCalibrationScreen(parent));
    }

    public boolean areShadersEnabled() {
        return LumenRuntimeManager.get().setting(LumenConfig.SHADERS_ENABLED);
    }

    public void toggleShaders() {
        LumenRuntimeManager.get().applyShadersEnabled(!areShadersEnabled());
    }

    public int loadRenderScaleStep() {
        float configured = LumenRuntimeManager.get().setting(LumenConfig.RENDER_SCALE);
        this.isRenderScaleAuto = configured <= TIER_DEFAULT_RENDER_SCALE;
        float scale = this.isRenderScaleAuto ? LumenRuntimeManager.get().gpuTier().defaultRenderScale() : configured;
        this.renderScaleStep = Math.max(FIRST_RENDER_SCALE_STEP,
                Math.min(RENDER_SCALE_STEPS, renderScaleToStep(scale)));
        this.loadedRenderScaleStep = this.renderScaleStep;
        return this.renderScaleStep;
    }

    public void stageRenderScaleStep(int value) {
        this.renderScaleStep = value;
    }

    public Component renderScaleLabel(int step) {
        int clampedStep = Math.max(FIRST_RENDER_SCALE_STEP, step);
        int percent = stepToRenderScalePercent(clampedStep);
        String preset = renderScalePreset(percent);
        Component label = preset == null ? percentLabel(percent) : Component.translatable(
                "chaoslumen.video.render_scale.preset", percentLabel(percent),
                Component.translatable("chaoslumen.video.render_scale.preset." + preset));
        return markDefault(label, clampedStep == DEFAULT_RENDER_SCALE_STEP);
    }

    public int loadUpscalerSharpness() {
        return LumenRuntimeManager.get().setting(LumenConfig.UPSCALER_SHARPNESS);
    }

    public void applyUpscalerSharpness(int percent) {
        LumenRuntimeManager.get().setSetting(LumenConfig.UPSCALER_SHARPNESS, percent);
    }

    public Component upscalerSharpnessLabel(int percent) {
        return markDefault(percentLabel(percent), percent == DEFAULT_UPSCALER_SHARPNESS);
    }

    public int loadShadowCadence() {
        int configured = LumenRuntimeManager.get().setting(LumenConfig.SHADOW_CADENCE);
        this.shadowCadence = Math.max(TIER_DEFAULT_STEP, Math.min(MAX_SHADOW_CADENCE, configured));
        return this.shadowCadence;
    }

    public void stageShadowCadence(int value) {
        this.shadowCadence = value;
    }

    public Component shadowCadenceLabel(int cadence) {
        if (cadence <= TIER_DEFAULT_STEP) {
            int tierCadence = LumenRuntimeManager.get().gpuTier().defaultShadowCadence();
            return Component.translatable("chaoslumen.video.auto", shadowCadenceFramesLabel(tierCadence));
        }
        return markDefault(shadowCadenceFramesLabel(cadence), cadence == DEFAULT_SHADOW_CADENCE);
    }

    public int loadShadowDistanceStep() {
        int configured = LumenRuntimeManager.get().setting(LumenConfig.SHADOW_DISTANCE);
        this.shadowDistanceStep = Math.max(TIER_DEFAULT_STEP, Math.min(UNLIMITED_SHADOW_DISTANCE_STEP, configured));
        return this.shadowDistanceStep;
    }

    public void stageShadowDistanceStep(int value) {
        this.shadowDistanceStep = value;
    }

    public Component shadowDistanceLabel(int step) {
        if (step <= TIER_DEFAULT_STEP) {
            int tierChunks = LumenRuntimeManager.get().gpuTier().defaultShadowRenderDistanceChunks();
            return Component.translatable("chaoslumen.video.auto", shadowDistanceChunksLabel(tierChunks));
        }
        return shadowDistanceChunksLabel(step);
    }

    public boolean loadAdaptiveFramePacingEnabled() {
        return LumenRuntimeManager.get().setting(LumenConfig.ADAPTIVE_FRAME_PACING);
    }

    public void applyAdaptiveFramePacingEnabled(boolean value) {
        LumenRuntimeManager.get().setSetting(LumenConfig.ADAPTIVE_FRAME_PACING, value);
    }

    public boolean loadMenuThrottlingEnabled() {
        return LumenRuntimeManager.get().setting(LumenConfig.MENU_THROTTLING);
    }

    public void applyMenuThrottlingEnabled(boolean value) {
        LumenRuntimeManager.get().setSetting(LumenConfig.MENU_THROTTLING, value);
    }

    public boolean loadBackgroundThrottlingEnabled() {
        return LumenRuntimeManager.get().setting(LumenConfig.BACKGROUND_THROTTLING);
    }

    public void applyBackgroundThrottlingEnabled(boolean value) {
        LumenRuntimeManager.get().setSetting(LumenConfig.BACKGROUND_THROTTLING, value);
    }

    public boolean loadShowLoadingProgress() {
        return LumenRuntimeManager.get().setting(LumenConfig.SHOW_LOADING_PROGRESS);
    }

    public void applyShowLoadingProgress(boolean value) {
        LumenRuntimeManager.get().setSetting(LumenConfig.SHOW_LOADING_PROGRESS, value);
    }

    public int loadFramePacingTargetStep() {
        int targetFps = LumenRuntimeManager.get().setting(LumenConfig.FRAME_PACING_TARGET_FPS);
        if (targetFps == LumenConfig.BOOSTED_MONITOR_FRAME_PACING_TARGET) {
            return BOOSTED_MONITOR_FRAME_PACING_STEP;
        }
        if (targetFps == LumenConfig.MONITOR_FRAME_PACING_TARGET) {
            return MONITOR_FRAME_PACING_STEP;
        }
        return FIRST_FIXED_FRAME_PACING_STEP
                + (targetFps - LumenConfig.MIN_FRAME_PACING_TARGET_FPS) / FRAME_PACING_TARGET_FPS_PER_STEP;
    }

    public void applyFramePacingTargetStep(int step) {
        LumenRuntimeManager.get().setSetting(LumenConfig.FRAME_PACING_TARGET_FPS, stepToFramePacingTargetFps(step));
    }

    public Component framePacingTargetLabel(int step) {
        if (step <= BOOSTED_MONITOR_FRAME_PACING_STEP) {
            return markDefault(Component.translatable("chaoslumen.video.frame_pacing_target.monitor_boosted"), true);
        }
        if (step == MONITOR_FRAME_PACING_STEP) {
            return Component.translatable("chaoslumen.video.frame_pacing_target.monitor");
        }
        return fpsLabel(stepToFramePacingTargetFps(step));
    }

    public int loadMenuFps() {
        return LumenRuntimeManager.get().setting(LumenConfig.MENU_FPS);
    }

    public void applyMenuFps(int framesPerSecond) {
        LumenRuntimeManager.get().setSetting(LumenConfig.MENU_FPS, framesPerSecond);
    }

    public int loadBackgroundFps() {
        return LumenRuntimeManager.get().setting(LumenConfig.BACKGROUND_FPS);
    }

    public void applyBackgroundFps(int framesPerSecond) {
        LumenRuntimeManager.get().setSetting(LumenConfig.BACKGROUND_FPS, framesPerSecond);
    }

    public Component menuFpsLabel(int framesPerSecond) {
        return markDefault(fpsLabel(framesPerSecond), framesPerSecond == DEFAULT_MENU_FPS);
    }

    public Component backgroundFpsLabel(int framesPerSecond) {
        return markDefault(fpsLabel(framesPerSecond), framesPerSecond == DEFAULT_BACKGROUND_FPS);
    }

    public boolean hasDistantHorizons() {
        return LumenDistantHorizons.isPresent();
    }

    public boolean loadDistantHorizonsShadows() {
        return LumenRuntimeManager.get().setting(LumenConfig.DISTANT_HORIZONS_SHADOWS);
    }

    public void applyDistantHorizonsShadows(boolean value) {
        LumenRuntimeManager.get().setSetting(LumenConfig.DISTANT_HORIZONS_SHADOWS, value);
    }

    public boolean loadDistantHorizonsTranslucent() {
        return LumenRuntimeManager.get().setting(LumenConfig.DISTANT_HORIZONS_TRANSLUCENT);
    }

    public void applyDistantHorizonsTranslucent(boolean value) {
        LumenRuntimeManager.get().setSetting(LumenConfig.DISTANT_HORIZONS_TRANSLUCENT, value);
    }

    public boolean loadMenuFollowsCursor() {
        return LumenRuntimeManager.get().setting(LumenConfig.MENU_FOLLOWS_CURSOR);
    }

    public void applyMenuFollowsCursor(boolean value) {
        LumenRuntimeManager.get().setSetting(LumenConfig.MENU_FOLLOWS_CURSOR, value);
    }

    public boolean loadShadowReuse() {
        return LumenRuntimeManager.get().setting(LumenConfig.SHADOW_REUSE);
    }

    public void applyShadowReuse(boolean value) {
        LumenRuntimeManager.get().setSetting(LumenConfig.SHADOW_REUSE, value);
    }

    public int loadShadowReuseFrames() {
        return LumenRuntimeManager.get().setting(LumenConfig.SHADOW_REUSE_FRAMES);
    }

    public void applyShadowReuseFrames(int frames) {
        LumenRuntimeManager.get().setSetting(LumenConfig.SHADOW_REUSE_FRAMES, frames);
    }

    public Component shadowReuseFramesLabel(int frames) {
        return markDefault(Component.translatable("chaoslumen.video.shadow_reuse_frames.frames", frames),
                frames == DEFAULT_SHADOW_REUSE_FRAMES);
    }

    public boolean loadFlashProtection() {
        return LumenRuntimeManager.get().setting(LumenConfig.FLASH_PROTECTION);
    }

    public void applyFlashProtection(boolean value) {
        LumenRuntimeManager.get().setSetting(LumenConfig.FLASH_PROTECTION, value);
    }

    public int loadBrightnessLimit() {
        return LumenRuntimeManager.get().setting(LumenConfig.BRIGHTNESS_LIMIT);
    }

    public void applyBrightnessLimit(int percent) {
        LumenRuntimeManager.get().setSetting(LumenConfig.BRIGHTNESS_LIMIT, percent);
    }

    public Component brightnessLimitLabel(int percent) {
        return percent >= MAX_BRIGHTNESS_LIMIT
                ? markDefault(Component.translatable("chaoslumen.video.brightness_limit.off"), true)
                : percentLabel(percent);
    }

    public boolean loadProfilerOverlayEnabled() {
        return LumenRuntimeManager.get().setting(LumenConfig.PROFILER_OVERLAY);
    }

    public void applyProfilerOverlayEnabled(boolean value) {
        LumenRuntimeManager.get().setSetting(LumenConfig.PROFILER_OVERLAY, value);
    }

    public boolean loadProfilerRecording() {
        return LumenRuntimeManager.get().profiler().isRecordingToFile();
    }

    public void applyProfilerRecording(boolean value) {
        LumenProfiler profiler = LumenRuntimeManager.get().profiler();
        if (value != profiler.isRecordingToFile()) {
            profiler.toggleRecordingToFile();
        }
    }

    public int loadProfile() {
        LumenPack loaded = LumenRuntimeManager.get().loadedPack();
        if (loaded != this.profilePack) {
            this.readProfilesOf(loaded);
        } else if (this.profilePackOptions != null) {
            this.profilePackOptions.refreshLanguage();
        }
        this.profileIndex = this.profilePackOptions == null ? CUSTOM_PROFILE_INDEX
                : this.loadedPackProfiles.indexOf(this.profilePackOptions.profile()) + 1;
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
        return LumenRuntimeManager.get().loadedPack() != null;
    }

    public Component profileLabel(int index) {
        if (this.profilePackOptions == null) {
            return Component.translatable("chaoslumen.video.profile.no_pack");
        }
        return this.profilePackOptions.profileName(this.profileAt(index));
    }

    public void commit() {
        LumenRuntimeManager manager = LumenRuntimeManager.get();
        if (this.isStagedProfileApplicable(manager)) {
            this.applyStagedProfile();
        }
        boolean keepsAuto = this.isRenderScaleAuto && this.renderScaleStep == this.loadedRenderScaleStep;
        float renderScale = keepsAuto ? TIER_DEFAULT_RENDER_SCALE : renderScaleOfStep(this.renderScaleStep);
        manager.applyRendererSettings(manager.configuredPackName(), renderScale, this.shadowCadence,
                shadowDistanceChunks(this.shadowDistanceStep));
    }

    private void readProfilesOf(LumenPack pack) {
        this.profilePack = pack;
        this.profilePackOptions = pack == null ? null : new LumenOptionsState(pack);
        this.loadedPackProfiles.clear();
        if (pack != null) {
            this.loadedPackProfiles.addAll(pack.properties().profiles().keySet());
        }
    }

    private String profileAt(int index) {
        boolean isNamedProfile = index > CUSTOM_PROFILE_INDEX && index <= this.loadedPackProfiles.size();
        return isNamedProfile ? this.loadedPackProfiles.get(index - 1) : null;
    }

    private boolean isStagedProfileApplicable(LumenRuntimeManager manager) {
        boolean wasProfileChanged = this.profileIndex != this.loadedProfileIndex;
        boolean isSamePackStillLoaded = this.profilePackOptions != null && this.profilePack == manager.loadedPack();
        return wasProfileChanged && isSamePackStillLoaded;
    }

    private void applyStagedProfile() {
        String profile = this.profileAt(this.profileIndex);
        if (profile == null) {
            this.profilePackOptions.clearProfile();
        } else {
            this.profilePackOptions.selectProfile(profile);
        }
        this.profilePackOptions.apply();
        this.loadedProfileIndex = this.profileIndex;
    }

    public static float renderScaleOfStep(int step) {
        return stepToRenderScalePercent(Math.max(FIRST_RENDER_SCALE_STEP, Math.min(RENDER_SCALE_STEPS, step)))
                / PERCENT;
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
        if (step <= BOOSTED_MONITOR_FRAME_PACING_STEP) {
            return LumenConfig.BOOSTED_MONITOR_FRAME_PACING_TARGET;
        }
        if (step == MONITOR_FRAME_PACING_STEP) {
            return LumenConfig.MONITOR_FRAME_PACING_TARGET;
        }
        return LumenConfig.MIN_FRAME_PACING_TARGET_FPS
                + (step - FIRST_FIXED_FRAME_PACING_STEP) * FRAME_PACING_TARGET_FPS_PER_STEP;
    }

    private static Component markDefault(Component label, boolean isDefault) {
//#if MC >= 1.21.1
        return label;
//#else
        //$$ return isDefault ? Component.translatable("chaoslumen.video.default", label) : label;
//#endif
    }

    private static Component fpsLabel(int framesPerSecond) {
        return Component.translatable("chaoslumen.video.fps", framesPerSecond);
    }

    private static Component percentLabel(int percent) {
        return Component.translatable("chaoslumen.video.percent", percent);
    }

    private static Component shadowCadenceFramesLabel(int frames) {
        if (frames <= EVERY_FRAME) {
            return Component.translatable("chaoslumen.video.shadow_cadence.every_frame");
        }
        return Component.translatable("chaoslumen.video.shadow_cadence.frames", frames);
    }

    private static int shadowDistanceChunks(int step) {
        return step >= UNLIMITED_SHADOW_DISTANCE_STEP ? LumenGpuTier.UNLIMITED : step;
    }

    private static Component shadowDistanceChunksLabel(int chunks) {
        if (chunks > MAX_SHADOW_DISTANCE_CHUNKS) {
            return Component.translatable("chaoslumen.video.shadow_distance.unlimited");
        }
        return Component.translatable("chaoslumen.video.shadow_distance.chunks", chunks);
    }
}
