//#file-if MC < 1.21.1
//$$ package dev.elifian.avel.common.compat.sodium.config;
//$$
//$$ import com.google.common.collect.ImmutableList;
//$$ import dev.elifian.avel.common.config.AvelConfig;
//$$ import dev.elifian.avel.common.config.AvelSetting;
//$$ import dev.elifian.avel.common.gui.option.AvelVideoSettings;
//$$ import java.util.ArrayList;
//$$ import java.util.List;
//$$ import java.util.function.BiConsumer;
//$$ import java.util.function.Consumer;
//$$ import java.util.function.Function;
//$$ import me.jellysquid.mods.sodium.client.gui.options.Option;
//$$ import me.jellysquid.mods.sodium.client.gui.options.OptionGroup;
//$$ import me.jellysquid.mods.sodium.client.gui.options.OptionImpact;
//$$ import me.jellysquid.mods.sodium.client.gui.options.OptionImpl;
//$$ import me.jellysquid.mods.sodium.client.gui.options.control.Control;
//$$ import me.jellysquid.mods.sodium.client.gui.options.control.ControlElement;
//$$ import me.jellysquid.mods.sodium.client.gui.options.control.ControlValueFormatter;
//$$ import me.jellysquid.mods.sodium.client.gui.options.control.SliderControl;
//$$ import me.jellysquid.mods.sodium.client.gui.options.control.TickBoxControl;
//$$ import me.jellysquid.mods.sodium.client.gui.options.storage.OptionStorage;
//$$ import me.jellysquid.mods.sodium.client.util.Dim2i;
//$$ import net.minecraft.client.Minecraft;
//$$ import net.minecraft.client.gui.Font;
//$$ import net.minecraft.client.gui.GuiGraphics;
//$$ import net.minecraft.client.gui.navigation.CommonInputs;
//$$ import net.minecraft.client.gui.screens.Screen;
//$$ import net.minecraft.network.chat.CommonComponents;
//$$ import net.minecraft.network.chat.Component;
//$$ import org.lwjgl.glfw.GLFW;
//$$
//$$ public final class AvelSodiumOptionPages {
    //$$ private static final OptionStorage<AvelVideoSettings> STORAGE = new VideoSettingsStorage();
    //$$ private static final int SLIDER_MIN = 0;
    //$$ private static final int SLIDER_STEP = 1;
    //$$ private static final int MIN_PROFILE_SLIDER_MAX = 1;
//$$
    //$$ private AvelSodiumOptionPages() {
    //$$ }
//$$
    //$$ public static List<Page> createPages() {
        //$$ AvelVideoSettings settings = AvelVideoSettings.get();
        //$$ settings.loadProfile();
        //$$ List<Page> pages = new ArrayList<>(List.of(createShadersPage(settings), createRenderingPage(settings), createToolsPage(settings), createSpecialPage(settings), createExperimentalPage(settings)));
        //$$ if (settings.hasDistantHorizons()) pages.add(createDistantHorizonsPage());
        //$$ return pages;
    //$$ }
//$$
    //$$ private static Page createShadersPage(AvelVideoSettings settings) {
        //$$ OptionGroup shaderPack = OptionGroup.createBuilder()
                //$$ .add(packPickerButton())
                //$$ .add(profileSlider(settings))
                //$$ .add(packSettingsButton(settings))
                //$$ .build();
        //$$ OptionGroup loading = OptionGroup.createBuilder().add(showLoadingProgressToggle()).build();
        //$$ return Page.of("shaders", shaderPack, loading);
    //$$ }
