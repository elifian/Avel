//#if MC >= 1.21.1
package dev.elifian.chaoslumen.common.compat.sodium.config;

import dev.elifian.chaoslumen.common.ChaosLumen;
import dev.elifian.chaoslumen.common.gui.option.LumenVideoSettings;
import java.util.function.Consumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import net.caffeinemc.mods.sodium.api.config.ConfigEntryPoint;
import net.caffeinemc.mods.sodium.api.config.ConfigEntryPointForge;
import net.caffeinemc.mods.sodium.api.config.ConfigState;
import net.caffeinemc.mods.sodium.api.config.StorageEventHandler;
import net.caffeinemc.mods.sodium.api.config.option.OptionImpact;
import net.caffeinemc.mods.sodium.api.config.option.SteppedValidator;
import net.caffeinemc.mods.sodium.api.config.structure.BooleanOptionBuilder;
import net.caffeinemc.mods.sodium.api.config.structure.ConfigBuilder;
import net.caffeinemc.mods.sodium.api.config.structure.ExternalButtonOptionBuilder;
import net.caffeinemc.mods.sodium.api.config.structure.IntegerOptionBuilder;
import net.caffeinemc.mods.sodium.api.config.structure.ModOptionsBuilder;
import net.caffeinemc.mods.sodium.api.config.structure.OptionGroupBuilder;
import net.caffeinemc.mods.sodium.api.config.structure.OptionPageBuilder;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

@ConfigEntryPointForge(ChaosLumen.MOD_ID)
public final class LumenSodiumConfigEntryPoint implements ConfigEntryPoint {
    public static final Consumer<Screen> OPEN_PACK_PICKER = parent -> LumenVideoSettings.openPackPicker(parent,
            LumenSodiumConfigEntryPoint::doNothingOnReturn);

    public static final ResourceLocation ICON = ChaosLumen.id("icon/38.png");
    public static final ResourceLocation HEADER_ICON = ChaosLumen.id("icon/20.png");
    public static final ResourceLocation RENDER_SCALE_ID = ChaosLumen.id("render_scale");
    public static final ResourceLocation UPSCALER_SHARPNESS_ID = ChaosLumen.id("upscaler_sharpness");

    private static final String MOD_NAME = "ChaosLumen";
    private static final int SLIDER_MIN = 0;
    private static final int SLIDER_STEP = 1;
    private static final int MIN_PROFILE_SLIDER_MAX = 1;
    private static final int FIRST_PROFILE = 0;
    private static final int TIER_DEFAULT_STEP = 0;
    private static final ResourceLocation ADAPTIVE_FRAME_PACING_ID = ChaosLumen.id("adaptive_frame_pacing");
    private static final ResourceLocation IDLE_THROTTLING_ID = ChaosLumen.id("idle_throttling");

    @Override
    public void registerConfigLate(ConfigBuilder builder) {
        new PageBuilder(builder, LumenVideoSettings.get()).register();
    }

    private static void doNothingOnReturn() {
    }

    private static Component text(String key) {
        return Component.translatable("chaoslumen.video." + key);
    }

    private static Component pageTitle(String key) {
        return Component.translatable("chaoslumen.video.page." + key);
    }

    private static Component tooltip(String key) {
        return Component.translatable("chaoslumen.video." + key + ".tooltip");
    }

    private static final class PageBuilder {
        private final ConfigBuilder builder;
        private final LumenVideoSettings settings;
        private final StorageEventHandler commitSettingsOnce;

        PageBuilder(ConfigBuilder builder, LumenVideoSettings settings) {
            this.builder = builder;
            this.settings = settings;
            this.commitSettingsOnce = settings::commit;
        }

        void register() {
            ModOptionsBuilder mod = this.builder.registerOwnModOptions()
                    .setName(MOD_NAME)
                    .setNonTintedIcon(ICON)
                    .addPage(createShadersPage())
                    .addPage(createRenderingPage());
            if (this.settings.hasDistantHorizons()) {
                mod.addPage(createDistantHorizonsPage());
            }
            mod.addPage(createToolsPage());
        }

        private OptionPageBuilder createShadersPage() {
            OptionGroupBuilder shaderPack = this.builder.createOptionGroup()
                    .addOption(shadersToggle())
                    .addOption(packPickerButton())
                    .addOption(profileSlider())
                    .addOption(packSettingsButton())
                    .addOption(showLoadingProgressToggle());
            OptionGroupBuilder modOverrides = this.builder.createOptionGroup()
                    .addOption(modOverridesButton());
            return page("shaders", shaderPack, modOverrides);
        }

