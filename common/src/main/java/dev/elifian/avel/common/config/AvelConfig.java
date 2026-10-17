package dev.elifian.avel.common.config;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.stream.JsonReader;
import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.runtime.AvelGpuTier;
import dev.elifian.avel.common.features.colorblindness.AvelColorProfile;
import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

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

    private static final Gson GSON = new Gson();
    private static final String CLIENT_FILE = "avel-client.json5";
    private static final float MIN_RENDER_SCALE = 0.5f;
    private static final float MAX_RENDER_SCALE = 1.0f;
    private static final int MIN_SHADOW_CADENCE = 1;

    public static final AvelSetting<Boolean> SHADERS_ENABLED = AvelSetting.flag("enabled", true, "Shaders on (true) or off (false).");
    public static final AvelSetting<String> PACK_NAME = AvelSetting.name("pack",
            "Selected shader pack: file or folder name in shaderpacks/, null for none.")
            .normalizedBy(name -> name == null || name.isEmpty() ? null : name);
    public static final AvelSetting<Float> RENDER_SCALE = AvelSetting.decimal("renderScale", DEFAULT_RENDER_SCALE, "Resolution scale of the pack's buffers, 0.5..1.0. 0 = chosen by GPU tier.");
    public static final AvelSetting<Integer> UPSCALER_SHARPNESS = AvelSetting.integer("upscalerSharpness",
            DEFAULT_UPSCALER_SHARPNESS, MIN_UPSCALER_SHARPNESS, MAX_UPSCALER_SHARPNESS,
            "Sharpening after upscaling (render scale below 100%), " + MIN_UPSCALER_SHARPNESS + ".."
                    + MAX_UPSCALER_SHARPNESS + ".");
    public static final AvelSetting<Integer> SHADOW_CADENCE = AvelSetting.integer("shadowCadence", DEFAULT_SHADOW_CADENCE, "Render shadows every N frames, 1 = every frame. 0 = chosen by GPU tier.");
    public static final AvelSetting<Integer> SHADOW_DISTANCE = AvelSetting.integer("shadowDistance", TIER_DEFAULT_SHADOW_DISTANCE, "Shadow distance in chunks. 0 = chosen by GPU tier.");
    public static final AvelSetting<Boolean> SHADOW_REUSE = AvelSetting.flag("shadowReuse", true, "Cache terrain shadows and redraw only moving casters while the sun, the camera cell and blocks stay.");
    public static final AvelSetting<Integer> SHADOW_REUSE_FRAMES = AvelSetting.integer("shadowReuseFrames",
            DEFAULT_SHADOW_REUSE_FRAMES, MIN_SHADOW_REUSE_FRAMES, MAX_SHADOW_REUSE_FRAMES,
            "Most shadow frames in a row the terrain shadow cache is kept, " + MIN_SHADOW_REUSE_FRAMES + ".."
                    + MAX_SHADOW_REUSE_FRAMES + "; bounds how long swaying leaves cast stale shadows.");
    public static final AvelSetting<String> GPU_TIER = AvelSetting.name("gpuTier", "Force a GPU tier (" + tierNames() + "), null = detect automatically.");
    public static final AvelSetting<Boolean> SHOW_LOADING_PROGRESS = AvelSetting.flag("showLoadingProgress", true,
            "true: compile shaders in short steps between frames, the game stays smooth. false: load the whole pack at "
            + "once, a short freeze and no progress bar.");
    public static final AvelSetting<Boolean> WARMUP_ON_WORLD_LOAD = AvelSetting.flag("warmupOnWorldLoad", true,
            "Compile the pack's shaders while the world-loading screen is shown, so the pack is ready when the world "
            + "appears.");
    public static final AvelSetting<Boolean> ADAPTIVE_FRAME_PACING = AvelSetting.flag("adaptiveFramePacing", true, "While a pack is active, cap FPS at framePacingTargetFps.");
    public static final AvelSetting<Integer> FRAME_PACING_TARGET_FPS = AvelSetting.integer("framePacingTargetFps",
            BOOSTED_MONITOR_FRAME_PACING_TARGET, "Frame pacing target, " + MIN_FRAME_PACING_TARGET_FPS + ".."
                    + MAX_FRAME_PACING_TARGET_FPS + ". 0 = monitor refresh rate, -1 = monitor refresh rate x1.5.")
            .normalizedBy(AvelConfig::normalizeFramePacingTarget);
    public static final AvelSetting<Boolean> SPREAD_ENTITY_TICKS = AvelSetting.flag("spreadEntityTicks", false, "Spread the client ticks of all mobs across frames, not only ChaosLib mobs.");
    public static final AvelSetting<Boolean> MENU_THROTTLING = AvelSetting.flag("throttleInMenus", true, "Limit FPS to menuFps on pause and while loading.");
    public static final AvelSetting<Boolean> BACKGROUND_THROTTLING = AvelSetting.flag("throttleInBackground", true, "Limit FPS to backgroundFps while the window is unfocused; skip drawing the world while minimized.");
    public static final AvelSetting<Integer> MENU_FPS = AvelSetting.integer("menuFps", DEFAULT_MENU_FPS, MIN_MENU_FPS, MAX_MENU_FPS, "FPS in menus and on pause, " + MIN_MENU_FPS + ".." + MAX_MENU_FPS + ".");
    public static final AvelSetting<Integer> BACKGROUND_FPS = AvelSetting.integer("backgroundFps",
            DEFAULT_BACKGROUND_FPS, MIN_BACKGROUND_FPS, MAX_BACKGROUND_FPS,
            "FPS while the window is unfocused or minimized, "
                    + MIN_BACKGROUND_FPS + ".." + MAX_BACKGROUND_FPS + ".");
    public static final AvelSetting<Boolean> DISTANT_HORIZONS_SHADOWS =
            AvelSetting.flag("distantHorizonsShadows", true,
            "With a shader pack and Distant Horizons: LODs cast shadows.");
    public static final AvelSetting<Boolean> DISTANT_HORIZONS_TRANSLUCENT = AvelSetting.flag(
            "distantHorizonsTranslucent", true, "With a shader pack and Distant Horizons: draw translucent LODs "
            + "(water).");
    public static final AvelSetting<Boolean> PROFILER_OVERLAY = AvelSetting.flag("profilerOverlay", false,
            "Show the profiler overlay.");
    public static final AvelSetting<Boolean> MENU_FOLLOWS_CURSOR = AvelSetting.flag("menuFollowsCursor", true,
            "Shader pack menu backgrounds react to the mouse cursor.");
    public static final AvelSetting<Boolean> DUMP_SHADERS = AvelSetting.flag("dumpShaders", false,
            "Write every shader as compiled to avel/dump/<pack>/ in the game folder, for pack authors.");
    public static final AvelSetting<Boolean> WATCH_PACK = AvelSetting.flag("watchPack", true,
            "Reload the selected pack when its files or its option file change on disk, for pack authors.");
    public static final AvelSetting<Boolean> MOD_OVERRIDES_ENABLED = AvelSetting.flag("modOverrides", true,
            "Allow mods to change the sky, fog, programs and passes through the Avel API.");
    public static final AvelSetting<Set<String>> BLOCKED_OWNERS = AvelSetting.names("blockedOwners",
            "Mod ids whose overrides are ignored completely.");
    public static final AvelSetting<Map<String, Set<String>>> BLOCKED_TARGET_KEYS_BY_OWNER = AvelSetting.namesByOwner(
            "blockedOverrides", "Single overrides ignored per mod id: {\"modid\": [\"target\", ...]}.");
    public static final AvelSetting<Set<String>> ENABLED_EXAMPLES = AvelSetting.names("examples",
            "Enabled API examples by id (Mod Overrides -> Example API).");
    public static final AvelSetting<Set<String>> COLLAPSED_OVERRIDE_SECTIONS = AvelSetting.names(
            "collapsedOverrideSections", "Mod Overrides sections the user collapsed: mod ids and example_api.");
    public static final AvelSetting<String> COLOR_BLINDNESS = AvelSetting.name("colorBlindness",
            "Color blindness type measured by the calibration (Special Features): protan, deutan, tritan or null.");
    public static final AvelSetting<Float> COLOR_BLINDNESS_SEVERITY = AvelSetting.decimal(
            "colorBlindnessSeverity", 0.0f, "Measured severity of colorBlindness, 0..1 (1 = dichromacy).")
            .normalizedBy(value -> Math.max(0.0f, Math.min(1.0f, value)));
    public static final AvelSetting<String> COLOR_CORRECTION = AvelSetting.name("colorCorrection",
            "How lost color contrast is shown: lightness, color or both.");
    public static final AvelSetting<Float> COLOR_CORRECTION_STRENGTH = AvelSetting.decimal(
            "colorCorrectionStrength", AvelColorProfile.DEFAULT_STRENGTH, "Color correction strength, 0..2.")
            .normalizedBy(value -> Math.max(0.0f, Math.min(AvelColorProfile.MAX_STRENGTH, value)));
    public static final AvelSetting<Boolean> COLOR_CORRECTION_ENABLED = AvelSetting.flag("colorCorrectionEnabled",
            true, "Apply the calibrated color correction to the whole screen.");
    public static final AvelSetting<Boolean> FLASH_PROTECTION = AvelSetting.flag("flashProtection", false,
            "Limit how fast parts of the world view may brighten, so flashes and strobing stay soft.");
    public static final AvelSetting<Integer> BRIGHTNESS_LIMIT = AvelSetting.integer("brightnessLimit",
            MAX_BRIGHTNESS_LIMIT, MIN_BRIGHTNESS_LIMIT, MAX_BRIGHTNESS_LIMIT,
            "Brightest the world view may get, " + MIN_BRIGHTNESS_LIMIT + ".." + MAX_BRIGHTNESS_LIMIT
                    + " percent; " + MAX_BRIGHTNESS_LIMIT + " = no limit.");

    private static final List<AvelSetting<?>> SETTINGS = List.of(SHADERS_ENABLED, PACK_NAME, RENDER_SCALE,
            UPSCALER_SHARPNESS,
            SHADOW_CADENCE, SHADOW_DISTANCE, SHADOW_REUSE, SHADOW_REUSE_FRAMES, GPU_TIER, SHOW_LOADING_PROGRESS,
            WARMUP_ON_WORLD_LOAD,
            ADAPTIVE_FRAME_PACING, FRAME_PACING_TARGET_FPS, MENU_THROTTLING, MENU_FPS, BACKGROUND_THROTTLING,
            BACKGROUND_FPS, SPREAD_ENTITY_TICKS,
            DISTANT_HORIZONS_SHADOWS, DISTANT_HORIZONS_TRANSLUCENT, PROFILER_OVERLAY, MENU_FOLLOWS_CURSOR,
            DUMP_SHADERS, WATCH_PACK, MOD_OVERRIDES_ENABLED, BLOCKED_OWNERS,
            BLOCKED_TARGET_KEYS_BY_OWNER, ENABLED_EXAMPLES, COLLAPSED_OVERRIDE_SECTIONS, COLOR_BLINDNESS,
            COLOR_BLINDNESS_SEVERITY, COLOR_CORRECTION, COLOR_CORRECTION_STRENGTH, COLOR_CORRECTION_ENABLED,
            FLASH_PROTECTION, BRIGHTNESS_LIMIT);

    private final Map<AvelSetting<?>, Object> values = new HashMap<>();

    public static AvelConfig load(Path directory) {
        AvelConfig config = new AvelConfig();
        config.readFrom(readObject(directory.resolve(CLIENT_FILE)));
        config.save(directory);
        return config;
    }

    public void save(Path directory) {
        StringBuilder text = new StringBuilder(
                "// Avel settings: shader pack, rendering, profiler, frame pacing, mod overrides.\n{\n");
        for (int index = 0; index < SETTINGS.size(); index++) {
            AvelSetting<?> setting = SETTINGS.get(index);
            text.append("    // ").append(setting.comment()).append('\n')
                    .append("    ").append(setting.key()).append(": ").append(GSON.toJson(written(setting)))
                    .append(index + 1 < SETTINGS.size() ? ",\n" : "\n");
        }
        text.append("}\n");
        Path file = directory.resolve(CLIENT_FILE);
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, text, StandardCharsets.UTF_8);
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
        if (Objects.equals(get(setting), normalized)) {
            return false;
        }
        this.values.put(setting, normalized);
        return true;
    }

    public float effectiveRenderScale(AvelGpuTier tier) {
        float renderScale = get(RENDER_SCALE);
        float scale = renderScale > TIER_DEFAULT_RENDER_SCALE ? renderScale : tier.defaultRenderScale();
        return Math.max(MIN_RENDER_SCALE, Math.min(MAX_RENDER_SCALE, scale));
    }

    public int effectiveShadowCadence(AvelGpuTier tier) {
        int shadowCadence = get(SHADOW_CADENCE);
        int cadence = shadowCadence > TIER_DEFAULT_SHADOW_CADENCE ? shadowCadence : tier.defaultShadowCadence();
        return Math.max(MIN_SHADOW_CADENCE, cadence);
    }

    public int effectiveShadowDistance(AvelGpuTier tier) {
        int shadowDistance = get(SHADOW_DISTANCE);
        return shadowDistance > TIER_DEFAULT_SHADOW_DISTANCE ? shadowDistance
                : tier.defaultShadowRenderDistanceChunks();
    }

    private void readFrom(JsonObject json) {
        for (AvelSetting<?> setting : SETTINGS) {
            if (json.has(setting.key())) {
                read(setting, json.get(setting.key()));
            }
        }
        if (!json.has(SHADERS_ENABLED.key())) {
            set(SHADERS_ENABLED, get(PACK_NAME) != null);
        }
    }

    private <T> void read(AvelSetting<T> setting, JsonElement json) {
        set(setting, setting.read(json));
    }

    private <T> JsonElement written(AvelSetting<T> setting) {
        return setting.write(get(setting));
    }

    private static int normalizeFramePacingTarget(int targetFps) {
        if (targetFps < MONITOR_FRAME_PACING_TARGET) {
            return BOOSTED_MONITOR_FRAME_PACING_TARGET;
        }
        if (targetFps == MONITOR_FRAME_PACING_TARGET) {
            return MONITOR_FRAME_PACING_TARGET;
        }
        return Math.max(MIN_FRAME_PACING_TARGET_FPS, Math.min(MAX_FRAME_PACING_TARGET_FPS, targetFps));
    }

    private static JsonObject readObject(Path file) {
        if (!Files.isRegularFile(file)) {
            return new JsonObject();
        }
        try (JsonReader reader = new JsonReader(new StringReader(Files.readString(file, StandardCharsets.UTF_8)))) {
            reader.setLenient(true);
            JsonElement element = JsonParser.parseReader(reader);
            return element.isJsonObject() ? element.getAsJsonObject() : new JsonObject();
        } catch (IOException | RuntimeException exception) {
            Avel.LOGGER.error("Unreadable {}, using defaults", file, exception);
            return new JsonObject();
        }
    }

    private static String tierNames() {
        StringBuilder names = new StringBuilder();
        for (AvelGpuTier tier : AvelGpuTier.values()) {
            names.append(names.isEmpty() ? "" : ", ").append(tier.name());
        }
        return names.toString();
    }
}
