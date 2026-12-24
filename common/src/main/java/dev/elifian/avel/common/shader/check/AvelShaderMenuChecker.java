package dev.elifian.avel.common.shader.check;

import dev.elifian.avel.common.shader.ir.AvelShaderIr.Layer;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.LayerBlend;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.LayerFill;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.LayerFit;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.LayerPlace;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Literal;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Menu;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Option;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Profile;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Screen;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.ScreenItem;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.SymbolId;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Text;
import dev.elifian.avel.common.shader.syntax.AvelShaderLocation;
import dev.elifian.avel.common.shader.syntax.AvelShaderSyntax;
import dev.elifian.avel.common.shader.type.AvelShaderType.Numeric;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Checks the option menu declarations of one module: menu colours, profiles, screens, texts and the attributes of menu
 * layers. Options are named by their plain names among those the module sees. What needs every module (screen links,
 * layer pages, profile parents, screen and profile text keys, roles, reachability) is checked by the session.
 */
final class AvelShaderMenuChecker {
    private static final List<String> COLORS = List.of("accent", "accentLight", "accentDark", "text", "muted", "error", "row", "header", "hover", "highlight", "focus", "title", "tooltip", "scrollTrack", "scrollThumb");
    private static final Pattern COLOR = Pattern.compile("\"#([0-9A-Fa-f]{6}|[0-9A-Fa-f]{8})\"");
    private static final Pattern LANGUAGE = Pattern.compile("[a-z]{2,3}_[a-z0-9]{2,3}");
    private static final Pattern NAME = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*");
    private static final List<String> LAYER_ATTRIBUTES = List.of("color", "texture", "place", "blend", "fit", "opacity", "pages");
    private static final String COMMENT = ".comment";
    private static final String TEXT_KEYS = "option.X, option.X.comment, value.X.<value>, prefix.X, suffix.X, screen.S, screen.S.comment, profile.P, profile.P.comment and profile.comment";

    private final AvelShaderChecker checker;
    private final Map<String, Integer> colors = new LinkedHashMap<>();
    private final List<Screen> screens = new ArrayList<>();
    private final List<Profile> profiles = new ArrayList<>();
    private final List<Text> texts = new ArrayList<>();

    AvelShaderMenuChecker(AvelShaderChecker checker) {
        this.checker = checker;
    }

    Menu menu() {
        return new Menu(Collections.unmodifiableMap(new LinkedHashMap<>(this.colors)), List.copyOf(this.screens), List.copyOf(this.profiles), List.copyOf(this.texts));
    }

    /** True when {@code value} is one the option takes; a bool option takes both. */
    static boolean isValue(Option option, Literal value) {
        if (option.values().isEmpty()) return true;
        for (Literal candidate : option.values()) {
            if (candidate.value() == value.value()) return true;
        }
        return false;
    }

    void colors(AvelShaderSyntax.Settings block) {
        for (AvelShaderSyntax.Setting setting : block.settings()) {
            if (!COLORS.contains(setting.key())) {
                this.checker.problem(setting.location(), "unknown menu colour " + setting.key() + "; the menu takes " + String.join(", ", COLORS));
                continue;
            }
            Integer color = color(setting.value());
            if (color == null) this.checker.problem(setting.location(), "menu colour " + setting.key() + " takes \"#RRGGBB\" or \"#AARRGGBB\", not " + setting.value());
            else if (this.colors.put(setting.key(), color) != null) this.checker.problem(setting.location(), "menu colour " + setting.key() + " is set twice");
        }
    }

    void profile(AvelShaderSyntax.Profile syntax) {
        Map<String, Option> visible = this.checker.visibleOptions();
        Map<SymbolId, Literal> values = new LinkedHashMap<>();
        for (AvelShaderSyntax.Setting setting : syntax.values()) {
            Option option = visible.get(setting.key());
            if (option == null) {
                this.checker.problem(setting.location(), "profile " + syntax.name() + " sets " + setting.key() + ", which is not an option");
                continue;
            }
            Literal value = this.checker.literal(setting.value(), (Numeric) option.type(), setting.location());
            if (value == null) continue;
            if (!isValue(option, value)) this.checker.problem(setting.location(), "profile " + syntax.name() + " sets " + setting.key() + " to " + value.spelling() + ", which is not one of its values");
            else if (values.put(option.id(), value) != null) this.checker.problem(setting.location(), "profile " + syntax.name() + " sets " + setting.key() + " twice");
        }
        this.profiles.add(new Profile(syntax.name(), syntax.parent(), Collections.unmodifiableMap(values), syntax.location()));
    }

