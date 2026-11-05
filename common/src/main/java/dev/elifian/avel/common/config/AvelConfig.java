package dev.elifian.avel.common.config;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.stream.JsonReader;
import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.features.colorblindness.AvelColorProfile;
import dev.elifian.avel.common.runtime.AvelGpuTier;
import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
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

    private static final Gson GSON = new Gson();
    private static final String CLIENT_FILE = "avel-client.json5";
    private static final String BACKUP_SUFFIX = ".bak";
    private static final String TEMPORARY_SUFFIX = ".tmp";
    public static final float MIN_RENDER_SCALE = 0.5f;
    private static final float MAX_RENDER_SCALE = 1.0f;
    private static final int MIN_SHADOW_CADENCE = 1;

    public static final AvelSetting<Boolean> SHADERS_ENABLED = AvelSetting.flag("enabled", true, "Shaders on (true) or off (false).");
    public static final AvelSetting<String> PACK_NAME = AvelSetting.name("pack", "Selected shader pack: file or folder name in shaderpacks/, null for none.").normalizedBy(name -> name == null || name.isEmpty() ? null : name);
    public static final AvelSetting<Float> RENDER_SCALE = AvelSetting.decimal("renderScale", DEFAULT_RENDER_SCALE, "Resolution scale of the pack's buffers (and of the world without shaders when renderScaleWithoutShaders is on), 0.5..1.0. 0 = chosen by GPU tier.");
    public static final AvelSetting<Boolean> ADAPTIVE_RENDER_SCALE = AvelSetting.flag("adaptiveRenderScale", false, "Lower the render scale when the frame rate falls below the target (see framePacingTargetFps) and raise it back up to renderScale when there is headroom. Applies with a pack, and without one when renderScaleWithoutShaders is on.");
    public static final AvelSetting<Integer> UPSCALER_SHARPNESS = AvelSetting.integer("upscalerSharpness", DEFAULT_UPSCALER_SHARPNESS, MIN_UPSCALER_SHARPNESS, MAX_UPSCALER_SHARPNESS, "Sharpening after upscaling (render scale below 100%), " + MIN_UPSCALER_SHARPNESS + ".." + MAX_UPSCALER_SHARPNESS + ".");
    public static final AvelSetting<Boolean> RENDER_SCALE_WITHOUT_SHADERS = AvelSetting.flag("renderScaleWithoutShaders", false, "Without a shader pack, draw the world at renderScale and upscale it with FSR before the GUI. Off under Fabulous graphics.");
    public static final AvelSetting<Integer> SHADOW_CADENCE = AvelSetting.integer("shadowCadence", DEFAULT_SHADOW_CADENCE, "Render shadows every N frames, 1 = every frame. 0 = chosen by GPU tier.");
    public static final AvelSetting<Integer> SHADOW_DISTANCE = AvelSetting.integer("shadowDistance", TIER_DEFAULT_SHADOW_DISTANCE, "Shadow distance in chunks. 0 = chosen by GPU tier.");
    public static final AvelSetting<Boolean> SHADOW_REUSE = AvelSetting.flag("shadowReuse", true, "Cache terrain shadows and redraw only moving casters while the sun, the camera cell and blocks stay.");
    public static final AvelSetting<Integer> SHADOW_REUSE_FRAMES = AvelSetting.integer("shadowReuseFrames", DEFAULT_SHADOW_REUSE_FRAMES, MIN_SHADOW_REUSE_FRAMES, MAX_SHADOW_REUSE_FRAMES, "Most shadow frames in a row the terrain shadow cache is kept, " + MIN_SHADOW_REUSE_FRAMES + ".." + MAX_SHADOW_REUSE_FRAMES + "; bounds how long swaying leaves cast stale shadows.");
    public static final AvelSetting<Integer> SHADOW_BLOCK_ENTITY_DISTANCE = AvelSetting.integer("shadowBlockEntityDistance", DEFAULT_SHADOW_BLOCK_ENTITY_DISTANCE, MIN_SHADOW_BLOCK_ENTITY_DISTANCE, MAX_SHADOW_BLOCK_ENTITY_DISTANCE, "Block entities cast shadows within this many blocks of the camera, " + MIN_SHADOW_BLOCK_ENTITY_DISTANCE + ".." + MAX_SHADOW_BLOCK_ENTITY_DISTANCE + ", 0 = none; Flywheel instances (Create) beyond it are skipped on the GPU, mods without instancing redraw each one on the CPU for the shadow map.");
    public static final AvelSetting<Integer> SHADOW_ENTITY_DISTANCE = AvelSetting.integer("shadowEntityDistance", DEFAULT_SHADOW_ENTITY_DISTANCE, MIN_SHADOW_ENTITY_DISTANCE, MAX_SHADOW_ENTITY_DISTANCE, "Entities, players included, cast shadows within this many blocks of the camera, " + MIN_SHADOW_ENTITY_DISTANCE + ".." + MAX_SHADOW_ENTITY_DISTANCE + ", 0 = none.");
    public static final AvelSetting<Integer> SHADOW_ENTITY_CADENCE = AvelSetting.integer("shadowEntityCadence", MIN_SHADOW_ENTITY_CADENCE, MIN_SHADOW_ENTITY_CADENCE, MAX_SHADOW_ENTITY_CADENCE, "Redraw entity, block entity and mod (Flywheel) shadows every N shadow frames, " + MIN_SHADOW_ENTITY_CADENCE + ".." + MAX_SHADOW_ENTITY_CADENCE + "; your own player is redrawn every shadow frame. Needs shadowReuse.");
    public static final AvelSetting<String> GPU_TIER = AvelSetting.name("gpuTier", "Force a GPU tier (" + tierNames() + "), null = detect automatically.");
    public static final AvelSetting<Boolean> SHOW_LOADING_PROGRESS = AvelSetting.flag("showLoadingProgress", true, "true: compile shaders in short steps between frames, the game stays smooth. false: load the whole pack at once, a short freeze and no progress bar.");
    public static final AvelSetting<Boolean> WARMUP_ON_WORLD_LOAD = AvelSetting.flag("warmupOnWorldLoad", true, "Compile the pack's shaders while the world-loading screen is shown, so the pack is ready when the world appears.");
    public static final AvelSetting<Boolean> ADAPTIVE_FRAME_PACING = AvelSetting.flag("adaptiveFramePacing", true, "While a pack is active, cap FPS at framePacingTargetFps.");
    public static final AvelSetting<Integer> FRAME_PACING_TARGET_FPS = AvelSetting.integer("framePacingTargetFps", BOOSTED_MONITOR_FRAME_PACING_TARGET, "Frame pacing target, " + MIN_FRAME_PACING_TARGET_FPS + ".." + MAX_FRAME_PACING_TARGET_FPS + ". 0 = monitor refresh rate, -1 = monitor refresh rate x1.5.").normalizedBy(AvelConfig::normalizeFramePacingTarget);
    public static final AvelSetting<Boolean> SPREAD_ENTITY_TICKS = AvelSetting.flag("spreadEntityTicks", false, "Spread the client ticks of all mobs across frames, not only ChaosLib mobs.");
    public static final AvelSetting<Boolean> TEXT_MESH_CACHE = AvelSetting.flag("textMeshCache", true, "Cache the glyph geometry of sign text, name tags and text displays and replay it with the current pose and light. Obfuscated and changing text is drawn normally.");
    public static final AvelSetting<Boolean> FAR_OPAQUE_LEAVES = AvelSetting.flag("farOpaqueLeaves", false, "With Sodium: mesh leaves farther than farLeavesDistance as solid blocks, without transparent holes and without faces between neighbouring leaves.");
    public static final AvelSetting<Integer> FAR_LEAVES_DISTANCE = AvelSetting.integer("farLeavesDistance", DEFAULT_FAR_LEAVES_DISTANCE, MIN_FAR_LEAVES_DISTANCE, MAX_FAR_LEAVES_DISTANCE, "Distance in blocks from which leaves are drawn solid, " + MIN_FAR_LEAVES_DISTANCE + ".." + MAX_FAR_LEAVES_DISTANCE + ".");
    public static final AvelSetting<Boolean> MENU_THROTTLING = AvelSetting.flag("throttleInMenus", true, "With a shader pack: limit FPS to menuFps on pause and while loading.");
    public static final AvelSetting<Boolean> BACKGROUND_THROTTLING = AvelSetting.flag("throttleInBackground", true, "With a shader pack: limit FPS to backgroundFps while the window is unfocused; skip drawing the world while minimized.");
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
    public static final AvelSetting<Boolean> WATCH_PACK = AvelSetting.flag("watchPack", true, "Reload the selected pack when its files or its option file change on disk, for pack authors.");
    public static final AvelSetting<Boolean> MOD_OVERRIDES_ENABLED = AvelSetting.flag("modOverrides", true, "Allow mods to change the sky, fog, programs and passes through the Avel API.");
    public static final AvelSetting<Set<String>> BLOCKED_OWNERS = AvelSetting.names("blockedOwners", "Mod ids whose overrides are ignored completely.");
    public static final AvelSetting<Map<String, Set<String>>> BLOCKED_TARGET_KEYS_BY_OWNER = AvelSetting.namesByOwner("blockedOverrides", "Single overrides ignored per mod id: {\"modid\": [\"target\", ...]}.");
    public static final AvelSetting<Set<String>> ENABLED_EXAMPLES = AvelSetting.names("examples", "Enabled API examples by id (Mod Overrides -> Example API).");
    public static final AvelSetting<Set<String>> COLLAPSED_OVERRIDE_SECTIONS = AvelSetting.names("collapsedOverrideSections", "Mod Overrides sections the user collapsed: mod ids and example_api.");
    public static final AvelSetting<String> COLOR_BLINDNESS = AvelSetting.name("colorBlindness", "Red-green color blindness type measured by the calibration (Special Features): protan, deutan or null; legacy tritan is read as colorBlindnessBlueYellow.");
    public static final AvelSetting<Float> COLOR_BLINDNESS_SEVERITY = AvelSetting.decimal("colorBlindnessSeverity", 0.0f, "Measured red-green severity of colorBlindness, 0..1 (1 = dichromacy).").normalizedBy(value -> Mth.clamp(value, 0.0f, 1.0f));
    public static final AvelSetting<Float> COLOR_BLINDNESS_BLUE_YELLOW = AvelSetting.decimal("colorBlindnessBlueYellow", 0.0f, "Measured blue-yellow (S cone) severity, 0..1 (1 = tritanopia); combines with colorBlindness.").normalizedBy(value -> Mth.clamp(value, 0.0f, 1.0f));
    public static final AvelSetting<String> COLOR_CORRECTION = AvelSetting.name("colorCorrection", "How lost color contrast is shown: lightness, color or both.");
    public static final AvelSetting<Float> COLOR_CORRECTION_STRENGTH = AvelSetting.decimal("colorCorrectionStrength", AvelColorProfile.DEFAULT_STRENGTH, "Color correction strength, 0..2.").normalizedBy(value -> Mth.clamp(value, 0.0f, AvelColorProfile.MAX_STRENGTH));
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

    private static final List<AvelSetting<?>> SETTINGS = List.of(SHADERS_ENABLED, PACK_NAME, RENDER_SCALE, ADAPTIVE_RENDER_SCALE, UPSCALER_SHARPNESS, RENDER_SCALE_WITHOUT_SHADERS, SHADOW_CADENCE, SHADOW_DISTANCE, SHADOW_REUSE, SHADOW_REUSE_FRAMES, SHADOW_BLOCK_ENTITY_DISTANCE, SHADOW_ENTITY_DISTANCE, SHADOW_ENTITY_CADENCE, GPU_TIER, SHOW_LOADING_PROGRESS, WARMUP_ON_WORLD_LOAD, ADAPTIVE_FRAME_PACING, FRAME_PACING_TARGET_FPS, MENU_THROTTLING, MENU_FPS, BACKGROUND_THROTTLING, BACKGROUND_FPS, SPREAD_ENTITY_TICKS, TEXT_MESH_CACHE, FAR_OPAQUE_LEAVES, FAR_LEAVES_DISTANCE, DISTANT_HORIZONS_SHADOWS, DISTANT_HORIZONS_TRANSLUCENT, PROFILER_OVERLAY, PROFILER_OVERLAY_MODE, MENU_FOLLOWS_CURSOR, DUMP_SHADERS, WATCH_PACK, MOD_OVERRIDES_ENABLED, BLOCKED_OWNERS, BLOCKED_TARGET_KEYS_BY_OWNER, ENABLED_EXAMPLES, COLLAPSED_OVERRIDE_SECTIONS, COLOR_BLINDNESS, COLOR_BLINDNESS_SEVERITY, COLOR_BLINDNESS_BLUE_YELLOW, COLOR_CORRECTION, COLOR_CORRECTION_STRENGTH, COLOR_CORRECTION_ENABLED, FLASH_PROTECTION, BRIGHTNESS_LIMIT, MENU_BUTTON_VISIBLE, PAUSE_BUTTON_ANCHOR, PAUSE_BUTTON_OFFSET_X, PAUSE_BUTTON_OFFSET_Y, TITLE_BUTTON_ANCHOR, TITLE_BUTTON_OFFSET_X, TITLE_BUTTON_OFFSET_Y);

    private final Map<AvelSetting<?>, Object> values = new HashMap<>();

    public static AvelConfig load(Path directory) {
        AvelConfig config = new AvelConfig();
        config.readFrom(readObject(directory.resolve(CLIENT_FILE)));
        config.save(directory);
        return config;
    }

    public void save(Path directory) {
        StringBuilder text = new StringBuilder("// Avel settings: shader pack, rendering, profiler, frame pacing, mod overrides.\n{\n");
        for (int index = 0; index < SETTINGS.size(); index++) {
            AvelSetting<?> setting = SETTINGS.get(index);
            text.append("    // ")
                    .append(setting.comment())
                    .append('\n')
                    .append("    ")
                    .append(setting.key())
                    .append(": ")
                    .append(GSON.toJson(written(setting)))
                    .append(index + 1 < SETTINGS.size() ? ",\n" : "\n");
        }
        text.append("}\n");
        Path file = directory.resolve(CLIENT_FILE);
        try {
            Files.createDirectories(file.getParent());
            Path temporary = file.resolveSibling(file.getFileName() + TEMPORARY_SUFFIX);
            Files.writeString(temporary, text, StandardCharsets.UTF_8);
            replaceAtomically(temporary, file);
        } catch (IOException exception) {
            Avel.LOGGER.error("Cannot write {}", file, exception);
        }
    }

    @SuppressWarnings("unchecked")
    public <T> T get(AvelSetting<T> setting) {
        return this.values.containsKey(setting) ? (T) this.values.get(setting) : setting.defaultValue();
    }

    public <T> boolean set(AvelSetting<T> setting, T value) {
        T normalized = setting.normalize(value);
        if (Objects.equals(get(setting), normalized)) return false;
        this.values.put(setting, normalized);
        return true;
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

    private void readFrom(JsonObject json) {
        for (AvelSetting<?> setting : SETTINGS) {
            if (json.has(setting.key())) read(setting, json.get(setting.key()));
        }
        if (!json.has(SHADERS_ENABLED.key())) set(SHADERS_ENABLED, get(PACK_NAME) != null);
    }

    private <T> void read(AvelSetting<T> setting, JsonElement json) {
        set(setting, setting.read(json));
    }

    private <T> JsonElement written(AvelSetting<T> setting) {
        return setting.write(get(setting));
    }

    private static int normalizeFramePacingTarget(int targetFps) {
        if (targetFps < MONITOR_FRAME_PACING_TARGET) return BOOSTED_MONITOR_FRAME_PACING_TARGET;
        if (targetFps == MONITOR_FRAME_PACING_TARGET) return MONITOR_FRAME_PACING_TARGET;
        return Mth.clamp(targetFps, MIN_FRAME_PACING_TARGET_FPS, MAX_FRAME_PACING_TARGET_FPS);
    }

    private static JsonObject readObject(Path file) {
        if (!Files.isRegularFile(file)) return new JsonObject();
        try (JsonReader reader = new JsonReader(new StringReader(Files.readString(file, StandardCharsets.UTF_8)))) {
            reader.setLenient(true);
            JsonElement element = JsonParser.parseReader(reader);
            if (element.isJsonObject()) return element.getAsJsonObject();
            throw new IllegalStateException("not a JSON object");
        } catch (IOException | RuntimeException exception) {
            Path backup = file.resolveSibling(file.getFileName() + BACKUP_SUFFIX);
            Avel.LOGGER.error("Unreadable {}, using defaults and keeping the old file as {}", file, backup, exception);
            keepBackup(file, backup);
            return new JsonObject();
        }
    }

    private static void keepBackup(Path file, Path backup) {
        try {
            Files.move(file, backup, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException exception) {
            Avel.LOGGER.error("Cannot back up {}", file, exception);
        }
    }

    private static void replaceAtomically(Path temporary, Path file) throws IOException {
        try {
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException exception) {
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static String tierNames() {
        StringBuilder names = new StringBuilder();
        for (AvelGpuTier tier : AvelGpuTier.values()) names.append(names.isEmpty() ? "" : ", ").append(tier.name());
        return names.toString();
    }
}
