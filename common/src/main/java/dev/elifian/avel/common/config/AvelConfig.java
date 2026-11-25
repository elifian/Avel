package dev.elifian.avel.common.config;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import net.minecraft.util.Mth;

public final class AvelConfig {
    public static final float TIER_DEFAULT_RENDER_SCALE = 0.0f;
    public static final int TIER_DEFAULT_SHADOW_CADENCE = 0;
    public static final int TIER_DEFAULT_SHADOW_DISTANCE = 0;
    public static final int MONITOR_FRAME_PACING_TARGET = 0;
    public static final int BOOSTED_MONITOR_FRAME_PACING_TARGET = -1;
    public static final float DEFAULT_RENDER_SCALE = 0.77f;
    public static final int DEFAULT_SHADOW_CADENCE = 2;
    public static final int MIN_FRAME_PACING_TARGET_FPS = 30;
    public static final int MAX_FRAME_PACING_TARGET_FPS = 240;
    public static final int MIN_MENU_FPS = 10;
    public static final int MAX_MENU_FPS = 120;
    public static final int MIN_BACKGROUND_FPS = 5;
    public static final int MAX_BACKGROUND_FPS = 60;
    public static final int DEFAULT_MENU_FPS = 30;
    public static final int DEFAULT_BACKGROUND_FPS = 10;
    public static final int MIN_UPSCALER_SHARPNESS = 0;
    public static final int MAX_UPSCALER_SHARPNESS = 100;
    public static final int DEFAULT_UPSCALER_SHARPNESS = MAX_UPSCALER_SHARPNESS;
    public static final int MIN_BRIGHTNESS_LIMIT = 40;
    public static final int MAX_BRIGHTNESS_LIMIT = 100;
    public static final int MIN_SHADOW_REUSE_FRAMES = 1;
    public static final int MAX_SHADOW_REUSE_FRAMES = 30;
    public static final int DEFAULT_SHADOW_REUSE_FRAMES = 8;
    public static final int MIN_SHADOW_BLOCK_ENTITY_DISTANCE = 0;
    public static final int MAX_SHADOW_BLOCK_ENTITY_DISTANCE = 64;
    public static final int DEFAULT_SHADOW_BLOCK_ENTITY_DISTANCE = 32;
    public static final int MIN_SHADOW_ENTITY_DISTANCE = 0;
    public static final int MAX_SHADOW_ENTITY_DISTANCE = 128;
    public static final int DEFAULT_SHADOW_ENTITY_DISTANCE = 64;
    public static final int MIN_SHADOW_ENTITY_CADENCE = 1;
    public static final int MAX_SHADOW_ENTITY_CADENCE = 4;
    public static final int MIN_FAR_LEAVES_DISTANCE = 8;
    public static final int MAX_FAR_LEAVES_DISTANCE = 256;
    public static final int DEFAULT_FAR_LEAVES_DISTANCE = 32;

    private static final String CLIENT_FILE = "client.json5";
    private static final String LEGACY_CLIENT_FILE = "avel-client.json5";
    public static final float MIN_RENDER_SCALE = 0.5f;
    private static final float MAX_RENDER_SCALE = 1.0f;
    private static final int MIN_SHADOW_CADENCE = 1;

    /** Whether the hooks behind {@link #RENDER_SCALE_WITHOUT_SHADERS}, {@link #TEXT_MESH_CACHE} and {@link #FAR_OPAQUE_LEAVES} exist for this Minecraft version; elsewhere the settings have no effect and no page shows them. */
    //#if MC >= 1.21.1 && MC < 26.3
    public static final boolean HAS_VANILLA_WORLD_OPTIMIZATIONS = true;
    //#else
    //$$ public static final boolean HAS_VANILLA_WORLD_OPTIMIZATIONS = false;
    //#endif

