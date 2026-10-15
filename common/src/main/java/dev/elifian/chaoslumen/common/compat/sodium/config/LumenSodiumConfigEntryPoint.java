//#if MC >= 1.21.1
package dev.elifian.chaoslumen.common.compat.sodium.config;

import dev.elifian.chaoslib.common.compat.sodium.ChaosSodiumDefaults;
import dev.elifian.chaoslib.common.compat.sodium.ChaosSodiumHighlightedRow;
import dev.elifian.chaoslumen.common.ChaosLumen;
import dev.elifian.chaoslumen.common.config.LumenConfig;
import dev.elifian.chaoslumen.common.config.LumenSetting;
import dev.elifian.chaoslumen.common.gui.option.LumenVideoSettings;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntSupplier;
import net.caffeinemc.mods.sodium.api.config.ConfigEntryPoint;
import net.caffeinemc.mods.sodium.api.config.ConfigEntryPointForge;
import net.caffeinemc.mods.sodium.api.config.ConfigState;
import net.caffeinemc.mods.sodium.client.config.ConfigManager;
import net.caffeinemc.mods.sodium.client.config.structure.ModOptions;
import net.caffeinemc.mods.sodium.client.config.structure.OptionPage;
import net.caffeinemc.mods.sodium.client.gui.VideoSettingsScreen;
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
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;

@ConfigEntryPointForge(ChaosLumen.MOD_ID)
public final class LumenSodiumConfigEntryPoint implements ConfigEntryPoint {
    public static final Consumer<Screen> SHOW_VIDEO_MEMORY = parent -> {
    };
    public static final Consumer<Screen> OPEN_PACK_PICKER = parent -> LumenVideoSettings.openPackPicker(parent,
            LumenSodiumConfigEntryPoint::doNothingOnReturn);
    public static final Consumer<Screen> OPEN_COLOR_CALIBRATION = LumenVideoSettings::openColorCalibration;

    public static final ResourceLocation ICON = ChaosLumen.id("icon/38.png");
    public static final ResourceLocation HEADER_ICON = ChaosLumen.id("icon/20.png");
    public static final ResourceLocation PROFILE_ID = ChaosLumen.id("profile");
    public static final ResourceLocation PACK_ID = ChaosLumen.id("pack");
    public static final ResourceLocation RENDER_SCALE_ID = ChaosLumen.id("render_scale");
    public static final ResourceLocation UPSCALER_SHARPNESS_ID = ChaosLumen.id("upscaler_sharpness");

    private static final String MOD_NAME = "ChaosLumen";
    private static final int THEME_RGB = 0xFFB030;
    private static final int SLIDER_MIN = 0;
    private static final int SLIDER_STEP = 1;
    private static final int MIN_PROFILE_SLIDER_MAX = 1;
    private static final int FIRST_PROFILE = 0;
    private static final int TIER_DEFAULT_STEP = 0;
    private static final ResourceLocation FRAME_PACING_TARGET_ID = ChaosLumen.id("frame_pacing_target");
    private static final String PAGE_KEY_PREFIX = "chaoslumen.video.page.";
    private static final Set<String> INTEGRATION_PAGE_KEYS = Set.of(PAGE_KEY_PREFIX + "distant_horizons");
    public static final Component INTEGRATIONS_TITLE = pageTitle("integrations");
    private static final String OPEN_BUTTON_KEY = "sodium.options.open_external_page_button";
    private static final Component CALIBRATION_BUTTON_TEXT = text("color_calibration.button");

    public static Screen createShadersScreen(Screen parent) {
        for (ModOptions options : ConfigManager.CONFIG.getModOptions()) {
            if (options.configId().equals(ChaosLumen.MOD_ID) && options.pages().get(0) instanceof OptionPage page) {
                return VideoSettingsScreen.createScreen(parent, page);
            }
        }
        return VideoSettingsScreen.createScreen(parent);
    }

