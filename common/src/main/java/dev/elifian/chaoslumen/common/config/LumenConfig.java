package dev.elifian.chaoslumen.common.config;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.google.gson.stream.JsonReader;
import dev.elifian.chaoslumen.common.ChaosLumen;
import dev.elifian.chaoslumen.common.runtime.LumenGpuTier;
import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

public final class LumenConfig {
    public static final float TIER_DEFAULT_RENDER_SCALE = 0.0f;
    public static final int TIER_DEFAULT_SHADOW_CADENCE = 0;
    public static final int TIER_DEFAULT_SHADOW_DISTANCE = 0;
    public static final int PROFILER_LOGGING_OFF = 0;
    public static final int MONITOR_FRAME_PACING_TARGET = 0;
    public static final int BOOSTED_MONITOR_FRAME_PACING_TARGET = -1;
    public static final float DEFAULT_RENDER_SCALE = 0.8f;
    public static final int DEFAULT_SHADOW_CADENCE = 2;
    public static final int MIN_FRAME_PACING_TARGET_FPS = 30;
    public static final int MAX_FRAME_PACING_TARGET_FPS = 240;
    public static final int MIN_MENU_FPS = 10;
    public static final int MAX_MENU_FPS = 120;
    public static final int MIN_BACKGROUND_FPS = 5;
    public static final int MAX_BACKGROUND_FPS = 60;
    public static final int DEFAULT_MENU_FPS = 30;
    public static final int DEFAULT_BACKGROUND_FPS = 10;

    private static final Gson GSON = new Gson();
    private static final String CLIENT_FILE = "chaoslumen-client.json5";
    private static final String LEGACY_FILE = "chaoslumen.json";
    private static final String WARMUP_ON_WORLD_LOAD_KEY = "warmupOnWorldLoad";
    private static final String SHADER_CACHE_KEY = "shaderCache";
    private static final String SHADERS_ENABLED_KEY = "enabled";
    private static final String PACK_NAME_KEY = "pack";
    private static final String RENDER_SCALE_KEY = "renderScale";
    private static final String SHADOW_CADENCE_KEY = "shadowCadence";
    private static final String SHADOW_DISTANCE_KEY = "shadowDistance";
    private static final String GPU_TIER_KEY = "gpuTier";
    private static final String MOD_OVERRIDES_ENABLED_KEY = "modOverrides";
    private static final String BLOCKED_OWNERS_KEY = "blockedOwners";
    private static final String BLOCKED_OVERRIDES_KEY = "blockedOverrides";
    private static final String PROFILER_OVERLAY_KEY = "profilerOverlay";
    private static final String PROFILER_SPIKE_LOG_KEY = "profilerSpikeLog";
    private static final String PROFILER_LOG_INTERVAL_KEY = "profilerLogIntervalSeconds";
    private static final String ENABLED_EXAMPLES_KEY = "examples";
    private static final String ADAPTIVE_FRAME_PACING_KEY = "adaptiveFramePacing";
    private static final String IDLE_THROTTLING_KEY = "throttleInMenusAndBackground";
    private static final String SHOW_LOADING_PROGRESS_KEY = "showLoadingProgress";
    private static final String FRAME_PACING_TARGET_KEY = "framePacingTargetFps";
    private static final String MENU_FPS_KEY = "menuFps";
    private static final String BACKGROUND_FPS_KEY = "backgroundFps";
    private static final float MIN_RENDER_SCALE = 0.5f;
    private static final float MAX_RENDER_SCALE = 1.0f;
    private static final int MIN_SHADOW_CADENCE = 1;

    public boolean shadersEnabled = true;
    public String packName;
    public float renderScale = DEFAULT_RENDER_SCALE;
    public int shadowCadence = DEFAULT_SHADOW_CADENCE;
    public int shadowDistance = TIER_DEFAULT_SHADOW_DISTANCE;
    public String gpuTier;
    public boolean modOverridesEnabled = true;
    public Set<String> blockedOwners = new TreeSet<>();
    public Map<String, Set<String>> blockedTargetKeysByOwner = new TreeMap<>();
    public boolean profilerOverlay;
    public boolean profilerSpikeLog;
    public int profilerLogIntervalSeconds = PROFILER_LOGGING_OFF;
    public Set<String> enabledExamples = new TreeSet<>();
    public boolean adaptiveFramePacing = true;
    public boolean idleThrottling = true;
    public boolean showLoadingProgress = true;
    public boolean warmupOnWorldLoad = true;
    public boolean shaderCache = true;
    public int framePacingTargetFps = BOOSTED_MONITOR_FRAME_PACING_TARGET;
    public int menuFps = DEFAULT_MENU_FPS;
    public int backgroundFps = DEFAULT_BACKGROUND_FPS;