    public static final AvelSetting<Boolean> SHADERS_ENABLED = AvelSetting.flag("enabled", true, "Shaders on (true) or off (false).");
    public static final AvelSetting<String> PACK_NAME = AvelSetting.name("pack", "Selected shader pack: file or folder name in shaderpacks/, null for none.").normalizedBy(name -> name == null || name.isEmpty() ? null : name);
    public static final AvelSetting<Float> RENDER_SCALE = AvelSetting.decimal("renderScale", DEFAULT_RENDER_SCALE, "Resolution scale of the pack's buffers (and of the world without shaders when renderScaleWithoutShaders is on), 0.5..1.0. 0 = chosen by GPU tier.").limitedBy(AvelConfig::limitRenderScale, "0 or 0.5 to 1", "0 or a number from 0.5 to 1");
    public static final AvelSetting<Boolean> ADAPTIVE_RENDER_SCALE = AvelSetting.flag("adaptiveRenderScale", false, "Lower the render scale when the frame rate falls below the target (see framePacingTargetFps) and raise it back up to renderScale when there is headroom. Applies with a pack, and without one when renderScaleWithoutShaders is on.");
    public static final AvelSetting<Integer> UPSCALER_SHARPNESS = AvelSetting.integer("upscalerSharpness", DEFAULT_UPSCALER_SHARPNESS, MIN_UPSCALER_SHARPNESS, MAX_UPSCALER_SHARPNESS, "Sharpening after upscaling, " + MIN_UPSCALER_SHARPNESS + ".." + MAX_UPSCALER_SHARPNESS + "; at render scale 1 only after temporal anti-aliasing, at 30%. 0 = off.");
    public static final AvelSetting<Boolean> RENDER_SCALE_WITHOUT_SHADERS = AvelSetting.flag("renderScaleWithoutShaders", false, "Without a shader pack, draw the world at renderScale and upscale it with FSR before the GUI. Off under Fabulous graphics. Minecraft 1.21.1 only.");
    public static final AvelSetting<Integer> SHADOW_CADENCE = AvelSetting.integer("shadowCadence", DEFAULT_SHADOW_CADENCE, "Render shadows every N frames, 1 = every frame. 0 = chosen by GPU tier.");
    public static final AvelSetting<Integer> SHADOW_DISTANCE = AvelSetting.integer("shadowDistance", TIER_DEFAULT_SHADOW_DISTANCE, "Shadow distance in chunks. 0 = chosen by GPU tier.");
    public static final AvelSetting<Boolean> SHADOW_REUSE = AvelSetting.flag("shadowReuse", true, "Cache terrain shadows and redraw only moving casters while the sun, the camera cell and blocks stay.");
    public static final AvelSetting<Integer> SHADOW_REUSE_FRAMES = AvelSetting.integer("shadowReuseFrames", DEFAULT_SHADOW_REUSE_FRAMES, MIN_SHADOW_REUSE_FRAMES, MAX_SHADOW_REUSE_FRAMES, "Most shadow frames in a row the terrain shadow cache is kept, " + MIN_SHADOW_REUSE_FRAMES + ".." + MAX_SHADOW_REUSE_FRAMES + "; bounds how long swaying leaves cast stale shadows.");
    public static final AvelSetting<Integer> SHADOW_BLOCK_ENTITY_DISTANCE = AvelSetting.integer("shadowBlockEntityDistance", DEFAULT_SHADOW_BLOCK_ENTITY_DISTANCE, MIN_SHADOW_BLOCK_ENTITY_DISTANCE, MAX_SHADOW_BLOCK_ENTITY_DISTANCE, "Block entities cast shadows within this many blocks of the camera, " + MIN_SHADOW_BLOCK_ENTITY_DISTANCE + ".." + MAX_SHADOW_BLOCK_ENTITY_DISTANCE + ", 0 = none; Flywheel instances (Create) beyond it are skipped on the GPU, mods without instancing redraw each one on the CPU for the shadow map.");
    public static final AvelSetting<Integer> SHADOW_ENTITY_DISTANCE = AvelSetting.integer("shadowEntityDistance", DEFAULT_SHADOW_ENTITY_DISTANCE, MIN_SHADOW_ENTITY_DISTANCE, MAX_SHADOW_ENTITY_DISTANCE, "Entities, players included, cast shadows within this many blocks of the camera, " + MIN_SHADOW_ENTITY_DISTANCE + ".." + MAX_SHADOW_ENTITY_DISTANCE + ", 0 = none.");
    public static final AvelSetting<Integer> SHADOW_ENTITY_CADENCE = AvelSetting.integer("shadowEntityCadence", MIN_SHADOW_ENTITY_CADENCE, MIN_SHADOW_ENTITY_CADENCE, MAX_SHADOW_ENTITY_CADENCE, "Redraw entity, block entity and mod (Flywheel) shadows every N shadow frames, " + MIN_SHADOW_ENTITY_CADENCE + ".." + MAX_SHADOW_ENTITY_CADENCE + "; your own player is redrawn every shadow frame. Needs shadowReuse.");
    public static final AvelSetting<Boolean> SHADOW_CHEAP_PLAYERS = AvelSetting.flag("shadowCheapPlayers", true, "Players cast their shadow from the body, cape and elytra only: armor, held items, Curios, heads and other accessory layers are skipped in the shadow pass. A Figura avatar model is kept.");
    public static final AvelSetting<Boolean> SHADOW_SECTION_CACHE = AvelSetting.flag("shadowSectionCache", true, "With Sodium: reuse the list of terrain sections found in the shadow frustum while the shadow view stays inside it and no section inside it was rebuilt or unloaded. false: collect it every shadow frame.");
    public static final AvelSetting<Boolean> TERRAIN_AXIS_SHORTCUTS = AvelSetting.flag("terrainAxisShortcuts", true, "Skip the square root and the divisions when a terrain quad normal or tangent points along one axis, which most block quads do. The result is bit-identical; false: compute every quad in full.");
    public static final AvelSetting<String> GPU_TIER = AvelSetting.name("gpuTier", "Force a GPU tier (" + tierNames() + "), null = detect automatically.");
    public static final AvelSetting<Boolean> SHOW_LOADING_PROGRESS = AvelSetting.flag("showLoadingProgress", true, "true: compile shaders in short steps between frames, the game stays smooth. false: load the whole pack at once, a short freeze and no progress bar.");
    public static final AvelSetting<Boolean> WARMUP_ON_WORLD_LOAD = AvelSetting.flag("warmupOnWorldLoad", true, "Compile the pack's shaders while the world-loading screen is shown, so the pack is ready when the world appears.");
    public static final AvelSetting<Boolean> FRAME_PACING_WITHOUT_SHADERS = AvelSetting.flag("framePacingWithoutShaders", true, "Apply the frame rate limits (adaptiveFramePacing, throttleInMenus, throttleInBackground) without a shader pack too.");
    public static final AvelSetting<Boolean> ADAPTIVE_FRAME_PACING = AvelSetting.flag("adaptiveFramePacing", true, "While a pack is active (or framePacingWithoutShaders is on), cap FPS at framePacingTargetFps.");
    public static final AvelSetting<Integer> FRAME_PACING_TARGET_FPS = AvelSetting.integer("framePacingTargetFps", BOOSTED_MONITOR_FRAME_PACING_TARGET, "Frame pacing target, " + MIN_FRAME_PACING_TARGET_FPS + ".." + MAX_FRAME_PACING_TARGET_FPS + ". 0 = monitor refresh rate, -1 = monitor refresh rate x1.5.").limitedBy(AvelConfig::normalizeFramePacingTarget, "-1, 0 or " + MIN_FRAME_PACING_TARGET_FPS + " to " + MAX_FRAME_PACING_TARGET_FPS, "-1, 0 or a whole number from " + MIN_FRAME_PACING_TARGET_FPS + " to " + MAX_FRAME_PACING_TARGET_FPS);
    public static final AvelSetting<Boolean> SPREAD_ENTITY_TICKS = AvelSetting.flag("spreadEntityTicks", false, "Spread the client ticks of all mobs across frames, not only ChaosLib mobs.");
    public static final AvelSetting<Boolean> TEXT_MESH_CACHE = AvelSetting.flag("textMeshCache", true, "Cache the glyph geometry of sign text, name tags and text displays and replay it with the current pose and light. Obfuscated and changing text is drawn normally. Minecraft 1.21.1 only.");
    public static final AvelSetting<Boolean> FLYWHEEL_BACKEND_RESELECT = AvelSetting.flag("flywheelBackendReselect", true, "With Flywheel: when a pack finishes loading and the backend chosen in the Flywheel config (avel:flywheel_instancing) was refused earlier because the pack was not ready, apply it again once, as /flywheel backend does.");
    public static final AvelSetting<Boolean> FAR_OPAQUE_LEAVES = AvelSetting.flag("farOpaqueLeaves", false, "With Sodium: mesh leaves farther than farLeavesDistance as solid blocks, without transparent holes and without faces between neighbouring leaves. Minecraft 1.21.1 only.");
    public static final AvelSetting<Integer> FAR_LEAVES_DISTANCE = AvelSetting.integer("farLeavesDistance", DEFAULT_FAR_LEAVES_DISTANCE, MIN_FAR_LEAVES_DISTANCE, MAX_FAR_LEAVES_DISTANCE, "Distance in blocks from which leaves are drawn solid, " + MIN_FAR_LEAVES_DISTANCE + ".." + MAX_FAR_LEAVES_DISTANCE + ".");
    public static final AvelSetting<Boolean> MENU_THROTTLING = AvelSetting.flag("throttleInMenus", true, "With a shader pack (or framePacingWithoutShaders): limit FPS to menuFps on pause and while loading.");
    public static final AvelSetting<Boolean> BACKGROUND_THROTTLING = AvelSetting.flag("throttleInBackground", true, "With a shader pack (or framePacingWithoutShaders): limit FPS to backgroundFps while the window is unfocused; skip drawing the world while minimized.");
    public static final AvelSetting<Integer> MENU_FPS = AvelSetting.integer("menuFps", DEFAULT_MENU_FPS, MIN_MENU_FPS, MAX_MENU_FPS, "FPS in menus and on pause, " + MIN_MENU_FPS + ".." + MAX_MENU_FPS + ".");
    public static final AvelSetting<Integer> BACKGROUND_FPS = AvelSetting.integer("backgroundFps", DEFAULT_BACKGROUND_FPS, MIN_BACKGROUND_FPS, MAX_BACKGROUND_FPS, "FPS while the window is unfocused or minimized, " + MIN_BACKGROUND_FPS + ".." + MAX_BACKGROUND_FPS + ".");
    public static final AvelSetting<Boolean> DISTANT_HORIZONS_SHADOWS = AvelSetting.flag("distantHorizonsShadows", true, "With a shader pack and Distant Horizons: LODs cast shadows.");
    public static final AvelSetting<Boolean> DISTANT_HORIZONS_TRANSLUCENT = AvelSetting.flag("distantHorizonsTranslucent", true, "With a shader pack and Distant Horizons: draw LOD water as translucent; off draws it opaque.");
    public static final AvelSetting<Boolean> PROFILER_OVERLAY = AvelSetting.flag("profilerOverlay", false, "Show the profiler overlay.");
    public static final int FPS_PROFILER_OVERLAY = 0;
    public static final int COMPACT_PROFILER_OVERLAY = 1;
    public static final int DETAILED_PROFILER_OVERLAY = 2;
    public static final AvelSetting<Integer> PROFILER_OVERLAY_MODE = AvelSetting.integer("profilerOverlayMode", DETAILED_PROFILER_OVERLAY, FPS_PROFILER_OVERLAY, DETAILED_PROFILER_OVERLAY, "What the profiler overlay shows. 0: FPS only. 1: FPS with GPU and CPU frame time. 2: GPU and CPU time per shader pass.");
    public static final AvelSetting<Boolean> MENU_FOLLOWS_CURSOR = AvelSetting.flag("menuFollowsCursor", true, "Shader pack menu backgrounds react to the mouse cursor.");
    public static final AvelSetting<Boolean> DUMP_SHADERS = AvelSetting.flag("dumpShaders", false, "Write every shader as compiled to shaderpacks/avsl_dump/<pack>/, for pack authors.");
    public static final AvelSetting<Boolean> FULL_BARRIERS = AvelSetting.flag("fullBarriers", false, "Wait for all earlier GPU work before every pack pass instead of only the dependencies the frame graph found, for pack authors chasing a missing barrier. Slow.");
    public static final AvelSetting<Boolean> WATCH_PACK = AvelSetting.flag("watchPack", true, "Reload the selected pack when its files or its option file change on disk, for pack authors.");
    public static final AvelSetting<Boolean> MOD_OVERRIDES_ENABLED = AvelSetting.flag("modOverrides", true, "Allow mods to change the sky, fog, programs and passes through the Avel API.");
    public static final AvelSetting<Set<String>> BLOCKED_OWNERS = AvelSetting.names("blockedOwners", "Mod ids whose overrides are ignored completely.");
    public static final AvelSetting<Map<String, Set<String>>> BLOCKED_TARGET_KEYS_BY_OWNER = AvelSetting.namesByOwner("blockedOverrides", "Single overrides ignored per mod id: {\"modid\": [\"target\", ...]}.");
    public static final AvelSetting<Set<String>> ENABLED_EXAMPLES = AvelSetting.names("examples", "Enabled API examples by id (Mod Overrides -> Example API).");
    public static final AvelSetting<Set<String>> COLLAPSED_OVERRIDE_SECTIONS = AvelSetting.names("collapsedOverrideSections", "Mod Overrides sections the user collapsed: mod ids and example_api.");
    public static final AvelSetting<String> COLOR_BLINDNESS = AvelSetting.name("colorBlindness", "Red-green color blindness type measured by the calibration (Special Features): protan, deutan or null; legacy tritan is read as colorBlindnessBlueYellow.");
    public static final AvelSetting<Float> COLOR_BLINDNESS_SEVERITY = AvelSetting.decimal("colorBlindnessSeverity", 0.0f, 0.0f, 1.0f, "Measured red-green severity of colorBlindness, 0..1 (1 = dichromacy).");
    public static final AvelSetting<Float> COLOR_BLINDNESS_BLUE_YELLOW = AvelSetting.decimal("colorBlindnessBlueYellow", 0.0f, 0.0f, 1.0f, "Measured blue-yellow (S cone) severity, 0..1 (1 = tritanopia); combines with colorBlindness.");
    public static final AvelSetting<Float> COLOR_CORRECTION_STRENGTH = AvelSetting.decimal("colorCorrectionStrength", AvelColorProfile.DEFAULT_STRENGTH, 0.0f, AvelColorProfile.MAX_STRENGTH, "Color correction strength, 0..2.");
    public static final AvelSetting<Boolean> COLOR_CORRECTION_ENABLED = AvelSetting.flag("colorCorrectionEnabled", true, "Apply the calibrated color correction to the whole screen.");
    public static final AvelSetting<Boolean> FLASH_PROTECTION = AvelSetting.flag("flashProtection", false, "Limit how fast parts of the world view may brighten, so flashes and strobing stay soft.");
    public static final AvelSetting<Integer> BRIGHTNESS_LIMIT = AvelSetting.integer("brightnessLimit", MAX_BRIGHTNESS_LIMIT, MIN_BRIGHTNESS_LIMIT, MAX_BRIGHTNESS_LIMIT, "Brightest the world view may get, " + MIN_BRIGHTNESS_LIMIT + ".." + MAX_BRIGHTNESS_LIMIT + " percent; " + MAX_BRIGHTNESS_LIMIT + " = no limit.");
    public static final AvelSetting<Boolean> MENU_BUTTON_VISIBLE = AvelSetting.flag("menuButton", true, "Without Sodium: show the Avel button on the pause and title screens.");
    public static final AvelSetting<String> PAUSE_BUTTON_ANCHOR = AvelSetting.name("pauseButtonAnchor", "Pause screen widget (translation key) the Avel button is placed next to, \"screen\" = screen center, null = placed automatically.");
    public static final AvelSetting<Integer> PAUSE_BUTTON_OFFSET_X = AvelSetting.integer("pauseButtonOffsetX", 0, "Avel button left edge on the pause screen, GUI pixels from the anchor's left edge.");
    public static final AvelSetting<Integer> PAUSE_BUTTON_OFFSET_Y = AvelSetting.integer("pauseButtonOffsetY", 0, "Avel button top edge on the pause screen, GUI pixels from the anchor's top edge.");
    public static final AvelSetting<String> TITLE_BUTTON_ANCHOR = AvelSetting.name("titleButtonAnchor", "Title screen widget (translation key) the Avel button is placed next to, \"screen\" = screen center, null = placed automatically.");
    public static final AvelSetting<Integer> TITLE_BUTTON_OFFSET_X = AvelSetting.integer("titleButtonOffsetX", 0, "Avel button left edge on the title screen, GUI pixels from the anchor's left edge.");
    public static final AvelSetting<Integer> TITLE_BUTTON_OFFSET_Y = AvelSetting.integer("titleButtonOffsetY", 0, "Avel button top edge on the title screen, GUI pixels from the anchor's top edge.");

