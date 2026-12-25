package dev.elifian.avel.common.pack.load.manifest;

import dev.elifian.avel.common.AvelShaderResources;
import dev.elifian.avel.common.api.menu.AvelMenuColor;
import dev.elifian.avel.common.api.menu.AvelMenuLayer;
import dev.elifian.avel.common.api.menu.AvelMenuScreen;
import dev.elifian.avel.common.api.menu.AvelMenuStyle;
import dev.elifian.avel.common.glsl.program.AvelDimension;
import dev.elifian.avel.common.glsl.program.AvelProgramId;
import dev.elifian.avel.common.glsl.program.AvelProgramSource;
import dev.elifian.avel.common.graph.AvelGraphGeometry;
import dev.elifian.avel.common.graph.AvelGraphSize;
import dev.elifian.avel.common.pack.AvelPack;
import dev.elifian.avel.common.pack.AvelPackContents;
import dev.elifian.avel.common.pack.AvelPackException;
import dev.elifian.avel.common.pack.graph.AvelNativeMaterials;
import dev.elifian.avel.common.pack.graph.AvelNativeSurface;
import dev.elifian.avel.common.pack.graph.AvelNativeSettingsReader;
import dev.elifian.avel.common.pack.graph.AvelNativeShadowSettings;
import dev.elifian.avel.common.pack.graph.AvelNativeWorldSettings;
import dev.elifian.avel.common.pack.load.AvelOptionSelection;
import dev.elifian.avel.common.pack.option.AvelOptionSet;
import dev.elifian.avel.common.pack.option.AvelOptionSet.AvelOption;
import dev.elifian.avel.common.pack.program.AvelComputeChain;
import dev.elifian.avel.common.pack.program.AvelDistantHorizonsPrograms;
import dev.elifian.avel.common.pack.properties.AvelPackConstants;
import dev.elifian.avel.common.pack.properties.AvelPackProperties;
import dev.elifian.avel.common.pack.properties.AvelPropertiesParser;
import dev.elifian.avel.common.pack.properties.directive.AvelPassDirectives;
import dev.elifian.avel.common.pack.source.AvelPackSource;
import dev.elifian.avel.common.shader.check.AvelShaderConstants;
import dev.elifian.avel.common.shader.check.AvelShaderSession;
import dev.elifian.avel.common.shader.check.AvelShaderSession.ImplicitImport;
import dev.elifian.avel.common.shader.host.AvelHostPrelude;
import dev.elifian.avel.common.shader.host.AvelHostUniform;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Attribute;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Dimension;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Literal;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Menu;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Option;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Pass;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.PassKind;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Profile;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Resource;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.ResourceKind;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Screen;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.ScreenItem;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.SymbolId;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Text;
import dev.elifian.avel.common.shader.ir.AvelShaderModule;
import dev.elifian.avel.common.shader.link.AvelShaderLinker;
import dev.elifian.avel.common.shader.link.AvelShaderSpecialization;
import dev.elifian.avel.common.shader.syntax.AvelShaderProblem;
import dev.elifian.avel.common.shader.type.AvelShaderType;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Builds an AvelSL pack from the declarations of its modules: options, profiles,
 * screens, texts, world and shadow settings, uniforms, textures, dimensions, materials and the menu. The load knows no
 * host facts of the running game (Distant Horizons, the biome registry, mod uniforms), so the problems of the modules
 * are not its problems: the frame checks the modules again with those facts and reports what it finds.
 */
public final class AvelNativeLoading {
    private static final String SHADERS = "shaders/";
    private static final String EXTENSION = ".avsl";
    private static final String LIBRARY_PATH = AvelShaderSession.HOST_NAMESPACE + "avel.avsl";
    private static final String LIBRARY_ALIAS = "avel";
    private static final String LIBRARY_RESOURCE = "avelsl/avel.avsl";
    private static final List<String> SKY_ELEMENTS = List.of("SKY", "SUN", "MOON", "STARS", "CLOUDS", "WEATHER");
    private static final String MENU_STYLE = "pack";
    private static final String MAIN_SCREEN_KEY = "screen";
    private static final String SCREEN_PREFIX = "screen.";
    private static final String COLUMNS_SUFFIX = ".columns";
    private static final String PROFILE_ITEM = "<profile>";
    private static final String EMPTY_ITEM = "<empty>";
    private static final String OTHERS_ITEM = "*";
    private static final String ROLE_PREFIX = "role.";
    private static final String VARIABLE_SETTING = "variable.";