//$$
    //$$ private static Page createRenderingPage(AvelVideoSettings settings) {
        //$$ OptionGroup rendering = OptionGroup.createBuilder()
                //$$ .add(renderScaleSlider(settings))
                //$$ .add(upscalerSharpnessSlider(settings))
                //$$ .add(toggle("render_scale_without_shaders", AvelConfig.RENDER_SCALE_WITHOUT_SHADERS, AvelVideoSettings::applyRenderScaleWithoutShaders, AvelVideoSettings::loadRenderScaleWithoutShaders))
                //$$ .build();
        //$$ OptionGroup shadows = OptionGroup.createBuilder()
                //$$ .add(shadowCadenceSlider(settings))
                //$$ .add(shadowReuseSlider(settings))
                //$$ .add(shadowDistanceSlider(settings))
                //$$ .add(shadowBlockEntityDistanceSlider(settings))
                //$$ .add(shadowEntityDistanceSlider(settings))
                //$$ .add(shadowEntityCadenceSlider(settings))
                //$$ .build();
        //$$ OptionGroup framePacing = OptionGroup.createBuilder()
                //$$ .add(framePacingTargetSlider(settings))
                //$$ .add(menuFpsSlider(settings))
                //$$ .add(backgroundFpsSlider(settings))
                //$$ .build();
        //$$ return Page.of("rendering", rendering, shadows, framePacing);
    //$$ }
//$$
    //$$ private static Page createDistantHorizonsPage() {
        //$$ OptionGroup distantHorizons = OptionGroup.createBuilder()
                //$$ .add(toggle("distant_horizons_shadows", AvelConfig.DISTANT_HORIZONS_SHADOWS, AvelVideoSettings::applyDistantHorizonsShadows, AvelVideoSettings::loadDistantHorizonsShadows))
                //$$ .add(toggle("distant_horizons_translucent", AvelConfig.DISTANT_HORIZONS_TRANSLUCENT, AvelVideoSettings::applyDistantHorizonsTranslucent, AvelVideoSettings::loadDistantHorizonsTranslucent))
                //$$ .build();
        //$$ return Page.of("distant_horizons", distantHorizons);
    //$$ }
//$$
    //$$ private static OptionImpl<AvelVideoSettings, Boolean> toggle(String key, AvelSetting<Boolean> setting, BiConsumer<AvelVideoSettings, Boolean> apply, Function<AvelVideoSettings, Boolean> load) {
        //$$ return OptionImpl.createBuilder(boolean.class, STORAGE)
                //$$ .setName(text(key))
                //$$ .setTooltip(toggleTooltip(key, setting))
                //$$ .setControl(TickBoxControl::new)
                //$$ .setBinding(apply, load)
                //$$ .setImpact(OptionImpact.HIGH)
                //$$ .build();
    //$$ }
//$$
    //$$ private static Page createToolsPage(AvelVideoSettings settings) {
        //$$ OptionGroup profiler = OptionGroup.createBuilder()
                //$$ .add(profilerOverlaySlider(settings))
                //$$ .add(profilerRecordingToggle())
                //$$ .build();
        //$$ OptionGroup modOverrides = OptionGroup.createBuilder().add(modOverridesButton()).build();
        //$$ return Page.of("tools", profiler, modOverrides);
    //$$ }
//$$
    //$$ private static Page createSpecialPage(AvelVideoSettings settings) {
        //$$ OptionGroup special = OptionGroup.createBuilder()
                //$$ .add(menuFollowsCursorToggle())
                //$$ .add(colorCalibrationButton())
                //$$ .add(toggle("flash_protection", AvelConfig.FLASH_PROTECTION, AvelVideoSettings::applyFlashProtection, AvelVideoSettings::loadFlashProtection))
                //$$ .add(brightnessLimitSlider(settings))
                //$$ .build();
        //$$ return Page.of("special", special);
    //$$ }
//$$
    //$$ private static Page createExperimentalPage(AvelVideoSettings settings) {
        //$$ OptionGroup experimental = OptionGroup.createBuilder()
                //$$ .add(toggle("spread_entity_ticks", AvelConfig.SPREAD_ENTITY_TICKS, AvelVideoSettings::applySpreadEntityTicks, AvelVideoSettings::loadSpreadEntityTicks))
                //$$ .add(toggle("text_mesh_cache", AvelConfig.TEXT_MESH_CACHE, AvelVideoSettings::applyTextMeshCache, AvelVideoSettings::loadTextMeshCache))
                //$$ .add(farOpaqueLeavesSlider(settings))
                //$$ .build();
        //$$ return Page.of("experimental", experimental);
    //$$ }
