//#file-if MC >= 1.21.1
package dev.elifian.avel.common.gui.sodium;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.config.AvelConfig;
import dev.elifian.avel.common.config.AvelSetting;
import dev.elifian.avel.common.gui.option.AvelVideoSettings;
import dev.elifian.avel.common.gui.screen.AvelSettingsScreen;
import dev.elifian.chaoslib.core.sodium.ChaosSodiumDefaults;
import dev.elifian.chaoslib.core.sodium.ChaosSodiumHighlightedRow;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntSupplier;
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
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;

@ConfigEntryPointForge(Avel.MOD_ID)
public final class AvelSodiumConfigEntryPoint implements ConfigEntryPoint {
    public static final Consumer<Screen> SHOW_VIDEO_MEMORY = parent -> {
    };
    public static final Consumer<Screen> OPEN_PACK_PICKER = parent -> AvelVideoSettings.openPackPicker(parent, AvelSodiumConfigEntryPoint::doNothingOnReturn);
    public static final Consumer<Screen> OPEN_COLOR_CALIBRATION = AvelVideoSettings::openColorCalibration;

    public static final ResourceLocation HEADER_ICON = Avel.id("icon/20.png");
    public static final ResourceLocation PROFILE_ID = Avel.id("profile");
    public static final ResourceLocation PACK_ID = Avel.id("pack");
    public static final ResourceLocation RENDER_SCALE_ID = Avel.id("render_scale");
    public static final ResourceLocation UPSCALER_SHARPNESS_ID = Avel.id("upscaler_sharpness");

    private static final String MOD_NAME = "Avel";
    private static final int THEME_RGB = 0xFFC02E;
    private static final int SLIDER_MIN = 0;
    private static final int SLIDER_STEP = 1;
    private static final int MIN_PROFILE_SLIDER_MAX = 1;
    private static final int FIRST_PROFILE = 0;
    private static final int TIER_DEFAULT_STEP = 0;
    private static final ResourceLocation FRAME_PACING_TARGET_ID = Avel.id("frame_pacing_target");
    private static final String PAGE_KEY_PREFIX = "avel.video.page.";
    private static final Set<String> INTEGRATION_PAGE_KEYS = Set.of(PAGE_KEY_PREFIX + "distant_horizons");
    public static final Component INTEGRATIONS_TITLE = pageTitle("integrations");
    private static final String OPEN_BUTTON_KEY = "sodium.options.open_external_page_button";
    private static final Component CALIBRATION_BUTTON_TEXT = text("color_calibration.button");

    @Override
    public void registerConfigLate(ConfigBuilder builder) {
        ChaosSodiumDefaults.markOptionsOf(Avel.MOD_ID);
        ChaosSodiumHighlightedRow.highlight(PACK_ID);
        new PageBuilder(builder, AvelVideoSettings.get()).register();
    }

    public static boolean isIntegrationPage(Component pageName) {
        return pageName.getContents() instanceof TranslatableContents translatable && INTEGRATION_PAGE_KEYS.contains(translatable.getKey());
    }

    public static Component calibrationButtonText(Component sodiumButtonText) {
        boolean isOpenLabel = sodiumButtonText.getContents() instanceof TranslatableContents translatable && translatable.getKey().equals(OPEN_BUTTON_KEY);
        MutableComponent relabeled = isOpenLabel ? CALIBRATION_BUTTON_TEXT.copy() : MutableComponent.create(sodiumButtonText.getContents());
        relabeled.setStyle(sodiumButtonText.getStyle());
        for (Component sibling : sodiumButtonText.getSiblings()) relabeled.append(calibrationButtonText(sibling));
        return relabeled;
    }

    private static void doNothingOnReturn() {
    }

    private static Component text(String key) {
        return Component.translatable("avel.video." + key);
    }

    private static Component pageTitle(String key) {
        return Component.translatable(PAGE_KEY_PREFIX + key);
    }

    private static Component tooltip(String key) {
        return Component.translatable("avel.video." + key + ".tooltip");
    }