    @Override
    public void registerConfigLate(ConfigBuilder builder) {
        ChaosSodiumDefaults.markOptionsOf(ChaosLumen.MOD_ID);
        ChaosSodiumHighlightedRow.highlight(PACK_ID);
        new PageBuilder(builder, LumenVideoSettings.get()).register();
    }

    public static boolean isIntegrationPage(Component pageName) {
        return pageName.getContents() instanceof TranslatableContents translatable
                && INTEGRATION_PAGE_KEYS.contains(translatable.getKey());
    }

    public static Component calibrationButtonText(Component sodiumButtonText) {
        boolean isOpenLabel = sodiumButtonText.getContents() instanceof TranslatableContents translatable
                && translatable.getKey().equals(OPEN_BUTTON_KEY);
        MutableComponent relabeled = isOpenLabel ? CALIBRATION_BUTTON_TEXT.copy()
                : MutableComponent.create(sodiumButtonText.getContents());
        relabeled.setStyle(sodiumButtonText.getStyle());
        for (Component sibling : sodiumButtonText.getSiblings()) {
            relabeled.append(calibrationButtonText(sibling));
        }
        return relabeled;
    }

    private static void doNothingOnReturn() {
    }

    private static Component text(String key) {
        return Component.translatable("chaoslumen.video." + key);
    }

    private static Component pageTitle(String key) {
        return Component.translatable(PAGE_KEY_PREFIX + key);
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
                    .setColorTheme(this.builder.createColorTheme().setBaseThemeRGB(THEME_RGB))
                    .addPage(createShadersPage())
                    .addPage(createRenderingPage())
                    .addPage(createToolsPage())
                    .addPage(createSpecialPage());
            if (this.settings.hasDistantHorizons()) {
                mod.addPage(createDistantHorizonsPage());
            }
        }

        private OptionPageBuilder createShadersPage() {
            OptionGroupBuilder shaderPack = this.builder.createOptionGroup()
                    .addOption(packPickerButton())
                    .addOption(profileSlider())
                    .addOption(packSettingsButton());
            OptionGroupBuilder loading = this.builder.createOptionGroup()
                    .addOption(showLoadingProgressToggle());
            return page("shaders", shaderPack, loading);
        }

        private OptionPageBuilder createRenderingPage() {
            OptionGroupBuilder rendering = this.builder.createOptionGroup()
                    .addOption(renderScaleSlider())
                    .addOption(upscalerSharpnessSlider());
            OptionGroupBuilder shadows = this.builder.createOptionGroup()
                    .addOption(shadowCadenceSlider())
                    .addOption(shadowReuseSlider())
                    .addOption(shadowDistanceSlider());
            OptionGroupBuilder framePacing = this.builder.createOptionGroup()
                    .addOption(framePacingTargetSlider())
                    .addOption(menuFpsSlider())
                    .addOption(backgroundFpsSlider());
            return page("rendering", rendering, shadows, framePacing);
        }

        private OptionPageBuilder createDistantHorizonsPage() {
            OptionGroupBuilder distantHorizons = this.builder.createOptionGroup()
                    .addOption(toggle("distant_horizons_shadows", LumenConfig.DISTANT_HORIZONS_SHADOWS,
                            OptionImpact.HIGH)
                            .setBinding(this.settings::applyDistantHorizonsShadows,
                                    this.settings::loadDistantHorizonsShadows))
                    .addOption(toggle("distant_horizons_translucent", LumenConfig.DISTANT_HORIZONS_TRANSLUCENT,
                            OptionImpact.HIGH)
                            .setBinding(this.settings::applyDistantHorizonsTranslucent,
                                    this.settings::loadDistantHorizonsTranslucent));
            return page("distant_horizons", distantHorizons);
        }

        private BooleanOptionBuilder toggle(String key, LumenSetting<Boolean> setting, OptionImpact impact) {
            return toggle(key, setting.defaultValue(), impact);
        }