//$$
    //$$ private static OptionImpl<AvelVideoSettings, Integer> brightnessLimitSlider(AvelVideoSettings settings) {
        //$$ return integerOption("brightness_limit")
                //$$ .setControl(slider(AvelVideoSettings.MIN_BRIGHTNESS_LIMIT, AvelVideoSettings.MAX_BRIGHTNESS_LIMIT, AvelVideoSettings.BRIGHTNESS_LIMIT_STEP, settings::brightnessLimitLabel))
                //$$ .setBinding(AvelVideoSettings::applyBrightnessLimit, AvelVideoSettings::loadBrightnessLimit)
                //$$ .setImpact(OptionImpact.LOW)
                //$$ .build();
    //$$ }
//$$
    //$$ private static AvelCheckedSliderOption profilerOverlaySlider(AvelVideoSettings settings) {
        //$$ return checkedSlider(integerOption("profiler_overlay").setBinding(AvelVideoSettings::applyProfilerOverlayMode, AvelVideoSettings::loadProfilerOverlayMode).setImpact(OptionImpact.LOW), AvelVideoSettings.FPS_PROFILER_OVERLAY, AvelVideoSettings.DETAILED_PROFILER_OVERLAY, SLIDER_STEP, settings::profilerOverlayModeLabel, AvelVideoSettings::loadProfilerOverlayEnabled, AvelVideoSettings::applyProfilerOverlayEnabled);
    //$$ }
//$$
    //$$ private static OptionImpl<AvelVideoSettings, Boolean> menuFollowsCursorToggle() {
        //$$ return OptionImpl.createBuilder(boolean.class, STORAGE)
                //$$ .setName(text("menu_follows_cursor"))
                //$$ .setTooltip(toggleTooltip("menu_follows_cursor", AvelConfig.MENU_FOLLOWS_CURSOR))
                //$$ .setControl(TickBoxControl::new)
                //$$ .setBinding(AvelVideoSettings::applyMenuFollowsCursor, AvelVideoSettings::loadMenuFollowsCursor)
                //$$ .setImpact(OptionImpact.LOW)
                //$$ .build();
    //$$ }
//$$
    //$$ private static OptionImpl<AvelVideoSettings, Boolean> profilerRecordingToggle() {
        //$$ return OptionImpl.createBuilder(boolean.class, STORAGE)
                //$$ .setName(text("profiler_recording"))
                //$$ .setTooltip(toggleTooltip("profiler_recording", false))
                //$$ .setControl(TickBoxControl::new)
                //$$ .setBinding(AvelVideoSettings::applyProfilerRecording, AvelVideoSettings::loadProfilerRecording)
                //$$ .setImpact(OptionImpact.LOW)
                //$$ .build();
    //$$ }
//$$
    //$$ private static OptionImpl<AvelVideoSettings, Boolean> packPickerButton() {
        //$$ Consumer<Screen> openPackPicker = parent -> AvelVideoSettings.openPackPicker(parent, () -> {
        //$$ });
        //$$ return screenButton("pack")
                //$$ .setControl(option -> new ScreenButtonControl(option, openPackPicker, true, null))
                //$$ .setImpact(OptionImpact.VARIES)
                //$$ .build();
    //$$ }
//$$
    //$$ private static OptionImpl<AvelVideoSettings, Integer> profileSlider(AvelVideoSettings settings) {
        //$$ int sliderMax = Math.max(MIN_PROFILE_SLIDER_MAX, settings.profileCount());
        //$$ return integerOption("profile")
                //$$ .setControl(slider(sliderMax, settings::profileLabel))
                //$$ .setBinding(AvelVideoSettings::stageProfile, AvelVideoSettings::loadProfile)
                //$$ .setEnabled(settings.profileCount() > 0)
                //$$ .setImpact(OptionImpact.VARIES)
                //$$ .build();
    //$$ }