    private static final List<AvelSettingGroup> GROUPS = List.of(
            new AvelSettingGroup("shaders", "Shader pack selection and loading.", SHADERS_ENABLED, PACK_NAME, SHOW_LOADING_PROGRESS, WARMUP_ON_WORLD_LOAD, WATCH_PACK, DUMP_SHADERS, FULL_BARRIERS),
            new AvelSettingGroup("rendering", "Resolution, upscaling and terrain drawing.", RENDER_SCALE, ADAPTIVE_RENDER_SCALE, UPSCALER_SHARPNESS, RENDER_SCALE_WITHOUT_SHADERS, GPU_TIER, TEXT_MESH_CACHE, TERRAIN_AXIS_SHORTCUTS, FAR_OPAQUE_LEAVES, FAR_LEAVES_DISTANCE),
            new AvelSettingGroup("shadows", "Shadow map cost.", SHADOW_CADENCE, SHADOW_DISTANCE, SHADOW_REUSE, SHADOW_REUSE_FRAMES, SHADOW_BLOCK_ENTITY_DISTANCE, SHADOW_ENTITY_DISTANCE, SHADOW_ENTITY_CADENCE, SHADOW_CHEAP_PLAYERS, SHADOW_SECTION_CACHE),
            new AvelSettingGroup("framePacing", "Frame rate limits.", FRAME_PACING_WITHOUT_SHADERS, ADAPTIVE_FRAME_PACING, FRAME_PACING_TARGET_FPS, MENU_THROTTLING, MENU_FPS, BACKGROUND_THROTTLING, BACKGROUND_FPS, SPREAD_ENTITY_TICKS),
            new AvelSettingGroup("compat", "Other mods.", DISTANT_HORIZONS_SHADOWS, DISTANT_HORIZONS_TRANSLUCENT, FLYWHEEL_BACKEND_RESELECT),
            new AvelSettingGroup("profiler", "Profiler overlay.", PROFILER_OVERLAY, PROFILER_OVERLAY_MODE),
            new AvelSettingGroup("overrides", "Mod overrides and API examples.", MOD_OVERRIDES_ENABLED, BLOCKED_OWNERS, BLOCKED_TARGET_KEYS_BY_OWNER, ENABLED_EXAMPLES, COLLAPSED_OVERRIDE_SECTIONS),
            new AvelSettingGroup("accessibility", "Color correction and flash protection.", COLOR_BLINDNESS, COLOR_BLINDNESS_SEVERITY, COLOR_BLINDNESS_BLUE_YELLOW, COLOR_CORRECTION_STRENGTH, COLOR_CORRECTION_ENABLED, FLASH_PROTECTION, BRIGHTNESS_LIMIT),
            new AvelSettingGroup("menu", "Menus and the Avel button.", MENU_FOLLOWS_CURSOR, MENU_BUTTON_VISIBLE, PAUSE_BUTTON_ANCHOR, PAUSE_BUTTON_OFFSET_X, PAUSE_BUTTON_OFFSET_Y, TITLE_BUTTON_ANCHOR, TITLE_BUTTON_OFFSET_X, TITLE_BUTTON_OFFSET_Y));