        private BooleanOptionBuilder toggle(String key, boolean defaultValue, OptionImpact impact) {
            return this.builder.createBooleanOption(ChaosLumen.id(key))
                    .setName(text(key))
                    .setTooltip(tooltip(key))
                    .setDefaultValue(defaultValue)
                    .setStorageHandler(this.commitSettingsOnce)
                    .setImpact(impact);
        }

        private OptionPageBuilder createToolsPage() {
            OptionGroupBuilder profiler = this.builder.createOptionGroup()
                    .addOption(profilerOverlayToggle())
                    .addOption(profilerRecordingToggle());
            OptionGroupBuilder modOverrides = this.builder.createOptionGroup()
                    .addOption(modOverridesButton());
            return page("tools", profiler, modOverrides);
        }

        private OptionPageBuilder createSpecialPage() {
            OptionGroupBuilder special = this.builder.createOptionGroup()
                    .addOption(menuFollowsCursorToggle())
                    .addOption(screenButton("color_calibration")
                            .setScreenConsumer(OPEN_COLOR_CALIBRATION))
                    .addOption(toggle("flash_protection", LumenConfig.FLASH_PROTECTION, OptionImpact.LOW)
                            .setBinding(this.settings::applyFlashProtection, this.settings::loadFlashProtection))
                    .addOption(brightnessLimitSlider());
            return page("special", special);
        }

        private OptionPageBuilder page(String key, OptionGroupBuilder... groups) {
            OptionPageBuilder page = this.builder.createOptionPage().setName(pageTitle(key));
            for (OptionGroupBuilder group : groups) {
                page.addOptionGroup(group);
            }
            return page;
        }

        private ExternalButtonOptionBuilder packPickerButton() {
            return screenButton("pack")
                    .setScreenConsumer(OPEN_PACK_PICKER);
        }