    private static final class PageBuilder {
        private final ConfigBuilder builder;
        private final AvelVideoSettings settings;
        private final StorageEventHandler commitSettingsOnce;

        PageBuilder(ConfigBuilder builder, AvelVideoSettings settings) {
            this.builder = builder;
            this.settings = settings;
            this.commitSettingsOnce = settings::commit;
        }

        void register() {
            ModOptionsBuilder mod = this.builder.registerOwnModOptions()
                    .setName(MOD_NAME)
                    .setNonTintedIcon(AvelSettingsScreen.MOD_ICON)
                    .setColorTheme(this.builder.createColorTheme().setBaseThemeRGB(THEME_RGB))
                    .addPage(createShadersPage())
                    .addPage(createRenderingPage())
                    .addPage(createToolsPage())
                    .addPage(createSpecialPage())
                    .addPage(createExperimentalPage());
            if (this.settings.hasDistantHorizons()) mod.addPage(createDistantHorizonsPage());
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
            if (AvelConfig.HAS_VANILLA_WORLD_OPTIMIZATIONS) rendering.addOption(toggle("render_scale_without_shaders", AvelConfig.RENDER_SCALE_WITHOUT_SHADERS, OptionImpact.HIGH).setBinding(this.settings::applyRenderScaleWithoutShaders, this.settings::loadRenderScaleWithoutShaders));
            OptionGroupBuilder shadows = this.builder.createOptionGroup()
                    .addOption(shadowCadenceSlider())
                    .addOption(shadowReuseSlider())
                    .addOption(shadowDistanceSlider())
                    .addOption(shadowBlockEntityDistanceSlider())
                    .addOption(shadowEntityDistanceSlider())
                    .addOption(shadowEntityCadenceSlider());
            OptionGroupBuilder framePacing = this.builder.createOptionGroup()
                    .addOption(toggle("frame_pacing_without_shaders", AvelConfig.FRAME_PACING_WITHOUT_SHADERS, OptionImpact.LOW).setBinding(this.settings::applyFramePacingWithoutShaders, this.settings::loadFramePacingWithoutShaders))
                    .addOption(framePacingTargetSlider())
                    .addOption(menuFpsSlider())
                    .addOption(backgroundFpsSlider());
            return page("rendering", rendering, shadows, framePacing);
        }

        private OptionPageBuilder createDistantHorizonsPage() {
            OptionGroupBuilder distantHorizons = this.builder.createOptionGroup().addOption(toggle("distant_horizons_shadows", AvelConfig.DISTANT_HORIZONS_SHADOWS, OptionImpact.HIGH).setBinding(this.settings::applyDistantHorizonsShadows, this.settings::loadDistantHorizonsShadows)).addOption(toggle("distant_horizons_translucent", AvelConfig.DISTANT_HORIZONS_TRANSLUCENT, OptionImpact.HIGH).setBinding(this.settings::applyDistantHorizonsTranslucent, this.settings::loadDistantHorizonsTranslucent));
            return page("distant_horizons", distantHorizons);
        }

        private BooleanOptionBuilder toggle(String key, AvelSetting<Boolean> setting, OptionImpact impact) {
            return toggle(key, setting.defaultValue(), impact);
        }

        private BooleanOptionBuilder toggle(String key, boolean defaultValue, OptionImpact impact) {
            return this.builder.createBooleanOption(Avel.id(key))
                    .setName(text(key))
                    .setTooltip(tooltip(key))
                    .setDefaultValue(defaultValue)
                    .setStorageHandler(this.commitSettingsOnce)
                    .setImpact(impact);
        }

        private OptionPageBuilder createToolsPage() {
            OptionGroupBuilder profiler = this.builder.createOptionGroup().addOption(profilerOverlaySlider()).addOption(profilerRecordingToggle());
            OptionGroupBuilder modOverrides = this.builder.createOptionGroup().addOption(modOverridesButton());
            return page("tools", profiler, modOverrides);
        }