    /* The words profile, empty and others are the profile switch, a blank cell and every unplaced option; any other word is an option or, for the session to resolve, a screen. */
    void screen(AvelShaderSyntax.Screen syntax) {
        OptionalInt columns = OptionalInt.empty();
        for (AvelShaderSyntax.Attribute attribute : syntax.attributes()) {
            if (!attribute.name().equals("columns")) {
                this.checker.problem(attribute.location(), "unknown screen attribute " + attribute.name() + "; screens take columns");
                continue;
            }
            if (columns.isPresent()) {
                this.checker.problem(attribute.location(), "screen " + syntax.name() + " already has columns(...)");
                continue;
            }
            Integer count = attribute.arguments().size() == 1 ? this.checker.wholeOf(attribute.arguments().get(0), attribute.location()) : null;
            if (count == null || count < 1) this.checker.problem(attribute.location(), "columns takes a positive whole number, like columns(2)");
            else columns = OptionalInt.of(count);
        }
        Map<String, Option> visible = this.checker.visibleOptions();
        List<ScreenItem> items = new ArrayList<>();
        Set<SymbolId> placed = new HashSet<>();
        for (AvelShaderSyntax.ScreenItem item : syntax.items()) {
            switch (item.name()) {
                case "profile" -> items.add(new ScreenItem.ProfileSwitch(item.location()));
                case "empty" -> items.add(new ScreenItem.Gap(item.location()));
                case "others" -> items.add(new ScreenItem.Others(item.location()));
                default -> {
                    Option option = visible.get(item.name());
                    if (option == null) items.add(new ScreenItem.Link(item.name(), item.location()));
                    else if (!placed.add(option.id())) this.checker.problem(item.location(), "screen " + syntax.name() + " places " + item.name() + " twice");
                    else items.add(new ScreenItem.OptionRow(option.id(), item.location()));
                }
            }
        }
        this.screens.add(new Screen(syntax.name(), columns, List.copyOf(items), syntax.location()));
    }

    void text(AvelShaderSyntax.Text syntax) {
        if (!LANGUAGE.matcher(syntax.language()).matches()) this.checker.problem(syntax.location(), "text takes a language code like en_us or ru_ru, not " + syntax.language());
        Map<String, Option> visible = this.checker.visibleOptions();
        for (AvelShaderSyntax.Setting setting : syntax.texts()) {
            if (this.isTextKey(setting.key(), visible, setting.location())) this.texts.add(new Text(syntax.language(), setting.key(), setting.value(), setting.location()));
        }
    }

    private boolean isTextKey(String key, Map<String, Option> visible, AvelShaderLocation location) {
        int dot = key.indexOf('.');
        String kind = dot < 0 ? key : key.substring(0, dot);
        String rest = dot < 0 ? "" : key.substring(dot + 1);
        switch (kind) {
            case "option" -> {
                return this.textOption(key, withoutComment(rest), visible, location) != null;
            }
            case "prefix", "suffix" -> {
                return this.textOption(key, rest, visible, location) != null;
            }
            case "value" -> {
                int split = rest.indexOf('.');
                if (split < 0) break;
                Option option = this.textOption(key, rest.substring(0, split), visible, location);
                if (option == null) return false;
                String text = rest.substring(split + 1);
                Literal value = this.checker.literal(text, (Numeric) option.type(), location);
                if (value == null) return false;
                if (isValue(option, value)) return true;
                this.checker.problem(location, "text key " + key + " names value " + text + ", which is not one of the values of " + option.id().name());
                return false;
            }
            case "screen", "profile" -> {
                if (NAME.matcher(withoutComment(rest)).matches()) return true;
            }
            default -> {
            }
        }
        this.checker.problem(location, "unknown text key " + key + "; keys are " + TEXT_KEYS);
        return false;
    }

    private Option textOption(String key, String name, Map<String, Option> visible, AvelShaderLocation location) {
        Option option = visible.get(name);
        if (option == null) this.checker.problem(location, "text key " + key + " names " + name + ", which is not an option");
        return option;
    }

    /** The name a {@code screen.} or {@code profile.} text key names. */
    static String keyName(String key) {
        return withoutComment(key.substring(key.indexOf('.') + 1));
    }

    private static String withoutComment(String name) {
        return name.endsWith(COMMENT) ? name.substring(0, name.length() - COMMENT.length()) : name;
    }