    private AvelNativeLoading() {
    }

    /** The AvelSL files of a pack by path relative to {@code shaders/}, the paths the shader session imports. */
    public static Map<String, String> sources(AvelPackSource source) throws IOException {
        Map<String, String> files = new HashMap<>();
        for (String path : source.list(SHADERS)) {
            if (path.endsWith(EXTENSION)) files.put(path.substring(SHADERS.length()), source.read(path));
        }
        return files;
    }

    /** The host prelude every AvelSL module imports, declaring what the running game provides. */
    public static String prelude(boolean isDistantHorizonsPresent, Map<String, Integer> biomeConstants, List<AvelHostUniform> providerUniforms) {
        return AvelHostPrelude.generate(isDistantHorizonsPresent, SKY_ELEMENTS, biomeConstants, providerUniforms);
    }

    /** A session over the pack files that imports {@code prelude} and the avel library into every module. */
    public static AvelShaderSession session(AvelShaderSession.Sources packFiles, String prelude) {
        String library = AvelShaderResources.loadLibrary(LIBRARY_RESOURCE);
        AvelShaderSession.Sources sources = path -> path.equals(AvelHostPrelude.PATH) ? prelude : path.equals(LIBRARY_PATH) ? library : packFiles.read(path);
        return new AvelShaderSession(sources, List.of(new ImplicitImport(AvelHostPrelude.PATH, null), new ImplicitImport(LIBRARY_PATH, LIBRARY_ALIAS)));
    }

    /** Values the player chose for the options of the checked modules, by the option names the pack menu shows. */
    public static Map<SymbolId, Literal> optionValues(AvelShaderSession.Result checked, AvelOptionSet options) {
        Map<SymbolId, Literal> values = new HashMap<>();
        for (AvelShaderModule module : checked.modules().values()) {
            for (Option option : module.options()) {
                String chosen = options.value(option.id().name());
                Literal value = chosen == null ? null : literal(option, chosen);
                if (value != null) values.put(option.id(), value);
            }
        }
        return values;
    }

    public static AvelPack load(AvelPackSource source, Map<String, String> optionDefaults, Map<String, String> userValues, String requestedProfile) throws IOException, AvelPackException {
        String root = AvelPackManifest.root(source);
        Map<String, String> files = sources(source);
        if (!files.containsKey(root)) throw problem(source, AvelPackManifest.FILE + ": source names " + root + ", which is not in the pack");
        AvelShaderSession.Result checked = session(files::get, prelude(false, Map.of(), List.of())).check(root);
        List<AvelShaderModule> modules = new ArrayList<>();
        checked.modules().forEach((path, module) -> {
            if (!path.startsWith(AvelShaderSession.HOST_NAMESPACE)) modules.add(module);
        });
        Menu menu = checked.menu();
        Map<String, String> entries = new LinkedHashMap<>();
        Map<String, AvelOption> options = options(modules, entries);
        Map<String, Map<String, String>> profiles = profiles(menu);
        screens(menu, entries);
        AvelOptionSet optionSet = AvelOptionSelection.select(options, profiles, requestedProfile, optionDefaults, userValues).toOptionSet();
        Map<String, String> constants = new TreeMap<>();
        AvelShaderSpecialization specialization = new AvelShaderSpecialization(optionValues(checked, optionSet), Set.of(), null);
        AvelNativeSettingsReader settings = new AvelNativeSettingsReader(modules, specialization, new ArrayList<AvelShaderProblem>());
        shadow(settings.shadow(), entries, constants);
        world(settings.world(), entries, constants);
        resources(modules, entries);
        Map<String, String> dimensionEntries = new LinkedHashMap<>();
        List<AvelDimension> dimensions = new ArrayList<>(List.of(AvelDimension.ROOT));
        for (AvelShaderModule module : modules) {
            for (Dimension dimension : module.dimensions()) {
                dimensionEntries.put("dimension." + dimension.id().name(), String.join(" ", dimension.ids()));
                dimensions.add(new AvelDimension(dimension.id().name()));
            }
        }
        Map<AvelDimension, Map<AvelProgramId, AvelProgramSource>> programs = new LinkedHashMap<>();
        Map<AvelDimension, Map<AvelProgramId, AvelComputeChain>> computeChains = new LinkedHashMap<>();
        for (AvelDimension dimension : dimensions) {
            programs.put(dimension, Map.of());
            computeChains.put(dimension, Map.of());
        }
        AvelPackProperties properties = AvelPropertiesParser.buildProperties(entries, Map.of(), entries, dimensionEntries, profiles, condition -> true, Set.of());
        AvelNativeSurface surface = AvelNativeSurface.of(modules);
        AvelMenuStyle style = menuStyle(source, checked);
        return new AvelPack(source.name(), properties, new AvelPackConstants(Collections.unmodifiableMap(constants)), Collections.unmodifiableMap(programs), optionSet, AvelNativeMaterials.of(modules), List.copyOf(dimensions), Collections.unmodifiableMap(computeChains), AvelPassDirectives.NONE, diagnostics(surface), contents(checked, specialization, surface), true, style, texts(menu));
    }