        private OptionPageBuilder createSpecialPage() {
            OptionGroupBuilder special = this.builder.createOptionGroup()
                    .addOption(menuFollowsCursorToggle())
                    .addOption(screenButton("color_calibration").setScreenConsumer(OPEN_COLOR_CALIBRATION))
                    .addOption(toggle("flash_protection", AvelConfig.FLASH_PROTECTION, OptionImpact.LOW).setBinding(this.settings::applyFlashProtection, this.settings::loadFlashProtection))
                    .addOption(brightnessLimitSlider());
            return page("special", special);
        }

        private OptionPageBuilder createExperimentalPage() {
            OptionGroupBuilder experimental = this.builder.createOptionGroup()
                    .addOption(toggle("spread_entity_ticks", AvelConfig.SPREAD_ENTITY_TICKS, OptionImpact.MEDIUM).setBinding(this.settings::applySpreadEntityTicks, this.settings::loadSpreadEntityTicks));
            if (AvelConfig.HAS_VANILLA_WORLD_OPTIMIZATIONS) experimental.addOption(toggle("text_mesh_cache", AvelConfig.TEXT_MESH_CACHE, OptionImpact.LOW).setBinding(this.settings::applyTextMeshCache, this.settings::loadTextMeshCache)).addOption(farOpaqueLeavesSlider());
            return page("experimental", experimental);
        }

        private OptionPageBuilder page(String key, OptionGroupBuilder... groups) {
            OptionPageBuilder page = this.builder.createOptionPage().setName(pageTitle(key));
            for (OptionGroupBuilder group : groups) page.addOptionGroup(group);
            return page;
        }

        private ExternalButtonOptionBuilder packPickerButton() {
            return screenButton("pack").setScreenConsumer(OPEN_PACK_PICKER);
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
            return screenButton("pack_settings").setEnabledProvider(state -> this.settings.isPackLoaded(), ConfigState.UPDATE_ON_REBUILD).setScreenConsumer(AvelVideoSettings::openPackSettings);
        }

        private ExternalButtonOptionBuilder modOverridesButton() {
            return screenButton("mod_overrides").setScreenConsumer(AvelVideoSettings::openModOverrides);
        }

        private IntegerOptionBuilder renderScaleSlider() {
            return this.builder.createIntegerOption(RENDER_SCALE_ID)
                    .setName(text("render_scale"))
                    .setTooltip(tooltip("render_scale"))
                    .setDefaultValue(AvelVideoSettings.DEFAULT_RENDER_SCALE_STEP)
                    .setRange(AvelVideoSettings.ADAPTIVE_RENDER_SCALE_STEP, AvelVideoSettings.NATIVE_RENDER_SCALE_STEP, SLIDER_STEP)
                    .setValueFormatter(this.settings::renderScaleLabel)
                    .setBinding(this.settings::stageRenderScaleStep, this.settings::loadRenderScaleStep)
                    .setStorageHandler(this.commitSettingsOnce)
                    .setImpact(OptionImpact.HIGH);
        }

        private IntegerOptionBuilder upscalerSharpnessSlider() {
            return this.builder.createIntegerOption(UPSCALER_SHARPNESS_ID)
                    .setName(text("upscaler_sharpness"))
                    .setTooltip(tooltip("upscaler_sharpness"))
                    .setDefaultValue(AvelVideoSettings.DEFAULT_UPSCALER_SHARPNESS)
                    .setRange(AvelVideoSettings.MIN_UPSCALER_SHARPNESS, AvelVideoSettings.MAX_UPSCALER_SHARPNESS, AvelVideoSettings.UPSCALER_SHARPNESS_STEP)
                    .setValueFormatter(this.settings::upscalerSharpnessLabel)
                    .setBinding(this.settings::applyUpscalerSharpness, this.settings::loadUpscalerSharpness)
                    .setStorageHandler(this.commitSettingsOnce)
                    .setImpact(OptionImpact.LOW);
        }

