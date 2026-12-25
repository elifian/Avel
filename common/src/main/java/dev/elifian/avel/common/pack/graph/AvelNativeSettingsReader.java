package dev.elifian.avel.common.pack.graph;

import dev.elifian.avel.common.pack.graph.AvelNativeWorldSettings.Clouds;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Attribute;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Literal;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Option;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.SymbolId;
import dev.elifian.avel.common.shader.ir.AvelShaderModule;
import dev.elifian.avel.common.shader.link.AvelShaderSpecialization;
import dev.elifian.avel.common.shader.syntax.AvelShaderProblem;
import dev.elifian.avel.common.shader.type.AvelShaderType;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Folds the {@code world} and {@code shadow} blocks of a checked pack into their settings records. A value is a literal or
 * the name of an option, which takes its value for this load; a live option named here joins {@link #liveOptions}, since
 * changing it changes the frame settings. Every key is read once; what is left over is unknown.
 */
public final class AvelNativeSettingsReader {
    private static final List<String> BLOCKS = List.of("world.", "shadow.");
    /** A decimal literal; group 1 is the fraction, which an int key rejects. */
    private static final Pattern NUMBER = Pattern.compile("-?\\d+(\\.\\d*)?");

    private final Map<String, Attribute> settings = new LinkedHashMap<>();
    private final Map<String, List<Option>> optionsByName = new HashMap<>();
    private final AvelShaderSpecialization specialization;
    private final List<AvelShaderProblem> problems;
    private final Set<SymbolId> liveOptions = new LinkedHashSet<>();

    public AvelNativeSettingsReader(List<AvelShaderModule> modules, AvelShaderSpecialization specialization, List<AvelShaderProblem> problems) {
        this.specialization = specialization;
        this.problems = problems;
        for (AvelShaderModule module : modules) {
            for (Option option : module.options()) this.optionsByName.computeIfAbsent(option.id().name(), name -> new ArrayList<>()).add(option);
            for (Attribute setting : module.settings()) {
                if (BLOCKS.stream().noneMatch(setting.name()::startsWith)) continue;
                Attribute first = this.settings.putIfAbsent(setting.name(), setting);
                if (first != null) this.problems.add(new AvelShaderProblem(setting.location(), setting.name() + " is set twice; first at " + first.location()));
            }
        }
    }

    Set<SymbolId> liveOptions() {
        return this.liveOptions;
    }

    public AvelNativeShadowSettings shadow() {
        AvelNativeShadowSettings defaults = AvelNativeShadowSettings.DEFAULTS;
        int resolution = (int) this.number("shadow.resolution", AvelShaderType.INT, defaults.resolution());
        float distance = (float) this.number("shadow.distance", AvelShaderType.FLOAT, defaults.distance());
        float renderDistanceMul = (float) this.number("shadow.renderDistanceMul", AvelShaderType.FLOAT, defaults.renderDistanceMul());
        float entityDistanceMul = (float) this.number("shadow.entityDistanceMul", AvelShaderType.FLOAT, defaults.entityDistanceMul());
        OptionalDouble distortion = this.settings.containsKey("shadow.distortion") ? OptionalDouble.of(this.number("shadow.distortion", AvelShaderType.FLOAT, 0.0)) : defaults.distortion();
        boolean hardwareFiltering = this.flag("shadow.hardwareFiltering", defaults.hardwareFiltering());
        boolean terrain = this.flag("shadow.terrain", defaults.terrain());
        boolean translucent = this.flag("shadow.translucent", defaults.translucent());
        boolean entities = this.flag("shadow.entities", defaults.entities());
        boolean player = this.flag("shadow.player", defaults.player());
        boolean blockEntities = this.flag("shadow.blockEntities", defaults.blockEntities());
        boolean distant = this.flag("shadow.distant", defaults.distant());
        return new AvelNativeShadowSettings(resolution, distance, renderDistanceMul, entityDistanceMul, distortion, hardwareFiltering, terrain, translucent, entities, player, blockEntities, distant);
    }

    public AvelNativeWorldSettings world() {
        AvelNativeWorldSettings defaults = AvelNativeWorldSettings.DEFAULTS;
        boolean sun = this.flag("world.sun", defaults.sun());
        boolean moon = this.flag("world.moon", defaults.moon());
        boolean stars = this.flag("world.stars", defaults.stars());
        boolean sky = this.flag("world.sky", defaults.sky());
        Clouds clouds = this.clouds(defaults.clouds());
        boolean weather = this.flag("world.weather", defaults.weather());
        boolean weatherParticles = this.flag("world.weatherParticles", defaults.weatherParticles());
        boolean dynamicHandLight = this.flag("world.dynamicHandLight", defaults.dynamicHandLight());
        boolean vignette = this.flag("world.vignette", defaults.vignette());
        boolean underwaterOverlay = this.flag("world.underwaterOverlay", defaults.underwaterOverlay());
        boolean separateAo = this.flag("world.separateAo", defaults.separateAo());
        boolean oldLighting = this.flag("world.oldLighting", defaults.oldLighting());
        boolean separateEntityDraws = this.flag("world.separateEntityDraws", defaults.separateEntityDraws());
        float sunPathRotation = (float) this.number("world.sunPathRotation", AvelShaderType.FLOAT, defaults.sunPathRotation());
        return new AvelNativeWorldSettings(sun, moon, stars, sky, clouds, weather, weatherParticles, dynamicHandLight, vignette, underwaterOverlay, separateAo, oldLighting, separateEntityDraws, sunPathRotation);
    }

    /** Reports the keys no record read; call after {@link #shadow()} and {@link #world()}. */
    void reportUnknown() {
        for (Attribute setting : this.settings.values()) this.problems.add(new AvelShaderProblem(setting.location(), "unknown setting " + setting.name()));
    }

    private boolean flag(String key, boolean fallback) {
        Attribute setting = this.settings.remove(key);
        if (setting == null) return fallback;
        String text = setting.arguments().get(0).trim();
        if (text.equals("true") || text.equals("false")) return Boolean.parseBoolean(text);
        Literal value = this.optionValue(setting, text, AvelShaderType.BOOL);
        return value == null ? fallback : value.booleanValue();
    }

    private double number(String key, AvelShaderType.Numeric type, double fallback) {
        Attribute setting = this.settings.remove(key);
        if (setting == null) return fallback;
        String text = setting.arguments().get(0).trim();
        Matcher number = NUMBER.matcher(text);
        if (number.matches() && (type.equals(AvelShaderType.FLOAT) || number.group(1) == null)) return Double.parseDouble(text);
        Literal value = this.optionValue(setting, text, type);
        return value == null ? fallback : value.value();
    }

    private Clouds clouds(Clouds fallback) {
        Attribute setting = this.settings.remove("world.clouds");
        if (setting == null) return fallback;
        String text = setting.arguments().get(0).trim();
        for (Clouds mode : Clouds.values()) {
            if (mode != Clouds.PLAYER && mode.name().toLowerCase(Locale.ROOT).equals(text)) return mode;
        }
        this.problems.add(new AvelShaderProblem(setting.location(), "world.clouds takes off, fast or fancy, not \"" + text + "\""));
        return fallback;
    }

    /** The value of the option {@code text} names; null after reporting a value that is no such option. An int option serves a float key. */
    private Literal optionValue(Attribute setting, String text, AvelShaderType.Numeric type) {
        List<Option> named = this.optionsByName.getOrDefault(text, List.of());
        String expected = type.equals(AvelShaderType.BOOL) ? "true, false" : type.equals(AvelShaderType.INT) ? "a whole number" : "a number";
        if (named.size() != 1) {
            String reason = named.isEmpty() ? "\"" + text + "\" is neither" : "\"" + text + "\" names options of several modules";
            this.problems.add(new AvelShaderProblem(setting.location(), setting.name() + " takes " + expected + " or an option of type " + type + "; " + reason));
            return null;
        }
        Option option = named.get(0);
        boolean fits = option.type().equals(type) || (type.equals(AvelShaderType.FLOAT) && option.type().equals(AvelShaderType.INT));
        if (!fits) {
            this.problems.add(new AvelShaderProblem(setting.location(), setting.name() + " takes " + expected + " or an option of type " + type + "; " + text + " is " + option.type()));
            return null;
        }
        if (option.isLive()) this.liveOptions.add(option.id());
        return this.specialization.values().getOrDefault(option.id(), option.defaultValue());
    }
}