    private final AvelConfigFile file;

    private AvelConfig(Path directory) {
        this.file = new AvelConfigFile(directory.resolve(CLIENT_FILE), directory.resolve(LEGACY_CLIENT_FILE), "Avel client settings. Changes apply without a restart; comments and unknown keys are not kept.", GROUPS, AvelConfig::upgradeLegacy);
    }

    public static AvelConfig load(Path directory) {
        AvelConfig config = new AvelConfig(directory);
        config.file.load();
        return config;
    }

    public void save() {
        this.file.save();
    }

    /** Applies edits made to the file outside the game on the owner thread; the listener gets the settings that changed. */
    public void watch(Executor owner, Consumer<Set<AvelSetting<?>>> changed) {
        this.file.watch(owner, changed);
    }

    public <T> T get(AvelSetting<T> setting) {
        return this.file.get(setting);
    }

    public <T> boolean set(AvelSetting<T> setting, T value) {
        return this.file.set(setting, value);
    }

    public float effectiveRenderScale(AvelGpuTier tier) {
        float renderScale = get(RENDER_SCALE);
        float scale = renderScale > TIER_DEFAULT_RENDER_SCALE ? renderScale : tier.defaultRenderScale();
        return Mth.clamp(scale, MIN_RENDER_SCALE, MAX_RENDER_SCALE);
    }