        private IntegerOptionBuilder shadowCadenceSlider() {
            return this.builder.createIntegerOption(Avel.id("shadow_cadence"))
                    .setName(text("shadow_cadence"))
                    .setTooltip(tooltip("shadow_cadence"))
                    .setDefaultValue(AvelVideoSettings.DEFAULT_SHADOW_CADENCE)
                    .setRange(SLIDER_MIN, AvelVideoSettings.MAX_SHADOW_CADENCE, SLIDER_STEP)
                    .setValueFormatter(this.settings::shadowCadenceLabel)
                    .setBinding(this.settings::stageShadowCadence, this.settings::loadShadowCadence)
                    .setStorageHandler(this.commitSettingsOnce)
                    .setImpact(OptionImpact.MEDIUM);
        }

        private IntegerOptionBuilder shadowReuseSlider() {
            return checkedSlider(Avel.id("shadow_reuse"), "shadow_reuse", "shadow_reuse", this.settings::loadShadowReuse, this.settings::applyShadowReuse)
                    .setDefaultValue(AvelVideoSettings.DEFAULT_SHADOW_REUSE_FRAMES)
                    .setRange(AvelVideoSettings.MIN_SHADOW_REUSE_FRAMES, AvelVideoSettings.MAX_SHADOW_REUSE_FRAMES, SLIDER_STEP)
                    .setValueFormatter(this.settings::shadowReuseFramesLabel)
                    .setBinding(this.settings::applyShadowReuseFrames, this.settings::loadShadowReuseFrames)
                    .setImpact(OptionImpact.MEDIUM);
        }

        private IntegerOptionBuilder farOpaqueLeavesSlider() {
            return checkedSlider(Avel.id("far_opaque_leaves"), "far_opaque_leaves", "far_opaque_leaves", this.settings::loadFarOpaqueLeaves, this.settings::applyFarOpaqueLeaves)
                    .setDefaultValue(AvelConfig.DEFAULT_FAR_LEAVES_DISTANCE)
                    .setRange(AvelVideoSettings.MIN_FAR_LEAVES_DISTANCE, AvelVideoSettings.MAX_FAR_LEAVES_DISTANCE, AvelVideoSettings.FAR_LEAVES_DISTANCE_STEP)
                    .setValueFormatter(this.settings::farLeavesDistanceLabel)
                    .setBinding(this.settings::applyFarLeavesDistance, this.settings::loadFarLeavesDistance)
                    .setImpact(OptionImpact.MEDIUM);
        }

        private IntegerOptionBuilder shadowDistanceSlider() {
            return this.builder.createIntegerOption(Avel.id("shadow_distance"))
                    .setName(text("shadow_distance"))
                    .setTooltip(tooltip("shadow_distance"))
                    .setDefaultValue(TIER_DEFAULT_STEP)
                    .setRange(SLIDER_MIN, AvelVideoSettings.UNLIMITED_SHADOW_DISTANCE_STEP, SLIDER_STEP)
                    .setValueFormatter(this.settings::shadowDistanceLabel)
                    .setBinding(this.settings::stageShadowDistanceStep, this.settings::loadShadowDistanceStep)
                    .setStorageHandler(this.commitSettingsOnce)
                    .setImpact(OptionImpact.HIGH);
        }

        private IntegerOptionBuilder shadowBlockEntityDistanceSlider() {
            return this.builder.createIntegerOption(Avel.id("shadow_block_entities"))
                    .setName(text("shadow_block_entities"))
                    .setTooltip(tooltip("shadow_block_entities"))
                    .setDefaultValue(AvelVideoSettings.DEFAULT_SHADOW_BLOCK_ENTITY_DISTANCE)
                    .setRange(AvelVideoSettings.MIN_SHADOW_BLOCK_ENTITY_DISTANCE, AvelVideoSettings.MAX_SHADOW_BLOCK_ENTITY_DISTANCE, AvelVideoSettings.SHADOW_BLOCK_ENTITY_DISTANCE_STEP)
                    .setValueFormatter(this.settings::shadowBlockEntityDistanceLabel)
                    .setBinding(this.settings::applyShadowBlockEntityDistance, this.settings::loadShadowBlockEntityDistance)
                    .setStorageHandler(this.commitSettingsOnce)
                    .setImpact(OptionImpact.MEDIUM);
        }