//$$
    //$$ private static OptionImpl<AvelVideoSettings, Boolean> packSettingsButton(AvelVideoSettings settings) {
        //$$ return screenButton("pack_settings")
                //$$ .setControl(option -> new ScreenButtonControl(option, AvelVideoSettings::openPackSettings, false, null))
                //$$ .setEnabled(settings.isPackLoaded())
                //$$ .build();
    //$$ }
//$$
    //$$ private static OptionImpl<AvelVideoSettings, Boolean> modOverridesButton() {
        //$$ return screenButton("mod_overrides").setControl(option -> new ScreenButtonControl(option, AvelVideoSettings::openModOverrides, false, null)).build();
    //$$ }
//$$
    //$$ private static OptionImpl<AvelVideoSettings, Boolean> colorCalibrationButton() {
        //$$ return screenButton("color_calibration").setControl(option -> new ScreenButtonControl(option, AvelVideoSettings::openColorCalibration, false, text("color_calibration.button"))).build();
    //$$ }
//$$
    //$$ private static OptionImpl<AvelVideoSettings, Integer> renderScaleSlider(AvelVideoSettings settings) {
        //$$ return integerOption("render_scale")
                //$$ .setControl(slider(AvelVideoSettings.ADAPTIVE_RENDER_SCALE_STEP, AvelVideoSettings.NATIVE_RENDER_SCALE_STEP, SLIDER_STEP, settings::renderScaleLabel))
                //$$ .setBinding(AvelVideoSettings::stageRenderScaleStep, AvelVideoSettings::loadRenderScaleStep)
                //$$ .setImpact(OptionImpact.HIGH)
                //$$ .build();
    //$$ }
//$$
    //$$ private static OptionImpl<AvelVideoSettings, Integer> upscalerSharpnessSlider(AvelVideoSettings settings) {
        //$$ return integerOption("upscaler_sharpness")
                //$$ .setControl(slider(AvelVideoSettings.MIN_UPSCALER_SHARPNESS, AvelVideoSettings.MAX_UPSCALER_SHARPNESS, AvelVideoSettings.UPSCALER_SHARPNESS_STEP, settings::upscalerSharpnessLabel))
                //$$ .setBinding(AvelVideoSettings::applyUpscalerSharpness, AvelVideoSettings::loadUpscalerSharpness)
                //$$ .setImpact(OptionImpact.LOW)
                //$$ .build();
    //$$ }
//$$
    //$$ private static OptionImpl<AvelVideoSettings, Integer> shadowCadenceSlider(AvelVideoSettings settings) {
        //$$ return integerOption("shadow_cadence")
                //$$ .setControl(slider(AvelVideoSettings.MAX_SHADOW_CADENCE, settings::shadowCadenceLabel))
                //$$ .setBinding(AvelVideoSettings::stageShadowCadence, AvelVideoSettings::loadShadowCadence)
                //$$ .setImpact(OptionImpact.MEDIUM)
                //$$ .build();
    //$$ }
//$$
    //$$ private static AvelCheckedSliderOption shadowReuseSlider(AvelVideoSettings settings) {
        //$$ return checkedSlider(integerOption("shadow_reuse", "shadow_reuse").setBinding(AvelVideoSettings::applyShadowReuseFrames, AvelVideoSettings::loadShadowReuseFrames).setImpact(OptionImpact.MEDIUM), AvelVideoSettings.MIN_SHADOW_REUSE_FRAMES, AvelVideoSettings.MAX_SHADOW_REUSE_FRAMES, 1, settings::shadowReuseFramesLabel, AvelVideoSettings::loadShadowReuse, AvelVideoSettings::applyShadowReuse);
    //$$ }