    public static LumenConfig load(Path directory) {
        LumenConfig config = new LumenConfig();
        Path legacy = directory.resolveSibling(LEGACY_FILE);
        Path file = directory.resolve(CLIENT_FILE);
        boolean hasClientFile = Files.isRegularFile(file);
        if (!hasClientFile && Files.isRegularFile(legacy)) {
            config.readFrom(readObject(legacy));
            config.save(directory);
            try {
                Files.delete(legacy);
            } catch (IOException exception) {
                ChaosLumen.LOGGER.warn("Cannot delete migrated {}", legacy, exception);
            }
            return config;
        }
        config.readFrom(readObject(file));
        config.save(directory);
        return config;
    }

    public void save(Path directory) {
        write(directory.resolve(CLIENT_FILE), "ChaosLumen settings: shader pack, rendering, profiler, frame pacing, mod overrides.",
                entries());
    }

    public float effectiveRenderScale(LumenGpuTier tier) {
        float scale = this.renderScale > TIER_DEFAULT_RENDER_SCALE ? this.renderScale : tier.defaultRenderScale();
        return Math.max(MIN_RENDER_SCALE, Math.min(MAX_RENDER_SCALE, scale));
    }

    public int effectiveShadowCadence(LumenGpuTier tier) {
        int cadence = this.shadowCadence > TIER_DEFAULT_SHADOW_CADENCE ? this.shadowCadence : tier.defaultShadowCadence();
        return Math.max(MIN_SHADOW_CADENCE, cadence);
    }

    public int effectiveShadowDistance(LumenGpuTier tier) {
        return this.shadowDistance > TIER_DEFAULT_SHADOW_DISTANCE ? this.shadowDistance
                : tier.defaultShadowRenderDistanceChunks();
    }

    public int effectiveFramePacingTargetFps() {
        if (this.framePacingTargetFps < MONITOR_FRAME_PACING_TARGET) {
            return BOOSTED_MONITOR_FRAME_PACING_TARGET;
        }
        if (this.framePacingTargetFps == MONITOR_FRAME_PACING_TARGET) {
            return MONITOR_FRAME_PACING_TARGET;
        }
        return clamp(this.framePacingTargetFps, MIN_FRAME_PACING_TARGET_FPS, MAX_FRAME_PACING_TARGET_FPS);
    }

    public int effectiveMenuFps() {
        return clamp(this.menuFps, MIN_MENU_FPS, MAX_MENU_FPS);
    }

    public int effectiveBackgroundFps() {
        return clamp(this.backgroundFps, MIN_BACKGROUND_FPS, MAX_BACKGROUND_FPS);
    }