    private static List<String> diagnostics(AvelNativeSurface surface) {
        if (surface.targetOf(0) != null) return List.of();
        return List.of("no target declares surface(color), surface(gamma_color) or surface(albedo): mod shader hooks cannot read or change the colour of the frame");
    }

    /** A pass whose condition depends on a live option counts, since the option can turn it on without a reload. */
    private static AvelPackContents contents(AvelShaderSession.Result checked, AvelShaderSpecialization specialization, AvelNativeSurface surface) {
        List<AvelShaderModule> modules = List.copyOf(checked.modules().values());
        boolean hasSky = false;
        boolean hasShadows = false;
        boolean hasCompute = false;
        for (AvelShaderSession.PlacedPass placed : checked.pipeline()) {
            Pass pass = placed.pass();
            if (pass.condition() != null && AvelShaderLinker.fold(modules, pass.condition(), specialization) instanceof Literal literal && !literal.booleanValue()) continue;
            boolean isMainView = pass.view().equals(Pass.MAIN_VIEW);
            hasSky |= isMainView && (pass.geometry().contains(AvelGraphGeometry.SKY) || pass.geometry().contains(AvelGraphGeometry.CELESTIAL));
            hasShadows |= !isMainView;
            hasCompute |= pass.kind() == PassKind.COMPUTE;
        }
        return new AvelPackContents(hasSky, hasShadows, hasCompute, surface.layout());
    }

    private static Map<String, AvelOption> options(List<AvelShaderModule> modules, Map<String, String> entries) {
        Map<String, AvelOption> options = new LinkedHashMap<>();
        List<String> sliders = new ArrayList<>();
        for (AvelShaderModule module : modules) {
            for (Option option : module.options()) {
                String name = option.id().name();
                boolean isBoolean = option.type().equals(AvelShaderType.BOOL);
                List<String> allowed = new ArrayList<>(option.values().size());
                if (!isBoolean) {
                    for (Literal value : option.values()) allowed.add(value.spelling());
                }
                AvelOptionSet.Kind kind = isBoolean ? AvelOptionSet.Kind.TOGGLE : AvelOptionSet.Kind.DEFINE;
                options.putIfAbsent(name, new AvelOption(name, kind, option.type().toString(), option.defaultValue().spelling(), List.copyOf(allowed), SHADERS + option.id().module()));
                if (option.isSlider()) sliders.add(name);
                if (option.role() != null) entries.put(ROLE_PREFIX + option.role(), name);
            }
        }
        if (!sliders.isEmpty()) entries.put("sliders", String.join(" ", sliders));
        return Collections.unmodifiableMap(options);
    }