//$$
    //$$ private static AvelCheckedSliderOption farOpaqueLeavesSlider(AvelVideoSettings settings) {
        //$$ return checkedSlider(integerOption("far_opaque_leaves", "far_opaque_leaves").setBinding(AvelVideoSettings::applyFarLeavesDistance, AvelVideoSettings::loadFarLeavesDistance).setImpact(OptionImpact.MEDIUM), AvelVideoSettings.MIN_FAR_LEAVES_DISTANCE, AvelVideoSettings.MAX_FAR_LEAVES_DISTANCE, AvelVideoSettings.FAR_LEAVES_DISTANCE_STEP, settings::farLeavesDistanceLabel, AvelVideoSettings::loadFarOpaqueLeaves, AvelVideoSettings::applyFarOpaqueLeaves);
    //$$ }
//$$
    //$$ private static OptionImpl<AvelVideoSettings, Integer> shadowDistanceSlider(AvelVideoSettings settings) {
        //$$ return integerOption("shadow_distance")
                //$$ .setControl(slider(AvelVideoSettings.UNLIMITED_SHADOW_DISTANCE_STEP, settings::shadowDistanceLabel))
                //$$ .setBinding(AvelVideoSettings::stageShadowDistanceStep, AvelVideoSettings::loadShadowDistanceStep)
                //$$ .setImpact(OptionImpact.HIGH)
                //$$ .build();
    //$$ }
//$$
    //$$ private static OptionImpl<AvelVideoSettings, Integer> shadowBlockEntityDistanceSlider(AvelVideoSettings settings) {
        //$$ return integerOption("shadow_block_entities")
                //$$ .setControl(slider(AvelVideoSettings.MIN_SHADOW_BLOCK_ENTITY_DISTANCE, AvelVideoSettings.MAX_SHADOW_BLOCK_ENTITY_DISTANCE, AvelVideoSettings.SHADOW_BLOCK_ENTITY_DISTANCE_STEP, settings::shadowBlockEntityDistanceLabel))
                //$$ .setBinding(AvelVideoSettings::applyShadowBlockEntityDistance, AvelVideoSettings::loadShadowBlockEntityDistance)
                //$$ .setImpact(OptionImpact.MEDIUM)
                //$$ .build();
    //$$ }
//$$
    //$$ private static OptionImpl<AvelVideoSettings, Integer> shadowEntityDistanceSlider(AvelVideoSettings settings) {
        //$$ return integerOption("shadow_entities")
                //$$ .setControl(slider(AvelVideoSettings.MIN_SHADOW_ENTITY_DISTANCE, AvelVideoSettings.MAX_SHADOW_ENTITY_DISTANCE, AvelVideoSettings.SHADOW_ENTITY_DISTANCE_STEP, settings::shadowEntityDistanceLabel))
                //$$ .setBinding(AvelVideoSettings::applyShadowEntityDistance, AvelVideoSettings::loadShadowEntityDistance)
                //$$ .setImpact(OptionImpact.MEDIUM)
                //$$ .build();
    //$$ }
//$$
    //$$ private static OptionImpl<AvelVideoSettings, Integer> shadowEntityCadenceSlider(AvelVideoSettings settings) {
        //$$ return integerOption("shadow_entity_cadence")
                //$$ .setControl(slider(AvelVideoSettings.MIN_SHADOW_ENTITY_CADENCE, AvelVideoSettings.MAX_SHADOW_ENTITY_CADENCE, 1, settings::shadowEntityCadenceLabel))
                //$$ .setBinding(AvelVideoSettings::applyShadowEntityCadence, AvelVideoSettings::loadShadowEntityCadence)
                //$$ .setImpact(OptionImpact.MEDIUM)
                //$$ .build();
    //$$ }
//$$
    //$$ private static OptionImpl<AvelVideoSettings, Boolean> showLoadingProgressToggle() {
        //$$ return OptionImpl.createBuilder(boolean.class, STORAGE)
                //$$ .setName(text("show_loading_progress"))
                //$$ .setTooltip(toggleTooltip("show_loading_progress", AvelConfig.SHOW_LOADING_PROGRESS))
                //$$ .setControl(TickBoxControl::new)
                //$$ .setBinding(AvelVideoSettings::applyShowLoadingProgress, AvelVideoSettings::loadShowLoadingProgress)
                //$$ .setImpact(OptionImpact.LOW)
                //$$ .build();
    //$$ }