    public int effectiveShadowCadence(AvelGpuTier tier) {
        int shadowCadence = get(SHADOW_CADENCE);
        int cadence = shadowCadence > TIER_DEFAULT_SHADOW_CADENCE ? shadowCadence : tier.defaultShadowCadence();
        return Math.max(MIN_SHADOW_CADENCE, cadence);
    }

    public int effectiveShadowDistance(AvelGpuTier tier) {
        int shadowDistance = get(SHADOW_DISTANCE);
        return shadowDistance > TIER_DEFAULT_SHADOW_DISTANCE ? shadowDistance : tier.defaultShadowRenderDistanceChunks();
    }

    private static float limitRenderScale(float renderScale) {
        return renderScale <= TIER_DEFAULT_RENDER_SCALE ? TIER_DEFAULT_RENDER_SCALE : Mth.clamp(renderScale, MIN_RENDER_SCALE, MAX_RENDER_SCALE);
    }

    private static int normalizeFramePacingTarget(int targetFps) {
        if (targetFps < MONITOR_FRAME_PACING_TARGET) return BOOSTED_MONITOR_FRAME_PACING_TARGET;
        if (targetFps == MONITOR_FRAME_PACING_TARGET) return MONITOR_FRAME_PACING_TARGET;
        return Mth.clamp(targetFps, MIN_FRAME_PACING_TARGET_FPS, MAX_FRAME_PACING_TARGET_FPS);
    }

    private static void upgradeLegacy(Map<String, Object> flat) {
        flat.putIfAbsent(SHADERS_ENABLED.key(), flat.get(PACK_NAME.key()) != null);
    }

    private static String tierNames() {
        StringBuilder names = new StringBuilder();
        for (AvelGpuTier tier : AvelGpuTier.values()) names.append(names.isEmpty() ? "" : ", ").append(tier.name());
        return names.toString();
    }
}