    private static Map<String, Map<String, String>> profiles(Menu menu) {
        Map<String, Map<String, String>> profiles = new LinkedHashMap<>();
        for (Profile profile : menu.profiles()) {
            Map<String, String> values = new LinkedHashMap<>();
            menu.values(profile).forEach((option, value) -> values.put(option.name(), value.spelling()));
            profiles.put(profile.name(), Collections.unmodifiableMap(values));
        }
        return Collections.unmodifiableMap(profiles);
    }

    private static void screens(Menu menu, Map<String, String> entries) {
        for (Screen screen : menu.screens()) {
            List<String> items = new ArrayList<>(screen.items().size());
            for (ScreenItem item : screen.items()) items.add(screenItem(item));
            String key = screen.name().equals(Menu.MAIN_SCREEN) ? MAIN_SCREEN_KEY : SCREEN_PREFIX + screen.name();
            entries.put(key, String.join(" ", items));
            if (screen.columns().isPresent()) entries.put(key + COLUMNS_SUFFIX, Integer.toString(screen.columns().getAsInt()));
        }
    }

    private static String screenItem(ScreenItem item) {
        if (item instanceof ScreenItem.OptionRow row) return row.option().name();
        if (item instanceof ScreenItem.Link link) return "[" + link.screen() + "]";
        if (item instanceof ScreenItem.ProfileSwitch) return PROFILE_ITEM;
        return item instanceof ScreenItem.Gap ? EMPTY_ITEM : OTHERS_ITEM;
    }

    private static void shadow(AvelNativeShadowSettings shadow, Map<String, String> entries, Map<String, String> constants) {
        constants.put("shadowMapResolution", Integer.toString(shadow.resolution()));
        constants.put("shadowDistance", Float.toString(shadow.distance()));
        constants.put("shadowDistanceRenderMul", Float.toString(shadow.renderDistanceMul()));
        constants.put("entityShadowDistanceMul", Float.toString(shadow.entityDistanceMul()));
        if (shadow.distortion().isPresent()) constants.put("shadowDistortion", Double.toString(shadow.distortion().getAsDouble()));
        constants.put("shadowHardwareFiltering", Boolean.toString(shadow.hardwareFiltering()));
        entries.put("shadowTerrain", Boolean.toString(shadow.terrain()));
        entries.put("shadowTranslucent", Boolean.toString(shadow.translucent()));
        entries.put("shadowEntities", Boolean.toString(shadow.entities()));
        entries.put("shadowPlayer", Boolean.toString(shadow.player()));
        entries.put("shadowBlockEntities", Boolean.toString(shadow.blockEntities()));
        entries.put(AvelDistantHorizonsPrograms.SHADOW_FLAG, Boolean.toString(shadow.distant()));
    }

    private static void world(AvelNativeWorldSettings world, Map<String, String> entries, Map<String, String> constants) {
        entries.put("sun", Boolean.toString(world.sun()));
        entries.put("moon", Boolean.toString(world.moon()));
        entries.put("stars", Boolean.toString(world.stars()));
        entries.put("sky", Boolean.toString(world.sky()));
        if (world.clouds() != AvelNativeWorldSettings.Clouds.PLAYER) entries.put("clouds", world.clouds().name().toLowerCase(Locale.ROOT));
        entries.put("weather", Boolean.toString(world.weather()));
        entries.put("weatherParticles", Boolean.toString(world.weatherParticles()));
        entries.put("dynamicHandLight", Boolean.toString(world.dynamicHandLight()));
        entries.put("vignette", Boolean.toString(world.vignette()));
        entries.put("underwaterOverlay", Boolean.toString(world.underwaterOverlay()));
        entries.put("separateAo", Boolean.toString(world.separateAo()));
        entries.put("oldLighting", Boolean.toString(world.oldLighting()));
        entries.put("separateEntityDraws", Boolean.toString(world.separateEntityDraws()));
        constants.put("sunPathRotation", Float.toString(world.sunPathRotation()));
    }