        private IntegerOptionBuilder profileSlider() {
            return this.builder.createIntegerOption(PROFILE_ID)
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
                    .setRange(LumenVideoSettings.FIRST_RENDER_SCALE_STEP, LumenVideoSettings.RENDER_SCALE_STEPS,
                            SLIDER_STEP)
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

        private IntegerOptionBuilder shadowReuseSlider() {
            return checkedSlider(ChaosLumen.id("shadow_reuse"), "shadow_reuse", "shadow_reuse",
                    this.settings::loadShadowReuse, this.settings::applyShadowReuse)
                    .setDefaultValue(LumenVideoSettings.DEFAULT_SHADOW_REUSE_FRAMES)
                    .setRange(LumenVideoSettings.MIN_SHADOW_REUSE_FRAMES, LumenVideoSettings.MAX_SHADOW_REUSE_FRAMES,
                            SLIDER_STEP)
                    .setValueFormatter(this.settings::shadowReuseFramesLabel)
                    .setBinding(this.settings::applyShadowReuseFrames, this.settings::loadShadowReuseFrames)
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

        private BooleanOptionBuilder showLoadingProgressToggle() {
            return toggle("show_loading_progress", LumenConfig.SHOW_LOADING_PROGRESS, OptionImpact.LOW)
                    .setBinding(this.settings::applyShowLoadingProgress, this.settings::loadShowLoadingProgress);
        }

        private IntegerOptionBuilder framePacingTargetSlider() {
            return checkedSlider(FRAME_PACING_TARGET_ID, "adaptive_frame_pacing", "frame_pacing",
                    this.settings::loadAdaptiveFramePacingEnabled, this.settings::applyAdaptiveFramePacingEnabled)
                    .setDefaultValue(LumenVideoSettings.BOOSTED_MONITOR_FRAME_PACING_STEP)
                    .setRange(LumenVideoSettings.BOOSTED_MONITOR_FRAME_PACING_STEP,
                            LumenVideoSettings.FRAME_PACING_TARGET_STEPS, SLIDER_STEP)
                    .setValueFormatter(this.settings::framePacingTargetLabel)
                    .setBinding(this.settings::applyFramePacingTargetStep, this.settings::loadFramePacingTargetStep)
                    .setImpact(OptionImpact.LOW);
        }

        private IntegerOptionBuilder menuFpsSlider() {
            return checkedSlider(ChaosLumen.id("menu_fps"), "menu_fps", "menu_fps_limit",
                    this.settings::loadMenuThrottlingEnabled, this.settings::applyMenuThrottlingEnabled)
                    .setValueFormatter(this.settings::menuFpsLabel)
                    .setDefaultValue(LumenVideoSettings.DEFAULT_MENU_FPS)
                    .setRange(LumenVideoSettings.MIN_MENU_FPS, LumenVideoSettings.MAX_MENU_FPS,
                            LumenVideoSettings.IDLE_FPS_STEP)
                    .setBinding(this.settings::applyMenuFps, this.settings::loadMenuFps)
                    .setImpact(OptionImpact.LOW);
        }

        private IntegerOptionBuilder backgroundFpsSlider() {
            return checkedSlider(ChaosLumen.id("background_fps"), "background_fps", "background_fps_limit",
                    this.settings::loadBackgroundThrottlingEnabled, this.settings::applyBackgroundThrottlingEnabled)
                    .setValueFormatter(this.settings::backgroundFpsLabel)
                    .setDefaultValue(LumenVideoSettings.DEFAULT_BACKGROUND_FPS)
                    .setRange(LumenVideoSettings.MIN_BACKGROUND_FPS, LumenVideoSettings.MAX_BACKGROUND_FPS,
                            LumenVideoSettings.IDLE_FPS_STEP)
                    .setBinding(this.settings::applyBackgroundFps, this.settings::loadBackgroundFps)
                    .setImpact(OptionImpact.LOW);
        }

        private IntegerOptionBuilder checkedSlider(ResourceLocation id, String nameKey, String tooltipKey,
                BooleanSupplier isOn, Consumer<Boolean> set) {
            LumenRowCheckbox.Toggle toggle = LumenRowCheckbox.addToSlider(id, isOn, set);
            return this.builder.createIntegerOption(id)
                    .setName(text(nameKey))
                    .setTooltip(tooltip(tooltipKey))
                    .setEnabledProvider(state -> toggle.isChecked(), ConfigState.UPDATE_ON_REBUILD)
                    .setStorageHandler(this.commitSettingsOnce);
        }

        private BooleanOptionBuilder profilerOverlayToggle() {
            return toggle("profiler_overlay", LumenConfig.PROFILER_OVERLAY, OptionImpact.LOW)
                    .setBinding(this.settings::applyProfilerOverlayEnabled, this.settings::loadProfilerOverlayEnabled);
        }

        private BooleanOptionBuilder menuFollowsCursorToggle() {
            return toggle("menu_follows_cursor", LumenConfig.MENU_FOLLOWS_CURSOR, OptionImpact.LOW)
                    .setBinding(this.settings::applyMenuFollowsCursor, this.settings::loadMenuFollowsCursor);
        }

        private IntegerOptionBuilder brightnessLimitSlider() {
            return this.builder.createIntegerOption(ChaosLumen.id("brightness_limit"))
                    .setName(text("brightness_limit"))
                    .setTooltip(tooltip("brightness_limit"))
                    .setDefaultValue(LumenVideoSettings.MAX_BRIGHTNESS_LIMIT)
                    .setRange(LumenVideoSettings.MIN_BRIGHTNESS_LIMIT, LumenVideoSettings.MAX_BRIGHTNESS_LIMIT,
                            LumenVideoSettings.BRIGHTNESS_LIMIT_STEP)
                    .setValueFormatter(this.settings::brightnessLimitLabel)
                    .setBinding(this.settings::applyBrightnessLimit, this.settings::loadBrightnessLimit)
                    .setStorageHandler(this.commitSettingsOnce)
                    .setImpact(OptionImpact.LOW);
        }

        private BooleanOptionBuilder profilerRecordingToggle() {
            return toggle("profiler_recording", false, OptionImpact.LOW)
                    .setBinding(this.settings::applyProfilerRecording, this.settings::loadProfilerRecording);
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