    private void readFrom(JsonObject json) {
        this.packName = readNullableString(json, PACK_NAME_KEY);
        boolean wasPackSelected = this.packName != null;
        this.shadersEnabled = json.has(SHADERS_ENABLED_KEY) ? json.get(SHADERS_ENABLED_KEY).getAsBoolean()
                : wasPackSelected;
        this.renderScale = json.has(RENDER_SCALE_KEY) ? json.get(RENDER_SCALE_KEY).getAsFloat()
                : DEFAULT_RENDER_SCALE;
        this.shadowCadence = json.has(SHADOW_CADENCE_KEY) ? json.get(SHADOW_CADENCE_KEY).getAsInt()
                : DEFAULT_SHADOW_CADENCE;
        this.shadowDistance = json.has(SHADOW_DISTANCE_KEY) ? json.get(SHADOW_DISTANCE_KEY).getAsInt()
                : TIER_DEFAULT_SHADOW_DISTANCE;
        this.gpuTier = readNullableString(json, GPU_TIER_KEY);
        this.modOverridesEnabled = !json.has(MOD_OVERRIDES_ENABLED_KEY)
                || json.get(MOD_OVERRIDES_ENABLED_KEY).getAsBoolean();
        readStringsInto(json, BLOCKED_OWNERS_KEY, this.blockedOwners);
        if (json.has(BLOCKED_OVERRIDES_KEY) && json.get(BLOCKED_OVERRIDES_KEY).isJsonObject()) {
            for (Map.Entry<String, JsonElement> owner : json.getAsJsonObject(BLOCKED_OVERRIDES_KEY).entrySet()) {
                Set<String> targetKeys = new TreeSet<>();
                readStringsInto(owner.getValue(), targetKeys);
                if (!targetKeys.isEmpty()) {
                    this.blockedTargetKeysByOwner.put(owner.getKey(), targetKeys);
                }
            }
        }
        this.profilerOverlay = json.has(PROFILER_OVERLAY_KEY) && json.get(PROFILER_OVERLAY_KEY).getAsBoolean();
        this.profilerSpikeLog = json.has(PROFILER_SPIKE_LOG_KEY) && json.get(PROFILER_SPIKE_LOG_KEY).getAsBoolean();
        this.profilerLogIntervalSeconds = json.has(PROFILER_LOG_INTERVAL_KEY)
                ? json.get(PROFILER_LOG_INTERVAL_KEY).getAsInt() : PROFILER_LOGGING_OFF;
        readStringsInto(json, ENABLED_EXAMPLES_KEY, this.enabledExamples);
        this.adaptiveFramePacing = readBoolean(json, ADAPTIVE_FRAME_PACING_KEY, true);
        this.idleThrottling = readBoolean(json, IDLE_THROTTLING_KEY, true);
        this.showLoadingProgress = readBoolean(json, SHOW_LOADING_PROGRESS_KEY, true);
        this.framePacingTargetFps = readInt(json, FRAME_PACING_TARGET_KEY, BOOSTED_MONITOR_FRAME_PACING_TARGET);
        this.menuFps = readInt(json, MENU_FPS_KEY, DEFAULT_MENU_FPS);
        this.backgroundFps = readInt(json, BACKGROUND_FPS_KEY, DEFAULT_BACKGROUND_FPS);
        this.warmupOnWorldLoad = readBoolean(json, WARMUP_ON_WORLD_LOAD_KEY, true);
        this.shaderCache = readBoolean(json, SHADER_CACHE_KEY, true);
    }

    private List<Entry> entries() {
        List<Entry> entries = new ArrayList<>();
        entries.add(new Entry(SHADERS_ENABLED_KEY, "Shaders on (true) or off (false).",
                new JsonPrimitive(this.shadersEnabled)));
        entries.add(new Entry(PACK_NAME_KEY, "Selected shader pack: file or folder name in shaderpacks/, null for none.",
                this.packName == null ? JsonNull.INSTANCE : new JsonPrimitive(this.packName)));
        entries.add(new Entry(RENDER_SCALE_KEY, "Resolution scale of the pack's buffers, 0.5..1.0. 0 = chosen by GPU tier.",
                new JsonPrimitive(this.renderScale)));
        entries.add(new Entry(SHADOW_CADENCE_KEY, "Render shadows every N frames, 1 = every frame. 0 = chosen by GPU tier.",
                new JsonPrimitive(this.shadowCadence)));
        entries.add(new Entry(SHADOW_DISTANCE_KEY, "Shadow distance in chunks. 0 = chosen by GPU tier.",
                new JsonPrimitive(this.shadowDistance)));
        entries.add(new Entry(GPU_TIER_KEY, "Force a GPU tier (" + tierNames() + "), null = detect automatically.",
                this.gpuTier == null ? JsonNull.INSTANCE : new JsonPrimitive(this.gpuTier)));
        entries.add(new Entry(SHOW_LOADING_PROGRESS_KEY, "true: compile shaders over several frames with a progress bar, the world stays visible without the pack. false: freeze until every shader is ready.",
                new JsonPrimitive(this.showLoadingProgress)));
        entries.add(new Entry(WARMUP_ON_WORLD_LOAD_KEY, "Compile the pack's shaders while the world-loading screen is shown, so the pack is ready when the world appears.",
                new JsonPrimitive(this.warmupOnWorldLoad)));
        entries.add(new Entry(SHADER_CACHE_KEY, "Keep linked shader programs in chaoslumen/shadercache/ so the next start with the same pack, settings and driver skips compiling.",
                new JsonPrimitive(this.shaderCache)));
        entries.add(new Entry(ADAPTIVE_FRAME_PACING_KEY, "While a pack is active, cap FPS at framePacingTargetFps.",
                new JsonPrimitive(this.adaptiveFramePacing)));
        entries.add(new Entry(FRAME_PACING_TARGET_KEY, "Frame pacing target, " + MIN_FRAME_PACING_TARGET_FPS + ".." + MAX_FRAME_PACING_TARGET_FPS + ". 0 = monitor refresh rate, -1 = monitor refresh rate x1.5.",
                new JsonPrimitive(this.framePacingTargetFps)));
        entries.add(new Entry(IDLE_THROTTLING_KEY, "Lower FPS in menus, on pause and while the window is in the background.",
                new JsonPrimitive(this.idleThrottling)));
        entries.add(new Entry(MENU_FPS_KEY, "FPS in menus and on pause, " + MIN_MENU_FPS + ".." + MAX_MENU_FPS + ".",
                new JsonPrimitive(this.menuFps)));
        entries.add(new Entry(BACKGROUND_FPS_KEY, "FPS while the window is unfocused or minimized, " + MIN_BACKGROUND_FPS + ".." + MAX_BACKGROUND_FPS + ".",
                new JsonPrimitive(this.backgroundFps)));
        entries.add(new Entry(PROFILER_OVERLAY_KEY, "Show the profiler overlay.",
                new JsonPrimitive(this.profilerOverlay)));
        entries.add(new Entry(PROFILER_SPIKE_LOG_KEY, "Log frames slower than 3x the average frame time.",
                new JsonPrimitive(this.profilerSpikeLog)));
        entries.add(new Entry(PROFILER_LOG_INTERVAL_KEY, "Write the profiler table to the log every N seconds, 0 = off.",
                new JsonPrimitive(this.profilerLogIntervalSeconds)));
        JsonObject blockedOverrides = new JsonObject();
        this.blockedTargetKeysByOwner.forEach((owner, targetKeys) -> blockedOverrides.add(owner,
                toJsonArray(targetKeys)));
        entries.add(new Entry(MOD_OVERRIDES_ENABLED_KEY, "Allow mods to change the sky, fog, programs and passes through the ChaosLumen API.",
                new JsonPrimitive(this.modOverridesEnabled)));
        entries.add(new Entry(BLOCKED_OWNERS_KEY, "Mod ids whose overrides are ignored completely.",
                toJsonArray(this.blockedOwners)));
        entries.add(new Entry(BLOCKED_OVERRIDES_KEY, "Single overrides ignored per mod id: {\"modid\": [\"target\", ...]}.",
                blockedOverrides));
        entries.add(new Entry(ENABLED_EXAMPLES_KEY, "Enabled API examples by id (Mod Overrides -> API Examples).",
                toJsonArray(this.enabledExamples)));
        return entries;
    }