//$$
    //$$ private static AvelCheckedSliderOption framePacingTargetSlider(AvelVideoSettings settings) {
        //$$ return checkedSlider(integerOption("adaptive_frame_pacing", "frame_pacing").setBinding(AvelVideoSettings::applyFramePacingTargetStep, AvelVideoSettings::loadFramePacingTargetStep).setImpact(OptionImpact.LOW), SLIDER_MIN, AvelVideoSettings.FRAME_PACING_TARGET_STEPS, SLIDER_STEP, settings::framePacingTargetLabel, AvelVideoSettings::loadAdaptiveFramePacingEnabled, AvelVideoSettings::applyAdaptiveFramePacingEnabled);
    //$$ }
//$$
    //$$ private static AvelCheckedSliderOption menuFpsSlider(AvelVideoSettings settings) {
        //$$ return checkedSlider(integerOption("menu_fps", "menu_fps_limit").setBinding(AvelVideoSettings::applyMenuFps, AvelVideoSettings::loadMenuFps).setImpact(OptionImpact.LOW), AvelVideoSettings.MIN_MENU_FPS, AvelVideoSettings.MAX_MENU_FPS, AvelVideoSettings.IDLE_FPS_STEP, settings::menuFpsLabel, AvelVideoSettings::loadMenuThrottlingEnabled, AvelVideoSettings::applyMenuThrottlingEnabled);
    //$$ }
//$$
    //$$ private static AvelCheckedSliderOption backgroundFpsSlider(AvelVideoSettings settings) {
        //$$ return checkedSlider(integerOption("background_fps", "background_fps_limit").setBinding(AvelVideoSettings::applyBackgroundFps, AvelVideoSettings::loadBackgroundFps).setImpact(OptionImpact.LOW), AvelVideoSettings.MIN_BACKGROUND_FPS, AvelVideoSettings.MAX_BACKGROUND_FPS, AvelVideoSettings.IDLE_FPS_STEP, settings::backgroundFpsLabel, AvelVideoSettings::loadBackgroundThrottlingEnabled, AvelVideoSettings::applyBackgroundThrottlingEnabled);
    //$$ }
//$$
    //$$ private static OptionImpl.Builder<AvelVideoSettings, Integer> integerOption(String key) {
        //$$ return integerOption(key, key);
    //$$ }
//$$
    //$$ private static OptionImpl.Builder<AvelVideoSettings, Integer> integerOption(String nameKey, String tooltipKey) {
        //$$ return OptionImpl.createBuilder(int.class, STORAGE).setName(text(nameKey)).setTooltip(tooltip(tooltipKey));
    //$$ }
//$$
    //$$ private static AvelCheckedSliderOption checkedSlider(OptionImpl.Builder<AvelVideoSettings, Integer> option, int min, int max, int step, ControlValueFormatter formatter, Function<AvelVideoSettings, Boolean> isOn, BiConsumer<AvelVideoSettings, Boolean> set) {
        //$$ AvelRowCheckbox.Toggle toggle = new AvelRowCheckbox.Toggle(() -> isOn.apply(AvelVideoSettings.get()),
                //$$ checked -> set.accept(AvelVideoSettings.get(), checked));
        //$$ return new AvelCheckedSliderOption(option, toggle, row -> new SliderControl(row, min, max, step, formatter));
    //$$ }
//$$
    //$$ private static OptionImpl.Builder<AvelVideoSettings, Boolean> screenButton(String key) {
        //$$ return OptionImpl.createBuilder(boolean.class, STORAGE)
                //$$ .setName(text(key))
                //$$ .setTooltip(tooltip(key))
                //$$ .setBinding(AvelSodiumOptionPages::ignoreButtonValue, AvelSodiumOptionPages::buttonHasNoValue);
    //$$ }