        private IntegerOptionBuilder shadowEntityDistanceSlider() {
            return this.builder.createIntegerOption(Avel.id("shadow_entities"))
                    .setName(text("shadow_entities"))
                    .setTooltip(tooltip("shadow_entities"))
                    .setDefaultValue(AvelVideoSettings.DEFAULT_SHADOW_ENTITY_DISTANCE)
                    .setRange(AvelVideoSettings.MIN_SHADOW_ENTITY_DISTANCE, AvelVideoSettings.MAX_SHADOW_ENTITY_DISTANCE, AvelVideoSettings.SHADOW_ENTITY_DISTANCE_STEP)
                    .setValueFormatter(this.settings::shadowEntityDistanceLabel)
                    .setBinding(this.settings::applyShadowEntityDistance, this.settings::loadShadowEntityDistance)
                    .setStorageHandler(this.commitSettingsOnce)
                    .setImpact(OptionImpact.MEDIUM);
        }

        private IntegerOptionBuilder shadowEntityCadenceSlider() {
            return this.builder.createIntegerOption(Avel.id("shadow_entity_cadence"))
                    .setName(text("shadow_entity_cadence"))
                    .setTooltip(tooltip("shadow_entity_cadence"))
                    .setDefaultValue(AvelVideoSettings.MIN_SHADOW_ENTITY_CADENCE)
                    .setRange(AvelVideoSettings.MIN_SHADOW_ENTITY_CADENCE, AvelVideoSettings.MAX_SHADOW_ENTITY_CADENCE, SLIDER_STEP)
                    .setValueFormatter(this.settings::shadowEntityCadenceLabel)
                    .setBinding(this.settings::applyShadowEntityCadence, this.settings::loadShadowEntityCadence)
                    .setStorageHandler(this.commitSettingsOnce)
                    .setImpact(OptionImpact.MEDIUM);
        }

        private BooleanOptionBuilder showLoadingProgressToggle() {
            return toggle("show_loading_progress", AvelConfig.SHOW_LOADING_PROGRESS, OptionImpact.LOW).setBinding(this.settings::applyShowLoadingProgress, this.settings::loadShowLoadingProgress);
        }

        private IntegerOptionBuilder framePacingTargetSlider() {
            return checkedSlider(FRAME_PACING_TARGET_ID, "adaptive_frame_pacing", "frame_pacing", this.settings::loadAdaptiveFramePacingEnabled, this.settings::applyAdaptiveFramePacingEnabled)
                    .setDefaultValue(AvelVideoSettings.BOOSTED_MONITOR_FRAME_PACING_STEP)
                    .setRange(AvelVideoSettings.BOOSTED_MONITOR_FRAME_PACING_STEP, AvelVideoSettings.FRAME_PACING_TARGET_STEPS, SLIDER_STEP)
                    .setValueFormatter(this.settings::framePacingTargetLabel)
                    .setBinding(this.settings::applyFramePacingTargetStep, this.settings::loadFramePacingTargetStep)
                    .setImpact(OptionImpact.LOW);
        }

        private IntegerOptionBuilder menuFpsSlider() {
            return checkedSlider(Avel.id("menu_fps"), "menu_fps", "menu_fps_limit", this.settings::loadMenuThrottlingEnabled, this.settings::applyMenuThrottlingEnabled)
                    .setValueFormatter(this.settings::menuFpsLabel)
                    .setDefaultValue(AvelVideoSettings.DEFAULT_MENU_FPS)
                    .setRange(AvelVideoSettings.MIN_MENU_FPS, AvelVideoSettings.MAX_MENU_FPS, AvelVideoSettings.IDLE_FPS_STEP)
                    .setBinding(this.settings::applyMenuFps, this.settings::loadMenuFps)
                    .setImpact(OptionImpact.LOW);
        }