    private static void write(Path file, String header, List<Entry> entries) {
        StringBuilder text = new StringBuilder("// ").append(header).append("\n{\n");
        for (int index = 0; index < entries.size(); index++) {
            Entry entry = entries.get(index);
            text.append("    // ").append(entry.comment()).append('\n')
                    .append("    ").append(entry.key()).append(": ").append(GSON.toJson(entry.value()))
                    .append(index + 1 < entries.size() ? ",\n" : "\n");
        }
        text.append("}\n");
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, text, StandardCharsets.UTF_8);
        } catch (IOException exception) {
            ChaosLumen.LOGGER.error("Cannot write {}", file, exception);
        }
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
            ChaosLumen.LOGGER.error("Unreadable {}, using defaults", file, exception);
            return new JsonObject();
        }
    }

    private static String tierNames() {
        StringBuilder names = new StringBuilder();
        for (LumenGpuTier tier : LumenGpuTier.values()) {
            names.append(names.isEmpty() ? "" : ", ").append(tier.name());
        }
        return names.toString();
    }

    private record Entry(String key, String comment, JsonElement value) {
    }

    private static void readStringsInto(JsonObject json, String key, Set<String> into) {
        if (json.has(key)) {
            readStringsInto(json.get(key), into);
        }
    }

    private static void readStringsInto(JsonElement array, Set<String> into) {
        if (!array.isJsonArray()) {
            return;
        }
        for (JsonElement element : array.getAsJsonArray()) {
            into.add(element.getAsString());
        }
    }

    private static JsonArray toJsonArray(Set<String> strings) {
        JsonArray array = new JsonArray();
        strings.forEach(array::add);
        return array;
    }

    private static boolean readBoolean(JsonObject json, String key, boolean fallback) {
        return json.has(key) ? json.get(key).getAsBoolean() : fallback;
    }

    private static int readInt(JsonObject json, String key, int fallback) {
        return json.has(key) ? json.get(key).getAsInt() : fallback;
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static String readNullableString(JsonObject json, String key) {
        boolean hasValue = json.has(key) && !json.get(key).isJsonNull();
        return hasValue ? json.get(key).getAsString() : null;
    }
}