        private OptionPageBuilder createRenderingPage() {
            OptionGroupBuilder rendering = this.builder.createOptionGroup()
                    .addOption(renderScaleSlider())
                    .addOption(upscalerSharpnessSlider())
                    .addOption(shadowCadenceSlider())
                    .addOption(shadowDistanceSlider());
            OptionGroupBuilder framePacing = this.builder.createOptionGroup()
                    .addOption(adaptiveFramePacingToggle())
                    .addOption(framePacingTargetSlider())
                    .addOption(idleThrottlingToggle())
                    .addOption(menuFpsSlider())
                    .addOption(backgroundFpsSlider());
            return page("rendering", rendering, framePacing);
        }

        private OptionPageBuilder createDistantHorizonsPage() {
            OptionGroupBuilder distantHorizons = this.builder.createOptionGroup()
                    .addOption(toggle("distant_horizons_shadows", this.settings::applyDistantHorizonsShadows,
                            this.settings::loadDistantHorizonsShadows))
                    .addOption(toggle("distant_horizons_translucent", this.settings::applyDistantHorizonsTranslucent,
                            this.settings::loadDistantHorizonsTranslucent));
            return page("distant_horizons", distantHorizons);
        }

        private BooleanOptionBuilder toggle(String key, Consumer<Boolean> apply, Supplier<Boolean> load) {
            return this.builder.createBooleanOption(ChaosLumen.id(key))
                    .setName(text(key))
                    .setTooltip(tooltip(key))
                    .setDefaultValue(true)
                    .setBinding(apply, load)
                    .setStorageHandler(this.commitSettingsOnce)
                    .setImpact(OptionImpact.HIGH);
        }

        private OptionPageBuilder createToolsPage() {
            OptionGroupBuilder profiler = this.builder.createOptionGroup()
                    .addOption(profilerOverlayToggle())
                    .addOption(profilerRecordingToggle());
            return page("tools", profiler);
        }

        private OptionPageBuilder page(String key, OptionGroupBuilder... groups) {
            OptionPageBuilder page = this.builder.createOptionPage().setName(pageTitle(key));
            for (OptionGroupBuilder group : groups) {
                page.addOptionGroup(group);
            }
            return page;
        }

        private BooleanOptionBuilder shadersToggle() {
            return this.builder.createBooleanOption(ChaosLumen.id("shaders"))
                    .setName(text("shaders"))
                    .setTooltip(tooltip("shaders"))
                    .setDefaultValue(true)
                    .setBinding(this.settings::stageShadersEnabled, this.settings::loadShadersEnabled)
                    .setStorageHandler(this.commitSettingsOnce)
                    .setImpact(OptionImpact.HIGH);
        }

        private ExternalButtonOptionBuilder packPickerButton() {
            return screenButton("pack")
                    .setScreenConsumer(OPEN_PACK_PICKER);
        }

        private IntegerOptionBuilder profileSlider() {
            return this.builder.createIntegerOption(ChaosLumen.id("profile"))
                    .setName(text("profile"))
                    .setTooltip(tooltip("profile"))
                    .setEnabledProvider(state -> this.settings.profileCount() > 0, ConfigState.UPDATE_ON_REBUILD)
                    .setDefaultValue(FIRST_PROFILE)
                    .setValidator(new ProfileCountRange(this.settings::profileCount))
                    .setValueFormatter(this.settings::profileLabel)
                    .setBinding(this.settings::stageProfile, this.settings::loadProfile)
                    .setStorageHandler(this.commitSettingsOnce)
                    .setImpact(OptionImpact.VARIES);
        }

        private ExternalButtonOptionBuilder packSettingsButton() {
            return screenButton("pack_settings")
                    .setEnabledProvider(state -> this.settings.isPackLoaded(), ConfigState.UPDATE_ON_REBUILD)
                    .setScreenConsumer(LumenVideoSettings::openPackSettings);
        }

        private ExternalButtonOptionBuilder modOverridesButton() {
            return screenButton("mod_overrides")
                    .setScreenConsumer(LumenVideoSettings::openModOverrides);
        }