    /* A layer draws one thing: its { } body, color(...) or texture(...). */
    Layer layer(AvelShaderSyntax.Layer syntax, List<String> entries) {
        String name = syntax.name();
        LayerFill fill = syntax.body() == null ? null : new LayerFill.Code();
        String texture = null;
        LayerPlace place = LayerPlace.BACKGROUND;
        LayerBlend blend = LayerBlend.ALPHA;
        LayerFit fit = null;
        float opacity = 1.0f;
        List<String> pages = List.of();
        Set<String> seen = new HashSet<>();
        for (AvelShaderSyntax.Attribute attribute : syntax.attributes()) {
            if (!LAYER_ATTRIBUTES.contains(attribute.name())) {
                this.checker.problem(attribute.location(), "unknown layer attribute " + attribute.name() + "; layers take " + String.join(", ", LAYER_ATTRIBUTES.subList(0, LAYER_ATTRIBUTES.size() - 1)) + " and pages");
                continue;
            }
            if (!seen.add(attribute.name())) {
                this.checker.problem(attribute.location(), "layer " + name + " already has " + attribute.name() + "(...)");
                continue;
            }
            List<String> arguments = attribute.arguments();
            switch (attribute.name()) {
                case "color" -> {
                    LayerFill gradient = this.gradient(attribute);
                    if (gradient != null) fill = this.secondFill(name, fill, gradient, attribute.location());
                }
                case "texture" -> {
                    if (arguments.size() == 1 && arguments.get(0).length() > 2 && arguments.get(0).startsWith("\"") && arguments.get(0).endsWith("\"")) {
                        texture = arguments.get(0).substring(1, arguments.get(0).length() - 1);
                        fill = this.secondFill(name, fill, new LayerFill.Picture(texture, LayerFit.STRETCH), attribute.location());
                    } else {
                        this.checker.problem(attribute.location(), "texture takes the quoted path of a PNG in the pack, like texture(\"menu/bg.png\")");
                    }
                }
                case "place" -> place = this.word(attribute, LayerPlace.values(), place);
                case "blend" -> blend = this.word(attribute, LayerBlend.values(), blend);
                case "fit" -> fit = this.word(attribute, LayerFit.values(), LayerFit.STRETCH);
                case "opacity" -> {
                    Double value = arguments.size() == 1 ? this.checker.numberOf(arguments.get(0), attribute.location()) : null;
                    if (value == null || value < 0.0 || value > 1.0) this.checker.problem(attribute.location(), "opacity takes a number from 0 to 1");
                    else opacity = value.floatValue();
                }
                case "pages" -> {
                    if (arguments.isEmpty() || !arguments.stream().allMatch(page -> NAME.matcher(page).matches())) this.checker.problem(attribute.location(), "pages names the screens the layer shows on, like pages(main, LAVA)");
                    else pages = List.copyOf(arguments);
                }
                default -> throw new IllegalStateException(attribute.name());
            }
        }
        if (fill == null) {
            this.checker.problem(syntax.location(), "layer " + name + " draws nothing; give it a { } body, color(...) or texture(...)");
            fill = new LayerFill.Gradient(0, 0);
        }
        if (fit != null) {
            if (fill instanceof LayerFill.Picture picture) fill = new LayerFill.Picture(picture.path(), fit);
            else this.checker.problem(syntax.location(), "fit(...) is for texture layers; layer " + name + " has no texture(...)");
        }
        return new Layer(name, entries, fill, place, blend, opacity, pages, syntax.location());
    }

    private LayerFill secondFill(String layer, LayerFill fill, LayerFill added, AvelShaderLocation location) {
        if (fill == null) return added;
        this.checker.problem(location, "layer " + layer + " draws one thing: a { } body, color(...) or texture(...)");
        return fill;
    }

    private LayerFill gradient(AvelShaderSyntax.Attribute attribute) {
        List<String> arguments = attribute.arguments();
        Integer top = arguments.isEmpty() || arguments.size() > 2 ? null : color(arguments.get(0));
        Integer bottom = top == null ? null : color(arguments.get(arguments.size() - 1));
        if (bottom != null) return new LayerFill.Gradient(top, bottom);
        this.checker.problem(attribute.location(), "color takes one colour, or a top and a bottom colour, each \"#RRGGBB\" or \"#AARRGGBB\"");
        return null;
    }

    private <E extends Enum<E>> E word(AvelShaderSyntax.Attribute attribute, E[] values, E fallback) {
        List<String> names = new ArrayList<>();
        for (E value : values) {
            String lowercase = value.name().toLowerCase(Locale.ROOT);
            if (attribute.arguments().size() == 1 && attribute.arguments().get(0).equals(lowercase)) return value;
            names.add(lowercase);
        }
        this.checker.problem(attribute.location(), attribute.name() + " takes " + String.join(", ", names.subList(0, names.size() - 1)) + " or " + names.get(names.size() - 1));
        return fallback;
    }

    /** The ARGB value of a quoted {@code "#RRGGBB"} or {@code "#AARRGGBB"}, null for any other text. */
    private static Integer color(String quoted) {
        if (!COLOR.matcher(quoted).matches()) return null;
        String hex = quoted.substring(2, quoted.length() - 1);
        long value = Long.parseLong(hex, 16);
        return (int) (hex.length() == 6 ? 0xFF000000L | value : value);
    }
}