//$$
    //$$ private static Function<OptionImpl<AvelVideoSettings, Integer>, Control<Integer>> slider(int max, ControlValueFormatter formatter) {
        //$$ return slider(SLIDER_MIN, max, SLIDER_STEP, formatter);
    //$$ }
//$$
    //$$ private static Function<OptionImpl<AvelVideoSettings, Integer>, Control<Integer>> slider(int min, int max, int step, ControlValueFormatter formatter) {
        //$$ return option -> new SliderControl(option, min, max, step, formatter);
    //$$ }
//$$
    //$$ private static void ignoreButtonValue(AvelVideoSettings settings, Boolean value) {
    //$$ }
//$$
    //$$ private static Boolean buttonHasNoValue(AvelVideoSettings settings) {
        //$$ return false;
    //$$ }
//$$
    //$$ private static Component text(String key) {
        //$$ return Component.translatable("avel.video." + key);
    //$$ }
//$$
    //$$ private static Component tooltip(String key) {
        //$$ return Component.translatable("avel.video." + key + ".tooltip");
    //$$ }
//$$
    //$$ private static Component toggleTooltip(String key, AvelSetting<Boolean> setting) {
        //$$ return toggleTooltip(key, setting.defaultValue());
    //$$ }
//$$
    //$$ private static Component toggleTooltip(String key, boolean defaultValue) {
        //$$ return Component.translatable("avel.video.default_tooltip", tooltip(key), defaultValue ? CommonComponents.OPTION_ON : CommonComponents.OPTION_OFF);
    //$$ }
//$$
    //$$ public record Page(String id, Component title, ImmutableList<OptionGroup> groups) {
        //$$ private static Page of(String id, OptionGroup... groups) {
            //$$ return new Page(id, Component.translatable("avel.video.page." + id), ImmutableList.copyOf(groups));
        //$$ }
    //$$ }
//$$
    //$$ private static final class VideoSettingsStorage implements OptionStorage<AvelVideoSettings> {
        //$$ @Override
        //$$ public AvelVideoSettings getData() {
            //$$ return AvelVideoSettings.get();
        //$$ }
//$$
        //$$ @Override
        //$$ public void save() {
            //$$ AvelVideoSettings.get().commit();
        //$$ }
    //$$ }
//$$
    //$$ private record ScreenButtonControl(Option<Boolean> option, Consumer<Screen> opener, boolean showsCurrentPack, Component label) implements Control<Boolean> {
        //$$ private static final int ARROW_ONLY_WIDTH = 30;
        //$$ private static final int WIDTH_WITH_PACK_LABEL = 120;
//$$
        //$$ @Override
        //$$ public Option<Boolean> getOption() {
            //$$ return this.option;
        //$$ }
//$$
        //$$ @Override
        //$$ public ControlElement<Boolean> createElement(Dim2i dim) {
            //$$ return new ScreenButtonElement(this.option, dim, this.opener, this.showsCurrentPack, this.label);
        //$$ }
//$$
        //$$ @Override
        //$$ public int getMaxWidth() {
            //$$ return this.showsCurrentPack || this.label != null ? WIDTH_WITH_PACK_LABEL : ARROW_ONLY_WIDTH;
        //$$ }
    //$$ }
//$$
    //$$ private static final class ScreenButtonElement extends ControlElement<Boolean> {
        //$$ private static final Component ARROW = Component.literal(">");
        //$$ private static final int AVAILABLE_TEXT_COLOR = 0xFFFFFFFF;
        //$$ private static final int UNAVAILABLE_TEXT_COLOR = 0xFF808080;
        //$$ private static final int ARROW_RIGHT_PADDING = 6;
        //$$ private static final int GAP_BEFORE_ARROW = 6;
        //$$ private static final int HALF_TEXT_HEIGHT = 4;
        //$$ private static final int HIGHLIGHT_COLOR = 0x3094E4D3;
        //$$ private static final int ACCENT_WIDTH = 2;
//$$
        //$$ private final Consumer<Screen> opener;
        //$$ private final boolean showsCurrentPack;
        //$$ private final Component label;