        private IntegerOptionBuilder backgroundFpsSlider() {
            return checkedSlider(Avel.id("background_fps"), "background_fps", "background_fps_limit", this.settings::loadBackgroundThrottlingEnabled, this.settings::applyBackgroundThrottlingEnabled)
                    .setValueFormatter(this.settings::backgroundFpsLabel)
                    .setDefaultValue(AvelVideoSettings.DEFAULT_BACKGROUND_FPS)
                    .setRange(AvelVideoSettings.MIN_BACKGROUND_FPS, AvelVideoSettings.MAX_BACKGROUND_FPS, AvelVideoSettings.IDLE_FPS_STEP)
                    .setBinding(this.settings::applyBackgroundFps, this.settings::loadBackgroundFps)
                    .setImpact(OptionImpact.LOW);
        }

        private IntegerOptionBuilder checkedSlider(ResourceLocation id, String nameKey, String tooltipKey, BooleanSupplier isOn, Consumer<Boolean> set) {
            AvelRowCheckbox.Toggle toggle = AvelRowCheckbox.addToSlider(id, isOn, set);
            return this.builder.createIntegerOption(id)
                    .setName(text(nameKey))
                    .setTooltip(tooltip(tooltipKey))
                    .setEnabledProvider(state -> toggle.isChecked(), ConfigState.UPDATE_ON_REBUILD)
                    .setStorageHandler(this.commitSettingsOnce);
        }

        private IntegerOptionBuilder profilerOverlaySlider() {
            return checkedSlider(Avel.id("profiler_overlay"), "profiler_overlay", "profiler_overlay", this.settings::loadProfilerOverlayEnabled, this.settings::applyProfilerOverlayEnabled)
                    .setDefaultValue(AvelVideoSettings.DETAILED_PROFILER_OVERLAY)
                    .setRange(AvelVideoSettings.FPS_PROFILER_OVERLAY, AvelVideoSettings.DETAILED_PROFILER_OVERLAY, SLIDER_STEP)
                    .setValueFormatter(this.settings::profilerOverlayModeLabel)
                    .setBinding(this.settings::applyProfilerOverlayMode, this.settings::loadProfilerOverlayMode)
                    .setImpact(OptionImpact.LOW);
        }

        private BooleanOptionBuilder menuFollowsCursorToggle() {
            return toggle("menu_follows_cursor", AvelConfig.MENU_FOLLOWS_CURSOR, OptionImpact.LOW).setBinding(this.settings::applyMenuFollowsCursor, this.settings::loadMenuFollowsCursor);
        }

        private IntegerOptionBuilder brightnessLimitSlider() {
            return this.builder.createIntegerOption(Avel.id("brightness_limit"))
                    .setName(text("brightness_limit"))
                    .setTooltip(tooltip("brightness_limit"))
                    .setDefaultValue(AvelVideoSettings.MAX_BRIGHTNESS_LIMIT)
                    .setRange(AvelVideoSettings.MIN_BRIGHTNESS_LIMIT, AvelVideoSettings.MAX_BRIGHTNESS_LIMIT, AvelVideoSettings.BRIGHTNESS_LIMIT_STEP)
                    .setValueFormatter(this.settings::brightnessLimitLabel)
                    .setBinding(this.settings::applyBrightnessLimit, this.settings::loadBrightnessLimit)
                    .setStorageHandler(this.commitSettingsOnce)
                    .setImpact(OptionImpact.LOW);
        }

        private BooleanOptionBuilder profilerRecordingToggle() {
            return toggle("profiler_recording", false, OptionImpact.LOW).setBinding(this.settings::applyProfilerRecording, this.settings::loadProfilerRecording);
        }

        private ExternalButtonOptionBuilder screenButton(String key) {
            return this.builder.createExternalButtonOption(Avel.id(key))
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