        private IntegerOptionBuilder renderScaleSlider() {
            return this.builder.createIntegerOption(RENDER_SCALE_ID)
                    .setName(text("render_scale"))
                    .setTooltip(tooltip("render_scale"))
                    .setDefaultValue(LumenVideoSettings.DEFAULT_RENDER_SCALE_STEP)
                    .setRange(LumenVideoSettings.FIRST_RENDER_SCALE_STEP, LumenVideoSettings.RENDER_SCALE_STEPS, SLIDER_STEP)
                    .setValueFormatter(this.settings::renderScaleLabel)
                    .setBinding(this.settings::stageRenderScaleStep, this.settings::loadRenderScaleStep)
                    .setStorageHandler(this.commitSettingsOnce)
                    .setImpact(OptionImpact.HIGH);
        }

        private IntegerOptionBuilder upscalerSharpnessSlider() {
            return this.builder.createIntegerOption(UPSCALER_SHARPNESS_ID)
                    .setName(text("upscaler_sharpness"))
                    .setTooltip(tooltip("upscaler_sharpness"))
                    .setDefaultValue(LumenVideoSettings.DEFAULT_UPSCALER_SHARPNESS)
                    .setRange(LumenVideoSettings.MIN_UPSCALER_SHARPNESS, LumenVideoSettings.MAX_UPSCALER_SHARPNESS,
                            LumenVideoSettings.UPSCALER_SHARPNESS_STEP)
                    .setValueFormatter(this.settings::upscalerSharpnessLabel)
                    .setBinding(this.settings::applyUpscalerSharpness, this.settings::loadUpscalerSharpness)
                    .setStorageHandler(this.commitSettingsOnce)
                    .setImpact(OptionImpact.LOW);
        }

        private IntegerOptionBuilder shadowCadenceSlider() {
            return this.builder.createIntegerOption(ChaosLumen.id("shadow_cadence"))
                    .setName(text("shadow_cadence"))
                    .setTooltip(tooltip("shadow_cadence"))
                    .setDefaultValue(LumenVideoSettings.DEFAULT_SHADOW_CADENCE)
                    .setRange(SLIDER_MIN, LumenVideoSettings.MAX_SHADOW_CADENCE, SLIDER_STEP)
                    .setValueFormatter(this.settings::shadowCadenceLabel)
                    .setBinding(this.settings::stageShadowCadence, this.settings::loadShadowCadence)
                    .setStorageHandler(this.commitSettingsOnce)
                    .setImpact(OptionImpact.MEDIUM);
        }

        private IntegerOptionBuilder shadowDistanceSlider() {
            return this.builder.createIntegerOption(ChaosLumen.id("shadow_distance"))
                    .setName(text("shadow_distance"))
                    .setTooltip(tooltip("shadow_distance"))
                    .setDefaultValue(TIER_DEFAULT_STEP)
                    .setRange(SLIDER_MIN, LumenVideoSettings.UNLIMITED_SHADOW_DISTANCE_STEP, SLIDER_STEP)
                    .setValueFormatter(this.settings::shadowDistanceLabel)
                    .setBinding(this.settings::stageShadowDistanceStep, this.settings::loadShadowDistanceStep)
                    .setStorageHandler(this.commitSettingsOnce)
                    .setImpact(OptionImpact.HIGH);
        }

        private BooleanOptionBuilder adaptiveFramePacingToggle() {
            return this.builder.createBooleanOption(ADAPTIVE_FRAME_PACING_ID)
                    .setName(text("adaptive_frame_pacing"))
                    .setTooltip(tooltip("adaptive_frame_pacing"))
                    .setDefaultValue(true)
                    .setBinding(this.settings::applyAdaptiveFramePacingEnabled,
                            this.settings::loadAdaptiveFramePacingEnabled)
                    .setStorageHandler(this.commitSettingsOnce)
                    .setImpact(OptionImpact.LOW);
        }

        private BooleanOptionBuilder showLoadingProgressToggle() {
            return this.builder.createBooleanOption(ChaosLumen.id("show_loading_progress"))
                    .setName(text("show_loading_progress"))
                    .setTooltip(tooltip("show_loading_progress"))
                    .setDefaultValue(true)
                    .setBinding(this.settings::applyShowLoadingProgress, this.settings::loadShowLoadingProgress)
                    .setStorageHandler(this.commitSettingsOnce)
                    .setImpact(OptionImpact.LOW);
        }

        private BooleanOptionBuilder idleThrottlingToggle() {
            return this.builder.createBooleanOption(IDLE_THROTTLING_ID)
                    .setName(text("idle_throttling"))
                    .setTooltip(tooltip("idle_throttling"))
                    .setDefaultValue(true)
                    .setBinding(this.settings::applyIdleThrottlingEnabled, this.settings::loadIdleThrottlingEnabled)
                    .setStorageHandler(this.commitSettingsOnce)
                    .setImpact(OptionImpact.LOW);
        }