    /** Uniforms the CPU computes, variables, and textures read from files: the resources the frame takes from the properties. */
    private static void resources(List<AvelShaderModule> modules, Map<String, String> entries) {
        for (AvelShaderModule module : modules) {
            for (Resource uniform : module.computedUniforms()) entries.put("uniform." + uniform.type() + "." + uniform.id().name(), uniform.source());
            for (Resource resource : module.resources()) {
                if (resource.kind() == ResourceKind.TEXTURE && !resource.source().isEmpty() && isFile(resource.source())) entries.put("customTexture." + resource.id().name(), texture(resource));
            }
            for (Attribute setting : module.settings()) {
                if (!setting.name().startsWith(VARIABLE_SETTING)) continue;
                String name = setting.name().substring(VARIABLE_SETTING.length());
                entries.put(VARIABLE_SETTING + setting.arguments().get(0) + "." + name, setting.arguments().get(1));
            }
        }
    }

    /** Core shader modules bind textures by unit number; those are no files. */
    private static boolean isFile(String source) {
        return !Character.isDigit(source.charAt(0));
    }

    /** A file, or a raw file in the {@code customTexture} form: path, shape, format, size, pixel layout and type. */
    private static String texture(Resource resource) {
        if (resource.pixels() == null) return resource.source();
        int dimensions = ((AvelShaderType.Opaque) resource.type()).dimension().coordinates;
        AvelGraphSize.Fixed size = (AvelGraphSize.Fixed) resource.sizes().get(0).size();
        String extent = dimensions == 1 ? Integer.toString(size.width()) : dimensions == 2 ? size.width() + " " + size.height() : size.width() + " " + size.height() + " " + size.depth();
        return resource.source() + " TEXTURE_" + dimensions + "D " + resource.format() + " " + extent + " " + resource.pixels().layout() + " " + resource.pixels().type();
    }

    private static AvelMenuStyle menuStyle(AvelPackSource source, AvelShaderSession.Result checked) throws IOException, AvelPackException {
        Menu menu = checked.menu();
        if (menu.colors().isEmpty() && checked.layers().isEmpty()) return null;
        AvelMenuStyle style = AvelMenuStyle.create(MENU_STYLE).on(AvelMenuScreen.OPTIONS);
        for (AvelMenuColor color : AvelMenuColor.values()) {
            Integer argb = menu.colors().get(color.key());
            if (argb != null) style = style.color(color, argb);
        }
        List<AvelMenuLayer> layers;
        try {
            layers = AvelMenuLayers.layers(checked, path -> picture(source, path));
        } catch (IllegalArgumentException exception) {
            throw problem(source, exception.getMessage());
        }
        for (AvelMenuLayer layer : layers) style = style.layer(layer);
        return style;
    }

    private static byte[] picture(AvelPackSource source, String path) throws IOException {
        byte[] png = source.readBytes(SHADERS + path);
        if (png == null) throw new FileNotFoundException("menu picture " + path + " is not in the pack");
        return png;
    }

    private static Map<String, Map<String, String>> texts(Menu menu) {
        Map<String, Map<String, String>> texts = new LinkedHashMap<>();
        for (Text text : menu.texts()) texts.computeIfAbsent(text.language(), language -> new LinkedHashMap<>()).put(text.key(), text.text());
        texts.replaceAll((language, keys) -> Collections.unmodifiableMap(keys));
        return Collections.unmodifiableMap(texts);
    }

    /** The chosen value as the checker stores the option's values, so a float value compares equal after its spelling round trip. */
    private static Literal literal(Option option, String chosen) {
        Literal fallback = option.defaultValue();
        double value;
        if (chosen.equals("true") || chosen.equals("false")) {
            value = Boolean.parseBoolean(chosen) ? 1.0 : 0.0;
        } else {
            try {
                value = AvelShaderConstants.normalize(fallback.type().scalar(), Double.parseDouble(chosen));
            } catch (NumberFormatException notANumber) {
                return null;
            }
        }
        Literal literal = new Literal(fallback.type(), value, fallback.location());
        if (option.values().isEmpty()) return literal;
        for (Literal allowed : option.values()) {
            if (allowed.value() == value) return literal;
        }
        return null;
    }

    private static AvelPackException problem(AvelPackSource source, String message) {
        return new AvelPackException("Shader pack " + source.name() + " has 1 problem(s): " + message, List.of(message));
    }
}