//$$
        //$$ ScreenButtonElement(Option<Boolean> option, Dim2i dim, Consumer<Screen> opener, boolean showsCurrentPack, Component label) {
            //$$ super(option, dim);
            //$$ this.opener = opener;
            //$$ this.showsCurrentPack = showsCurrentPack;
            //$$ this.label = label;
        //$$ }
//$$
        //$$ @Override
        //$$ public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
            //$$ if (this.showsCurrentPack) {
                //$$ graphics.fill(this.dim.x(), this.dim.y(), this.dim.getLimitX(), this.dim.getLimitY(), HIGHLIGHT_COLOR);
                //$$ graphics.fill(this.dim.x(), this.dim.y(), this.dim.x() + ACCENT_WIDTH, this.dim.getLimitY(), AvelRowCheckbox.ACCENT_COLOR);
            //$$ }
            //$$ super.render(graphics, mouseX, mouseY, delta);
            //$$ int textColor = this.option.isAvailable() ? AVAILABLE_TEXT_COLOR : UNAVAILABLE_TEXT_COLOR;
            //$$ int arrowX = this.dim.getLimitX() - this.getStringWidth(ARROW) - ARROW_RIGHT_PADDING;
            //$$ if (this.showsCurrentPack) {
                //$$ arrowX -= AvelRowCheckbox.SPACE;
                //$$ AvelRowCheckbox.draw(graphics, this.dim, AvelVideoSettings.get().areShadersEnabled(), this.option.isAvailable(), AvelRowCheckbox.ACCENT_COLOR);
            //$$ }
            //$$ int textY = this.dim.getCenterY() - HALF_TEXT_HEIGHT;
            //$$ this.drawString(graphics, ARROW, arrowX, textY, textColor);
            //$$ if (this.showsCurrentPack) {
                //$$ this.drawCurrentPackLeftOfArrow(graphics, arrowX, textY, textColor);
            //$$ } else if (this.label != null) {
                //$$ this.drawString(graphics, this.label, arrowX - GAP_BEFORE_ARROW - this.getStringWidth(this.label), textY, textColor);
            //$$ }
        //$$ }
//$$
        //$$ @Override
        //$$ public boolean mouseClicked(double mouseX, double mouseY, int button) {
            //$$ if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT || !this.dim.containsCursor(mouseX, mouseY)) return false;
            //$$ if (this.showsCurrentPack && AvelRowCheckbox.isOver(this.dim, mouseX, mouseY)) {
                //$$ return this.toggleShaders();
            //$$ }
            //$$ return this.openScreen();
        //$$ }
//$$
        //$$ @Override
        //$$ public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
            //$$ if (!this.isFocused()) return false;
            //$$ if (this.showsCurrentPack && keyCode == GLFW.GLFW_KEY_SPACE) return this.toggleShaders();
            //$$ return CommonInputs.selected(keyCode) && this.openScreen();
        //$$ }
//$$
        //$$ private boolean toggleShaders() {
            //$$ if (!this.option.isAvailable()) return false;
            //$$ this.playClickSound();
            //$$ AvelVideoSettings.get().toggleShaders();
            //$$ return true;
        //$$ }
//$$
        //$$ private void drawCurrentPackLeftOfArrow(GuiGraphics graphics, int arrowX, int textY, int textColor) {
            //$$ Font font = Minecraft.getInstance().font;
            //$$ Component packLabel = Component.literal(AvelPackButtonLabel.currentPackFittingHalfRow(font, this.dim.width()));
            //$$ int labelX = arrowX - GAP_BEFORE_ARROW - this.getStringWidth(packLabel);
            //$$ this.drawString(graphics, packLabel, labelX, textY, textColor);
        //$$ }
//$$
        //$$ private boolean openScreen() {
            //$$ if (!this.option.isAvailable()) return false;
            //$$ this.playClickSound();
            //$$ this.opener.accept(Minecraft.getInstance().screen);
            //$$ return true;
        //$$ }
    //$$ }
//$$ }