        private IntegerOptionBuilder framePacingTargetSlider() {
            return this.builder.createIntegerOption(ChaosLumen.id("frame_pacing_target"))
                    .setName(text("frame_pacing_target"))
                    .setTooltip(tooltip("frame_pacing_target"))
                    .setEnabledProvider(state -> state.readBooleanOption(ADAPTIVE_FRAME_PACING_ID),
                            ADAPTIVE_FRAME_PACING_ID)
                    .setDefaultValue(LumenVideoSettings.BOOSTED_MONITOR_FRAME_PACING_STEP)
                    .setRange(LumenVideoSettings.BOOSTED_MONITOR_FRAME_PACING_STEP,
                            LumenVideoSettings.FRAME_PACING_TARGET_STEPS, SLIDER_STEP)
                    .setValueFormatter(this.settings::framePacingTargetLabel)
                    .setBinding(this.settings::applyFramePacingTargetStep, this.settings::loadFramePacingTargetStep)
                    .setStorageHandler(this.commitSettingsOnce)
                    .setImpact(OptionImpact.LOW);
        }

        private IntegerOptionBuilder menuFpsSlider() {
            return idleFpsSlider("menu_fps")
                    .setDefaultValue(LumenVideoSettings.DEFAULT_MENU_FPS)
                    .setRange(LumenVideoSettings.MIN_MENU_FPS, LumenVideoSettings.MAX_MENU_FPS,
                            LumenVideoSettings.IDLE_FPS_STEP)
                    .setBinding(this.settings::applyMenuFps, this.settings::loadMenuFps);
        }

        private IntegerOptionBuilder backgroundFpsSlider() {
            return idleFpsSlider("background_fps")
                    .setDefaultValue(LumenVideoSettings.DEFAULT_BACKGROUND_FPS)
                    .setRange(LumenVideoSettings.MIN_BACKGROUND_FPS, LumenVideoSettings.MAX_BACKGROUND_FPS,
                            LumenVideoSettings.IDLE_FPS_STEP)
                    .setBinding(this.settings::applyBackgroundFps, this.settings::loadBackgroundFps);
        }

        private IntegerOptionBuilder idleFpsSlider(String key) {
            return this.builder.createIntegerOption(ChaosLumen.id(key))
                    .setName(text(key))
                    .setTooltip(tooltip(key))
                    .setEnabledProvider(state -> state.readBooleanOption(IDLE_THROTTLING_ID), IDLE_THROTTLING_ID)
                    .setValueFormatter(this.settings::fpsLabel)
                    .setStorageHandler(this.commitSettingsOnce)
                    .setImpact(OptionImpact.LOW);
        }

        private BooleanOptionBuilder profilerOverlayToggle() {
            return this.builder.createBooleanOption(ChaosLumen.id("profiler_overlay"))
                    .setName(text("profiler_overlay"))
                    .setTooltip(tooltip("profiler_overlay"))
                    .setDefaultValue(false)
                    .setBinding(this.settings::applyProfilerOverlayEnabled, this.settings::loadProfilerOverlayEnabled)
                    .setStorageHandler(this.commitSettingsOnce)
                    .setImpact(OptionImpact.LOW);
        }

        private BooleanOptionBuilder profilerRecordingToggle() {
            return this.builder.createBooleanOption(ChaosLumen.id("profiler_recording"))
                    .setName(text("profiler_recording"))
                    .setTooltip(tooltip("profiler_recording"))
                    .setDefaultValue(false)
                    .setBinding(this.settings::applyProfilerRecording, this.settings::loadProfilerRecording)
                    .setStorageHandler(this.commitSettingsOnce)
                    .setImpact(OptionImpact.LOW);
        }

        private ExternalButtonOptionBuilder screenButton(String key) {
            return this.builder.createExternalButtonOption(ChaosLumen.id(key))
                    .setName(text(key))
                    .setTooltip(tooltip(key));
        }
    }

    private record ProfileCountRange(IntSupplier profileCount) implements SteppedValidator {
        @Override
        public int min() {
            return SLIDER_MIN;
        }

        @Override
        public int max() {
            return Math.max(MIN_PROFILE_SLIDER_MAX, this.profileCount.getAsInt());
        }

        @Override
        public int step() {
            return SLIDER_STEP;
        }
    }
}
//#endif
