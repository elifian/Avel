package dev.elifian.avel.common.pack.convert;

import dev.elifian.avel.common.pack.AvelPack;
import dev.elifian.avel.common.pack.convert.AvelSourceLexer.Token;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Binary;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Expr;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Literal;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Name;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Paren;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Ternary;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Unary;
import dev.elifian.avel.common.pack.option.AvelOptionSet.AvelOption;
import dev.elifian.avel.common.pack.option.AvelOptionSet.Kind;
import dev.elifian.avel.common.pack.program.AvelDistantHorizonsPrograms;
import dev.elifian.avel.common.pack.properties.AvelPackConstants;
import dev.elifian.avel.common.pack.properties.AvelPackProperties;
import dev.elifian.avel.common.pack.properties.AvelPackProperties.AvelExpressionBinding;
import dev.elifian.avel.common.shader.type.AvelShaderType;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The parts of an Iris pack outside its shader code: options and their menu, shaders.properties conditions, targets,
 * textures, custom uniforms, dimensions and the world and shadow settings, printed as AvelSL declarations.
 */
final class AvelPackSettings implements AvelSourceParser.Options {
    private static final Pattern NUMBER = Pattern.compile("-?(\\d+\\.?\\d*|\\.\\d+)([eE][-+]?\\d+)?[fF]?");
    private static final Pattern INTEGER = Pattern.compile("-?\\d+");
    private static final Pattern BUFFER_NAME = Pattern.compile("colortex(\\d+)|(gcolor|gdepth|gnormal|composite|gaux1|gaux2|gaux3|gaux4)");
    /** Option value combinations {@link #decided} tries before it gives up: twelve toggles, or three options of eight values and two toggles. */
    private static final int DECIDE_LIMIT = 4096;
    private static final Pattern LANG_KEY = Pattern.compile("(option|value|prefix|suffix|screen|profile)\\.[A-Za-z0-9_.\\-]+");
    private static final Pattern SIMPLE_NAME = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*");
    private static final List<String> LEGACY_BUFFERS = List.of("gcolor", "gdepth", "gnormal", "composite", "gaux1", "gaux2", "gaux3", "gaux4");
    private static final Map<String, Integer> RAW_TEXTURE_SIZES = Map.of("TEXTURE_2D", 2, "TEXTURE_RECTANGLE", 2, "TEXTURE_3D", 3);
    private static final List<String> WORLD_SETTINGS = List.of("sun", "moon", "stars", "sky", "clouds", "weather", "weatherParticles", "dynamicHandLight", "vignette", "underwaterOverlay", "separateAo", "oldLighting", "separateEntityDraws");
    /** Macros Iris defines by the mods present; a converted pack reads the host bool of the same name when it compiles. */
    static final Set<String> HOST_TOGGLES = Set.of(AvelDistantHorizonsPrograms.MACRO);
    private static final Map<String, String> SHADOW_SETTINGS = new LinkedHashMap<>();
    private static final Set<String> CONSTANT_SETTINGS = Set.of("sunPathRotation", "shadowMapResolution", "shadowDistance", "shadowDistanceRenderMul", "entityShadowDistanceMul");
    private static final String PROPERTIES = "shaders.properties";

    static {
        SHADOW_SETTINGS.put("resolution", "shadowMapResolution");
        SHADOW_SETTINGS.put("distance", "shadowDistance");
        SHADOW_SETTINGS.put("renderDistanceMul", "shadowDistanceRenderMul");
        SHADOW_SETTINGS.put("entityDistanceMul", "entityShadowDistanceMul");
        SHADOW_SETTINGS.put("terrain", "shadowTerrain");
        SHADOW_SETTINGS.put("translucent", "shadowTranslucent");
        SHADOW_SETTINGS.put("entities", "shadowEntities");
        SHADOW_SETTINGS.put("player", "shadowPlayer");
        SHADOW_SETTINGS.put("blockEntities", "shadowBlockEntities");
        SHADOW_SETTINGS.put("distant", AvelDistantHorizonsPrograms.SHADOW_FLAG);
    }

    /** An option as AvelSL declares it; {@code values} are AvelSL literals and empty for a bool. */
    record Declared(AvelOption option, String type, String defaultValue, List<String> values) {
    }

    /** A pack texture from shaders.properties; {@code stage} is empty for every stage. */
    record PackTexture(String stage, String sampler, String name, String declaration, boolean isVolume) {
    }

    /** A pack image from shaders.properties, which code reads as {@code sampler} and writes as {@code name}. */
    record PackImage(String name, String sampler, String format, boolean isVolume, String declaration) {
    }

    /** A shaders.properties entry under the option condition of its {@code #if} branches; a later entry of a key overrides an earlier one. */
    record Entry(String key, String value, Expr guard) {
    }

    private final AvelPackProperties properties;
    private final AvelPackConstants constants;
    private final Map<String, String> environment;
    private final Map<String, String> numericMacros;
    private final List<String> notes;
    private final Map<String, Declared> options = new LinkedHashMap<>();
    private final Map<String, Expr> enabled = new HashMap<>();
    private final List<Entry> entries = new ArrayList<>();
    private final List<AvelExpressionBinding> customUniforms;
    private final List<AvelExpressionBinding> variables;
    private final List<PackTexture> textures = new ArrayList<>();
    private final List<PackImage> images = new ArrayList<>();
    /** Custom uniforms named like a host uniform get a {@code _} suffix: pack code reads its own expression, not Avel's value. */
    private final Map<String, String> uniformRenames = new HashMap<>();

    AvelPackSettings(AvelPack pack, String propertiesText, Map<String, String> temporal, Map<String, String> environment, Map<String, String> numericMacros, Set<String> hostNames, List<String> notes) {
        this.properties = pack.properties();
        this.constants = pack.constants();
        this.environment = environment;
        this.numericMacros = numericMacros;
        this.notes = notes;
        Set<String> placed = new LinkedHashSet<>(this.properties.sliders());
        this.properties.screens().values().forEach(placed::addAll);
        this.properties.profiles().values().forEach(profile -> placed.addAll(profile.keySet()));
        for (AvelOption option : pack.options().options().values()) {
            if (isUnplaced(option, placed)) continue;
            Declared declared = this.declare(option, temporal.getOrDefault(option.name(), option.defaultValue()));
            if (declared != null) this.options.put(option.name(), declared);
        }
        if (propertiesText != null) this.readConditions(propertiesText);
        for (Map.Entry<String, String> temporalSwitch : temporal.entrySet()) {
            if (!temporalSwitch.getKey().startsWith("program.")) continue;
            String program = temporalSwitch.getKey().substring(temporalSwitch.getKey().lastIndexOf('/') + 1).replaceFirst("^program\\.", "");
            this.enabled.put(program, Boolean.parseBoolean(temporalSwitch.getValue()) ? AvelSourcePreprocessor.TRUE : AvelSourcePreprocessor.FALSE);
        }
        this.collectTextures();
        this.collectImages();
        this.customUniforms = this.withOptionBindings("uniform.", this.properties.customUniforms());
        this.variables = this.withOptionBindings("variable.", this.properties.variables());
        for (AvelExpressionBinding uniform : this.customUniforms) {
            if (hostNames.contains(uniform.name())) this.uniformRenames.put(uniform.name(), uniform.name() + "_");
        }
    }

    /* Toggles and constants that no screen, slider or profile names are not options on Iris either. */
    private static boolean isUnplaced(AvelOption option, Set<String> placed) {
        boolean isFixed = option.kind() == Kind.TOGGLE || option.kind() == Kind.CONSTANT;
        return isFixed && !placed.isEmpty() && !placed.contains("*") && !placed.contains(option.name());
    }

    private Declared declare(AvelOption option, String defaultValue) {
        if (option.isBoolean()) return new Declared(option, "bool", Boolean.toString(defaultValue.equals("true") || defaultValue.equals("1")), List.of());
        List<String> values = new ArrayList<>(option.allowed());
        if (!values.contains(defaultValue)) values.add(0, defaultValue);
        List<String> numbers = new ArrayList<>();
        boolean isInteger = true;
        for (String value : values) {
            String number = this.number(value);
            if (number == null) {
                this.notes.add(option.sourcePath() + ": option " + option.name() + " has the value " + value + ", which is not a number; it stays a plain macro");
                return null;
            }
            isInteger &= INTEGER.matcher(number).matches();
            numbers.add(number);
        }
        String type = isInteger ? "int" : "float";
        Map<Double, String> literals = new LinkedHashMap<>();
        for (String number : numbers) literals.putIfAbsent(Double.parseDouble(literal(type, number)), literal(type, number));
        String defaultLiteral = literals.get(Double.parseDouble(literal(type, this.number(defaultValue))));
        return new Declared(option, type, defaultLiteral, new ArrayList<>(literals.values()));
    }

    /** A numeric option value, or the number a value macro such as {@code ACES} stands for. */
    private String number(String value) {
        if (NUMBER.matcher(value).matches()) return value;
        String macro = this.numericMacros.get(value);
        return macro != null && NUMBER.matcher(macro).matches() ? macro : null;
    }

    private static String literal(String type, String value) {
        String number = value.endsWith("f") || value.endsWith("F") ? value.substring(0, value.length() - 1) : value;
        if (number.startsWith(".")) number = "0" + number;
        if (number.startsWith("-.")) number = "-0" + number.substring(1);
        if (type.equals("float") && !number.contains(".") && !number.contains("e") && !number.contains("E")) return number + ".0";
        return number;
    }

    boolean isOption(String name) {
        return this.options.containsKey(name);
    }

    Set<String> optionNames() {
        return this.options.keySet();
    }

    /** Options the preprocessor keeps symbolic: true for a toggle, false for an option with values. */
    Map<String, Boolean> preprocessorOptions() {
        Map<String, Boolean> symbolic = new LinkedHashMap<>();
        for (Declared declared : this.options.values()) {
            if (declared.option().kind() != Kind.CONSTANT) symbolic.put(declared.option().name(), declared.option().kind() == Kind.TOGGLE);
        }
        return symbolic;
    }

    Set<String> constantOptions() {
        Set<String> names = new LinkedHashSet<>();
        for (Declared declared : this.options.values()) {
            if (declared.option().kind() == Kind.CONSTANT) names.add(declared.option().name());
        }
        return names;
    }

    AvelShaderType optionType(String name) {
        return switch (this.options.get(name).type()) {
            case "bool" -> AvelShaderType.BOOL;
            case "int" -> AvelShaderType.INT;
            default -> AvelShaderType.FLOAT;
        };
    }

    /* Option conditions. */

    @Override
    public boolean holdsByDefault(Expr condition) {
        return this.value(condition, Map.of()) != 0;
    }

    /**
     * Whether {@code condition} holds at every option values that satisfy all of {@code path}, by trying each combination
     * of the options both read: TRUE when it always holds, FALSE when it never does or no values satisfy the path, null
     * when it depends on the values, reads an option without a value list or reads too many options to try.
     */
    @Override
    public Boolean decided(Expr condition, List<Expr> path) {
        Set<String> read = new LinkedHashSet<>();
        this.collectOptions(condition, read);
        if (read.isEmpty()) return null;
        for (Expr step : path) this.collectOptions(step, read);
        List<String> names = new ArrayList<>(read);
        List<List<String>> values = new ArrayList<>(names.size());
        long combinations = 1;
        for (String name : names) {
            Declared declared = this.options.get(name);
            Set<String> allowed = new LinkedHashSet<>(declared.type().equals("bool") ? List.of("true", "false") : declared.values());
            if (allowed.isEmpty()) return null;
            allowed.add(declared.defaultValue());
            values.add(List.copyOf(allowed));
            combinations *= allowed.size();
            if (combinations > DECIDE_LIMIT) return null;
        }
        boolean canHold = false;
        boolean canFail = false;
        Map<String, String> assignment = new HashMap<>();
        int[] chosen = new int[names.size()];
        for (long combination = 0; combination < combinations; combination++) {
            for (int i = 0; i < names.size(); i++) assignment.put(names.get(i), values.get(i).get(chosen[i]));
            for (int i = 0; i < names.size() && ++chosen[i] == values.get(i).size(); i++) chosen[i] = 0;
            if (!path.stream().allMatch(step -> this.value(step, assignment) != 0)) continue;
            if (this.value(condition, assignment) != 0) canHold = true;
            else canFail = true;
            if (canHold && canFail) return null;
        }
        return canHold;
    }

    private void collectOptions(Expr expression, Set<String> names) {
        AvelSourceSyntax.walk(expression, node -> {
            if (node instanceof Name name && this.options.containsKey(name.name()) && this.options.get(name.name()).option().kind() != Kind.CONSTANT) names.add(name.name());
        });
    }

    private double value(Expr expression, Map<String, String> assignment) {
        if (expression instanceof Literal literal) return literalValue(literal.text());
        if (expression instanceof Paren paren) return this.value(paren.inner(), assignment);
        if (expression instanceof Name name) {
            String assigned = assignment.get(name.name());
            if (assigned != null) return literalValue(assigned);
            Declared declared = this.options.get(name.name());
            return declared == null ? 0 : literalValue(declared.defaultValue());
        }
        if (expression instanceof Unary unary) {
            double operand = this.value(unary.operand(), assignment);
            return switch (unary.operator()) {
                case "!" -> operand == 0 ? 1 : 0;
                case "-" -> -operand;
                case "~" -> ~(long) operand;
                default -> operand;
            };
        }
        if (expression instanceof Ternary ternary) return this.value(ternary.condition(), assignment) != 0 ? this.value(ternary.then(), assignment) : this.value(ternary.otherwise(), assignment);
        if (expression instanceof Binary binary) {
            double left = this.value(binary.left(), assignment);
            double right = this.value(binary.right(), assignment);
            return switch (binary.operator()) {
                case "&&" -> left != 0 && right != 0 ? 1 : 0;
                case "||" -> left != 0 || right != 0 ? 1 : 0;
                case "==" -> left == right ? 1 : 0;
                case "!=" -> left != right ? 1 : 0;
                case "<" -> left < right ? 1 : 0;
                case ">" -> left > right ? 1 : 0;
                case "<=" -> left <= right ? 1 : 0;
                case ">=" -> left >= right ? 1 : 0;
                case "+" -> left + right;
                case "-" -> left - right;
                case "*" -> left * right;
                case "/" -> right == 0 ? 0 : left / right;
                case "%" -> right == 0 ? 0 : left % right;
                default -> 0;
            };
        }
        return 0;
    }

    private static double literalValue(String text) {
        if (text.equals("true")) return 1;
        if (text.equals("false")) return 0;
        String number = text.replaceAll("[uUfF]$", "");
        try {
            if (number.startsWith("0x") || number.startsWith("0X")) return Long.parseLong(number.substring(2), 16);
            return Double.parseDouble(number);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** An option condition as an AvelSL bool: int and float options compare with zero. */
    Expr truth(Expr expression) {
        if (expression instanceof Paren paren) return new Paren(this.truth(paren.inner()));
        if (expression instanceof Unary unary && unary.operator().equals("!")) return new Unary("!", this.truth(unary.operand()));
        if (expression instanceof Binary binary && (binary.operator().equals("&&") || binary.operator().equals("||"))) return new Binary(binary.operator(), this.truth(binary.left()), this.truth(binary.right()));
        if (expression instanceof Name name && this.options.containsKey(name.name()) && !this.options.get(name.name()).type().equals("bool")) {
            return new Binary("!=", expression, new Literal(literal(this.options.get(name.name()).type(), "0")));
        }
        if (expression instanceof Literal literal && !literal.text().equals("true") && !literal.text().equals("false")) return new Literal(Boolean.toString(literalValue(literal.text()) != 0));
        return expression;
    }

    /** A shaders.properties condition over options; names that are no option take their environment value. */
    private Expr propertyCondition(String text) {
        List<Token> tokens = AvelSourceLexer.tokenize(text, PROPERTIES);
        List<Token> resolved = new ArrayList<>();
        boolean hasOption = false;
        for (int i = 0; i < tokens.size(); i++) {
            Token token = tokens.get(i);
            if (token.is("defined")) {
                boolean isParenthesized = i + 1 < tokens.size() && tokens.get(i + 1).is("(");
                int nameIndex = isParenthesized ? i + 2 : i + 1;
                if (nameIndex >= tokens.size()) break;
                String name = tokens.get(nameIndex).text();
                Declared declared = this.options.get(name);
                boolean isToggle = HOST_TOGGLES.contains(name) || declared != null && declared.option().kind() == Kind.TOGGLE;
                hasOption |= isToggle;
                String replacement = isToggle ? name : Boolean.toString(declared != null || this.environment.containsKey(name));
                resolved.add(token.withText(replacement));
                i = isParenthesized ? nameIndex + 1 : nameIndex;
                continue;
            }
            if (token.kind() == AvelSourceLexer.Kind.WORD && !token.is("true") && !token.is("false")) {
                if (this.options.containsKey(token.text())) {
                    hasOption = true;
                    resolved.add(token);
                } else {
                    // A macro defined without a value, like IS_IRIS, holds: packs write "&& IS_IRIS" to mean "on Iris".
                    String value = this.environment.getOrDefault(token.text(), "0");
                    String number = value.isEmpty() ? "1" : NUMBER.matcher(value).matches() ? value : "0";
                    resolved.add(new Token(AvelSourceLexer.Kind.NUMBER, number, token.file(), token.line(), token.comments(), token.trailing()));
                }
                continue;
            }
            resolved.add(token);
        }
        Expr parsed = AvelSourceParser.expression(resolved);
        if (parsed == null) {
            this.notes.add(PROPERTIES + ": condition " + text + " is not an expression; it is taken as true");
            return AvelSourcePreprocessor.TRUE;
        }
        if (!hasOption) return this.value(parsed, Map.of()) != 0 ? AvelSourcePreprocessor.TRUE : AvelSourcePreprocessor.FALSE;
        return this.truth(parsed);
    }

    private void readConditions(String text) {
        List<Expr> taken = new ArrayList<>();
        List<Expr> guards = new ArrayList<>();
        for (String line : text.replaceAll("\\\\\\R\\s*", " ").split("\\R")) {
            String stripped = line.strip();
            if (stripped.startsWith("#")) {
                String directive = stripped.substring(1).strip();
                String keyword = directive.split("\\s+", 2)[0];
                String argument = directive.substring(keyword.length()).strip();
                switch (keyword) {
                    case "if", "ifdef", "ifndef" -> {
                        Expr condition = this.propertyCondition(keyword.equals("if") ? argument : (keyword.equals("ifndef") ? "!" : "") + "defined(" + argument + ")");
                        taken.add(condition);
                        guards.add(condition);
                    }
                    case "elif", "else" -> {
                        if (guards.isEmpty()) continue;
                        int last = guards.size() - 1;
                        Expr earlier = taken.get(last);
                        Expr branch = keyword.equals("elif") ? this.propertyCondition(argument) : AvelSourcePreprocessor.TRUE;
                        guards.set(last, AvelSourcePreprocessor.and(AvelSourcePreprocessor.not(earlier), branch));
                        taken.set(last, AvelSourcePreprocessor.or(earlier, branch));
                    }
                    case "endif" -> {
                        if (guards.isEmpty()) continue;
                        guards.remove(guards.size() - 1);
                        taken.remove(taken.size() - 1);
                    }
                    default -> {
                    }
                }
                continue;
            }
            int equals = line.indexOf('=');
            if (equals <= 0) continue;
            String key = line.substring(0, equals).strip();
            Expr guard = AvelSourcePreprocessor.TRUE;
            for (Expr condition : guards) guard = AvelSourcePreprocessor.and(guard, condition);
            this.entries.add(new Entry(key, line.substring(equals + 1).strip(), guard));
            if (!key.startsWith("program.") || !key.endsWith(".enabled")) continue;
            String program = key.substring("program.".length(), key.length() - ".enabled".length());
            Expr value = this.propertyCondition(line.substring(equals + 1).strip());
            Expr previous = this.enabled.getOrDefault(program, AvelSourcePreprocessor.TRUE);
            this.enabled.put(program, AvelSourcePreprocessor.or(AvelSourcePreprocessor.and(guard, value), AvelSourcePreprocessor.and(AvelSourcePreprocessor.not(guard), previous)));
        }
    }

    /** The condition under which a program runs, {@code TRUE} when always and {@code FALSE} when never. */
    Expr enabled(String folder, String program) {
        Expr condition = this.enabled.get(folder.isEmpty() ? program : folder + "/" + program);
        return condition != null ? condition : this.enabled.getOrDefault(program, AvelSourcePreprocessor.TRUE);
    }

    static int bufferIndex(String buffer) {
        Matcher name = BUFFER_NAME.matcher(buffer);
        if (!name.matches()) return -1;
        return name.group(1) != null ? Integer.parseInt(name.group(1)) : LEGACY_BUFFERS.indexOf(name.group(2));
    }

    /** The arguments of a pass's blend(...), or null when the program keeps the default blend. */
    String blend(String program, Set<String> written) {
        List<String> parts = new ArrayList<>();
        String whole = this.properties.raw().get("blend." + program);
        if (whole != null) parts.add(whole.strip());
        String prefix = "blend." + program + ".";
        for (Map.Entry<String, String> property : this.properties.raw().entrySet()) {
            if (!property.getKey().startsWith(prefix)) continue;
            int index = bufferIndex(property.getKey().substring(prefix.length()));
            String target = "colortex" + index;
            if (index >= 0 && written.contains(target)) parts.add(target + ": " + property.getValue().strip());
        }
        return parts.isEmpty() ? null : String.join(", ", parts);
    }

    /** The scale of a fullscreen program from {@code scale.<program>}, or null. */
    String scale(String program) {
        String value = this.properties.raw().get("scale." + program);
        if (value == null) return null;
        String[] words = value.strip().split("\\s+");
        if (words.length != 1 || !NUMBER.matcher(words[0]).matches()) {
            this.notes.add(PROPERTIES + ": scale." + program + " = " + value.strip() + " is not converted; AvelSL scales a pass without an offset");
            return null;
        }
        String scale = literal("float", words[0]);
        return scale + ", " + scale;
    }

    /* Resources. */

    /**
     * Every texture any option values declare: a texture the defaults leave out is declared too, so the options that turn
     * on its readers find it. A name with another file under other options keeps the file of the defaults.
     */
    private void collectTextures() {
        Map<String, Entry> chosen = new LinkedHashMap<>();
        for (Entry entry : this.entries("texture.")) chosen.merge(entry.key(), entry, this::textureOfDefaults);
        for (Entry entry : this.entries("customTexture.")) chosen.merge(entry.key(), entry, this::textureOfDefaults);
        for (Entry entry : chosen.values()) {
            String key = entry.key();
            String value = entry.value();
            String[] parts = key.split("\\.");
            String stage;
            String sampler;
            String name;
            if (key.equals("texture.noise")) {
                stage = "";
                sampler = "noisetex";
                name = "noiseTexture";
            } else if (parts[0].equals("texture") && parts.length >= 3) {
                // texture.<stage>.<sampler>.<n> names the same sampler; Iris ignores the trailing parts
                stage = parts[1];
                sampler = parts[2];
                name = parts[1] + "_" + parts[2];
            } else if (parts.length == 2 && parts[0].equals("customTexture")) {
                stage = "";
                sampler = parts[1];
                name = parts[1];
            } else {
                this.notes.add(PROPERTIES + ": " + key + " is not converted");
                continue;
            }
            String[] words = value.split("\\s+");
            String path = words[0].startsWith("/") ? words[0].substring(1) : words[0];
            String declaration = "texture " + name + " = \"" + path + "\"";
            if (words.length > 1) {
                Integer dimensions = RAW_TEXTURE_SIZES.get(words[1]);
                if (dimensions == null || words.length != 5 + dimensions) {
                    this.notes.add(PROPERTIES + ": " + key + " = " + value + " is not converted; declare it as an AvelSL texture");
                    continue;
                }
                declaration += " format(" + words[2] + ") size(" + String.join(", ", List.of(words).subList(3, 3 + dimensions)) + ") pixel(" + words[3 + dimensions] + ", " + words[4 + dimensions] + ")";
            }
            this.textures.add(new PackTexture(stage, sampler, name, declaration + ";", words.length > 1 && words[1].equals("TEXTURE_3D")));
        }
    }

    private Entry textureOfDefaults(Entry earlier, Entry later) {
        if (earlier.value().equals(later.value())) return earlier;
        Entry kept = this.holdsByDefault(later.guard()) || !this.holdsByDefault(earlier.guard()) ? later : earlier;
        Entry other = kept == later ? earlier : later;
        this.notes.add(PROPERTIES + ": " + other.key() + " = " + other.value() + " under " + AvelSourcePrinter.expression(other.guard()) + " is not converted; AvelSL declares a texture once, so it keeps " + kept.value());
        return kept;
    }

    /** The entries of keys starting with {@code prefix}, in file order, without those no option values reach. */
    private List<Entry> entries(String prefix) {
        List<Entry> found = new ArrayList<>();
        for (Entry entry : this.entries) {
            if (entry.key().startsWith(prefix) && !entry.guard().equals(AvelSourcePreprocessor.FALSE)) found.add(entry);
        }
        return found;
    }

    /**
     * The entry at each value of the options and numeric macros its value names, each under the condition that picks it;
     * an option without a value list stands for its default.
     */
    private List<Entry> atOptionValues(Entry entry) {
        Matcher word = SIMPLE_NAME.matcher(entry.value());
        while (word.find()) {
            String name = word.group();
            Declared declared = this.options.get(name);
            String macro = this.numericMacros.get(name);
            if (declared == null && macro == null) continue;
            List<String> values = declared == null ? List.of(macro) : declared.values().isEmpty() ? List.of(declared.defaultValue()) : declared.values();
            List<Entry> expanded = new ArrayList<>();
            for (String value : values) {
                Expr guard = values.size() == 1 ? entry.guard() : AvelSourcePreprocessor.and(entry.guard(), new Binary("==", new Name(name), new Literal(value)));
                if (Boolean.FALSE.equals(this.decided(guard, List.of()))) continue;
                expanded.addAll(this.atOptionValues(new Entry(entry.key(), entry.value().replaceAll("\\b" + name + "\\b", value), guard)));
            }
            return expanded;
        }
        return List.of(entry);
    }

    /**
     * The custom uniforms or variables of the defaults, then those only other option values declare: their readers compile
     * only with those values, and a binding nobody reads costs nothing.
     */
    private List<AvelExpressionBinding> withOptionBindings(String prefix, List<AvelExpressionBinding> defaults) {
        List<AvelExpressionBinding> bindings = new ArrayList<>(defaults);
        Set<String> names = new HashSet<>();
        for (AvelExpressionBinding binding : defaults) names.add(binding.name());
        for (Entry entry : this.entries(prefix)) {
            String[] parts = entry.key().split("\\.", 3);
            if (parts.length != 3 || !names.add(parts[2])) continue;
            List<Entry> expanded = this.atOptionValues(entry);
            if (expanded.stream().map(Entry::value).distinct().count() > 1) this.notes.add(PROPERTIES + ": " + entry.key() + " differs between option values in a way a uniform expression can't pick; kept " + expanded.get(0).value());
            bindings.add(new AvelExpressionBinding(parts[1], parts[2], expanded.get(0).value()));
        }
        return bindings;
    }

    /**
     * The size attributes of the {@code bufferObject.N} storage buffers by binding, with a {@code when(...)} per option
     * value that gives another byte count.
     */
    Map<Integer, String> bufferSizes() {
        Map<Integer, List<Entry>> arms = new TreeMap<>();
        for (Entry entry : this.entries("bufferObject.")) {
            String binding = entry.key().substring("bufferObject.".length());
            if (binding.matches("\\d+")) arms.computeIfAbsent(Integer.parseInt(binding), key -> new ArrayList<>()).addAll(this.atOptionValues(entry));
        }
        Map<Integer, String> sizes = new HashMap<>();
        for (Map.Entry<Integer, List<Entry>> buffer : arms.entrySet()) sizes.put(buffer.getKey(), this.sizeChain(buffer.getValue(), entry -> "size(" + entry.value().strip().split("\\s+")[0] + ")"));
        return sizes;
    }

    /**
     * Images of {@code image.<name>} at every option value, each declared once with the size that picks its option values;
     * the readers of an image compile only under those values, so its other sizes never matter.
     */
    private void collectImages() {
        Map<String, List<Entry>> arms = new LinkedHashMap<>();
        for (Entry entry : this.entries("image.")) arms.computeIfAbsent(entry.key().substring("image.".length()), key -> new ArrayList<>()).addAll(this.atOptionValues(entry));
        for (Map.Entry<String, List<Entry>> image : arms.entrySet()) {
            List<Entry> entries = image.getValue();
            Entry ofDefaults = entries.stream().filter(entry -> this.holdsByDefault(entry.guard())).reduce((earlier, later) -> later).orElse(entries.get(0));
            String[] words = ofDefaults.value().strip().split("\\s+");
            boolean isValid = entries.stream().allMatch(entry -> entry.value().strip().split("\\s+").length == words.length) && (words.length == 8 || words.length == 9);
            if (!isValid) {
                this.notes.add(PROPERTIES + ": image." + image.getKey() + " = " + ofDefaults.value() + " is not converted");
                continue;
            }
            String format = words[2].toUpperCase(Locale.ROOT);
            boolean isRelative = Boolean.parseBoolean(words[5]);
            StringBuilder declaration = new StringBuilder("image ").append(image.getKey()).append(" : ").append(format).append(' ').append(this.sizeChain(entries, entry -> imageSize(entry.value().strip().split("\\s+"), isRelative)));
            if (!Boolean.parseBoolean(words[4])) declaration.append(" keep");
            this.images.add(new PackImage(image.getKey(), words[0], format, words.length == 9, declaration.append(';').toString()));
        }
    }

    private static String imageSize(String[] words, boolean isRelative) {
        List<String> size = List.of(words).subList(6, words.length);
        if (isRelative) return "scale(" + String.join(", ", size.stream().map(value -> literal("float", value)).toList()) + ")";
        return "size(" + String.join(", ", size) + ")";
    }

    /**
     * Size attributes over the entries of one resource, the one Iris takes last first, each with the when(...) that picks
     * it; the first entry closes the chain without one, as AvelSL needs a size for every option value.
     */
    private String sizeChain(List<Entry> entries, Function<Entry, String> size) {
        StringBuilder chain = new StringBuilder();
        for (int i = entries.size() - 1; i >= 0; i--) {
            Entry entry = entries.get(i);
            if (chain.length() > 0) chain.append(' ');
            chain.append(size.apply(entry));
            if (i == 0 || entry.guard().equals(AvelSourcePreprocessor.TRUE)) break;
            chain.append(" when(").append(AvelSourcePrinter.expression(this.truth(entry.guard()))).append(')');
        }
        return chain.toString();
    }

    List<PackImage> images() {
        return this.images;
    }

    List<PackTexture> textures() {
        return this.textures;
    }

    /**
     * Sampler names a program of the texture stage reads as pack textures or images; a new map the caller may change. A 3D texture
     * replaces only a sampler the program declares as {@code sampler3D} and any other texture only the rest, as the
     * runtime binds them by dimensions.
     */
    Map<String, String> textureRenames(String stage, Set<String> volumeSamplers) {
        Map<String, String> renames = new HashMap<>();
        for (PackTexture texture : this.textures) {
            boolean isStage = texture.stage().isEmpty() || texture.stage().equals(stage);
            if (isStage && texture.isVolume() == volumeSamplers.contains(texture.sampler())) renames.put(texture.sampler(), texture.name());
        }
        for (PackImage image : this.images) renames.put(image.sampler(), image.name());
        return renames;
    }

    /**
     * Custom uniforms by their AvelSL name, with the shaders.properties variables they read written out, since AvelSL has
     * no variables.
     */
    Map<String, String> customUniforms() {
        Map<String, String> words = new LinkedHashMap<>(this.uniformRenames);
        for (AvelExpressionBinding variable : this.variables) words.put(variable.name(), substitute(variable.expression().strip(), words));
        Map<String, String> uniforms = new LinkedHashMap<>();
        for (AvelExpressionBinding uniform : this.customUniforms) {
            String name = this.uniformRenames.getOrDefault(uniform.name(), uniform.name());
            uniforms.put(name, "uniform " + uniform.type() + " " + name + " = " + substitute(uniform.expression().strip(), words) + ";");
        }
        return uniforms;
    }

    Map<String, String> customUniformTypes() {
        Map<String, String> types = new LinkedHashMap<>();
        for (AvelExpressionBinding uniform : this.customUniforms) types.put(this.uniformRenames.getOrDefault(uniform.name(), uniform.name()), uniform.type());
        return types;
    }

    /** Source names of the custom uniforms renamed away from host uniforms, to their AvelSL names. */
    Map<String, String> uniformRenames() {
        return this.uniformRenames;
    }

    private static String substitute(String expression, Map<String, String> variables) {
        if (variables.isEmpty()) return expression;
        StringBuilder out = new StringBuilder();
        Matcher word = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*").matcher(expression);
        int last = 0;
        while (word.find()) {
            String replacement = variables.get(word.group());
            if (replacement == null) continue;
            out.append(expression, last, word.start()).append('(').append(replacement).append(')');
            last = word.end();
        }
        return out.append(expression.substring(last)).toString();
    }

    String targetDeclaration(String name, int index, boolean isShadow, boolean hasMipmaps, boolean isOutput) {
        String prefix = isShadow ? "shadowcolor" : "colortex";
        String legacy = !isShadow && index < LEGACY_BUFFERS.size() ? LEGACY_BUFFERS.get(index) : null;
        String format = this.setting(prefix + index + "Format", legacy == null ? null : legacy + "Format", "RGBA8");
        StringBuilder text = new StringBuilder("target ").append(name).append(" : ").append(format.toUpperCase(Locale.ROOT));
        if (isShadow) text.append(" shadow");
        else if (index == 0) text.append(" surface(gamma_color)");
        String clearColor = this.setting(prefix + index + "ClearColor", null, null);
        if (!this.constants.flag(prefix + index + "Clear", true)) text.append(" keep");
        else if (clearColor != null) text.append(" clear(").append(clearComponents(clearColor)).append(')');
        else if (isShadow || index == 1) text.append(" clear(1.0, 1.0, 1.0, 1.0)");
        else if (index == 0) text.append(" clear(fog)");
        if (!isShadow) this.appendTargetSize(text, index);
        if (hasMipmaps) text.append(" mipmaps");
        if (isOutput) text.append(" output");
        return text.append(';').toString();
    }

    /**
     * The sizes {@code size.buffer.<n>} gives the target at every option value, the entry Iris takes last first, each with
     * the when(...) that picks it; without an entry that always holds the target keeps the render size.
     */
    private void appendTargetSize(StringBuilder text, int index) {
        List<Entry> sizes = new ArrayList<>();
        for (Entry entry : this.entries("size.buffer.")) {
            if (bufferIndex(entry.key().substring("size.buffer.".length())) == index) sizes.addAll(this.atOptionValues(entry));
        }
        StringBuilder declared = new StringBuilder();
        Set<Boolean> scales = new HashSet<>();
        Entry ofDefaults = null;
        for (int i = sizes.size() - 1; i >= 0; i--) {
            Entry entry = sizes.get(i);
            String[] size = entry.value().split("\\s+");
            if (size.length != 2 || !NUMBER.matcher(size[0]).matches() || !NUMBER.matcher(size[1]).matches()) {
                this.notes.add(PROPERTIES + ": " + entry.key() + " = " + entry.value() + " is not converted");
                return;
            }
            if (ofDefaults == null && this.holdsByDefault(entry.guard())) ofDefaults = entry;
            scales.add(appendSize(declared, size));
            if (entry.guard().equals(AvelSourcePreprocessor.TRUE)) break;
            declared.append(" when(").append(AvelSourcePrinter.expression(this.truth(entry.guard()))).append(')');
        }
        if (scales.size() < 2) {
            text.append(declared);
            return;
        }
        this.notes.add(PROPERTIES + ": size.buffer of target " + index + " is a scale under some options and a fixed size under others, which one AvelSL target can't take; kept the size of the defaults");
        if (ofDefaults == null) return;
        appendSize(text, ofDefaults.value().split("\\s+"));
    }

    /** Appends a scale(...) for a size with a fraction, otherwise a size(...); returns whether it was a scale. */
    private static boolean appendSize(StringBuilder text, String[] size) {
        boolean isScale = size[0].contains(".") || size[1].contains(".");
        if (isScale) text.append(" scale(").append(literal("float", size[0])).append(", ").append(literal("float", size[1])).append(')');
        else text.append(" size(").append(size[0]).append(", ").append(size[1]).append(')');
        return isScale;
    }

    private String setting(String name, String legacyName, String fallback) {
        String value = this.constants.raw(name);
        if (value == null && legacyName != null) value = this.constants.raw(legacyName);
        return value == null ? fallback : value.strip();
    }

    private static String clearComponents(String clearColor) {
        String text = clearColor.strip();
        int open = text.indexOf('(');
        int close = text.lastIndexOf(')');
        if (open >= 0 && close > open) text = text.substring(open + 1, close);
        String[] parts = text.split("\\s*,\\s*");
        List<String> components = new ArrayList<>();
        for (int i = 0; i < 4; i++) components.add(literal("float", parts[Math.min(i, parts.length - 1)].strip()));
        return String.join(", ", components);
    }

    boolean isShadowHardwareFiltered() {
        return this.constants.flag("shadowHardwareFiltering", false) || this.constants.flag("shadowHardwareFiltering0", false) || this.constants.flag("shadowHardwareFiltering1", false);
    }

    /* Printed modules. */

    String optionsSource() {
        StringBuilder text = new StringBuilder();
        for (Declared declared : this.options.values()) {
            text.append("option ").append(declared.type()).append(' ').append(declared.option().name()).append(" = ").append(declared.defaultValue());
            if (!declared.values().isEmpty()) text.append(" values(").append(String.join(", ", declared.values())).append(')');
            if (!declared.values().isEmpty() && this.properties.sliders().contains(declared.option().name())) text.append(" slider");
            text.append(";\n");
        }
        return text.toString();
    }

    /** World and shadow blocks of pack.avsl; options with the name of a setting drive it. */
    String worldSettings(boolean hasShadowPass) {
        StringBuilder text = new StringBuilder();
        List<String> world = new ArrayList<>();
        for (String key : WORLD_SETTINGS) {
            String value = this.properties.flags().get(key);
            if (value != null) world.add(key + " = " + value.strip() + ";");
        }
        String sunPath = this.constantSetting("sunPathRotation");
        if (sunPath != null) world.add("sunPathRotation = " + sunPath + ";");
        appendSection(text, "world", world);
        if (!hasShadowPass) return text.toString();
        List<String> shadow = new ArrayList<>();
        for (Map.Entry<String, String> setting : SHADOW_SETTINGS.entrySet()) {
            String value = CONSTANT_SETTINGS.contains(setting.getValue()) ? this.constantSetting(setting.getValue()) : this.properties.flags().get(setting.getValue());
            if (value != null) shadow.add(setting.getKey() + " = " + value.strip() + ";");
        }
        if (this.isShadowHardwareFiltered()) shadow.add("hardwareFiltering = true;");
        appendSection(text, "shadow", shadow);
        return text.toString();
    }

    private String constantSetting(String name) {
        if (this.options.containsKey(name)) return name;
        String value = this.constants.raw(name);
        if (value == null) return null;
        value = value.strip();
        if (NUMBER.matcher(value).matches()) return literal(name.equals("shadowMapResolution") ? "int" : "float", value);
        return SIMPLE_NAME.matcher(value).matches() && this.options.containsKey(value) ? value : null;
    }

    private static void appendSection(StringBuilder text, String section, List<String> lines) {
        if (lines.isEmpty()) return;
        text.append(section).append(" {\n");
        for (String line : lines) text.append("    ").append(line).append('\n');
        text.append("}\n\n");
    }

    /** Profiles, screens and lang texts as AvelSL menu declarations, or an empty string when the pack has none. */
    String menuSource(Map<String, String> langFiles) {
        StringBuilder text = new StringBuilder();
        for (Map.Entry<String, Map<String, String>> profile : this.properties.profiles().entrySet()) {
            text.append("profile ").append(profile.getKey()).append(" {\n");
            for (Map.Entry<String, String> value : profile.getValue().entrySet()) {
                Declared declared = this.options.get(value.getKey());
                if (declared == null) continue;
                String literal = declared.type().equals("bool") ? value.getValue() : this.number(value.getValue());
                if (literal == null) continue;
                if (!declared.type().equals("bool")) literal = literal(declared.type(), literal);
                if (declared.type().equals("bool") ? !literal.equals("true") && !literal.equals("false") : !declared.values().contains(literal)) continue;
                text.append("    ").append(value.getKey()).append(" = ").append(literal).append(";\n");
            }
            text.append("}\n\n");
        }
        Map<String, List<String>> screens = this.properties.screens();
        if (screens.containsKey("")) {
            Set<String> placed = new LinkedHashSet<>();
            for (List<String> items : screens.values()) placed.addAll(items);
            for (Map.Entry<String, List<String>> screen : screens.entrySet()) {
                String name = this.screenName(screen.getKey());
                Integer columns = this.properties.screenColumns().get(screen.getKey());
                List<String> items = new ArrayList<>();
                for (String item : screen.getValue()) {
                    String converted = this.screenItem(item, screens);
                    if (converted == null) continue;
                    if (converted.equals("empty") || !items.contains(converted)) items.add(converted);
                    else this.notes.add(PROPERTIES + ": screen " + name + " lists " + converted + " twice; kept the first");
                }
                text.append("screen ").append(name);
                if (columns != null) text.append(" columns(").append(columns).append(')');
                text.append(" { ").append(String.join(", ", items)).append(" }\n");
            }
            text.append('\n');
        }
        for (Map.Entry<String, String> lang : langFiles.entrySet()) this.appendText(text, lang.getKey(), lang.getValue());
        return text.toString();
    }

    /**
     * The menu text key for a lang key, or null when it names nothing the menu has. Value keys may spell the value as a
     * macro such as {@code TONEMAP_ACES}; the menu wants the option's literal.
     */
    private String textKey(String key) {
        if (!LANG_KEY.matcher(key).matches()) return null;
        String[] parts = key.split("\\.", 3);
        boolean isShape = switch (parts[0]) {
            case "option", "screen", "profile" -> parts.length == 2 || parts[2].equals("comment");
            case "value" -> parts.length == 3;
            default -> parts.length == 2;
        };
        if (!isShape || !this.isTextOwner(key)) return null;
        if (parts[0].equals("screen")) return "screen." + this.screenName(parts[1].equals("main") ? "" : parts[1]) + (parts.length == 3 ? ".comment" : "");
        if (!parts[0].equals("value")) return key;
        Declared declared = this.options.get(parts[1]);
        if (declared.type().equals("bool")) return parts[2].equals("true") || parts[2].equals("false") ? key : null;
        String number = this.number(parts[2]);
        if (number == null) return null;
        double wanted = Double.parseDouble(literal(declared.type(), number));
        for (String value : declared.values()) {
            if (Double.parseDouble(value) == wanted) return "value." + parts[1] + "." + value;
        }
        return null;
    }

    /** Lang files often keep texts of options and screens a pack no longer has; the checker rejects those keys. */
    private boolean isTextOwner(String key) {
        String[] parts = key.split("\\.");
        return switch (parts[0]) {
            case "screen" -> this.properties.screens().containsKey("") && (parts[1].equals("main") || this.properties.screens().containsKey(parts[1]));
            case "profile" -> this.properties.profiles().containsKey(parts[1]);
            default -> this.options.containsKey(parts[1]);
        };
    }

    private String screenItem(String item, Map<String, List<String>> screens) {
        if (item.equals("*")) return "others";
        if (item.equals("<empty>")) return "empty";
        if (item.equals("<profile>")) return this.properties.profiles().isEmpty() ? null : "profile";
        if (item.startsWith("[") && item.endsWith("]") && screens.containsKey(item.substring(1, item.length() - 1))) return this.screenName(item.substring(1, item.length() - 1));
        if (this.options.containsKey(item)) return item;
        this.notes.add(PROPERTIES + ": screen item " + item + " names no option; dropped");
        return null;
    }

    /** A screen's menu name; menu items name options and screens alike, so a screen named like an option gets a suffix. */
    private String screenName(String screen) {
        if (screen.isEmpty()) return "main";
        String name = screen;
        while (this.options.containsKey(name) || !name.equals(screen) && this.properties.screens().containsKey(name)) name += "_SCREEN";
        return name;
    }

    /** As in a properties file, a key set again in a lang file overrides the earlier line. */
    private void appendText(StringBuilder text, String locale, String lang) {
        Map<String, String> entries = new LinkedHashMap<>();
        for (String line : lang.split("\\R")) {
            int equals = line.indexOf('=');
            if (line.strip().startsWith("#") || equals <= 0) continue;
            String key = this.textKey(line.substring(0, equals).strip());
            String value = line.substring(equals + 1).strip();
            if (key == null || value.contains("\"")) continue;
            entries.remove(key);
            entries.put(key, value);
        }
        if (entries.isEmpty()) return;
        text.append("text ").append(locale.toLowerCase(Locale.ROOT)).append(" {\n");
        for (Map.Entry<String, String> entry : entries.entrySet()) text.append("    ").append(entry.getKey()).append(" = \"").append(entry.getValue()).append("\";\n");
        text.append("}\n\n");
    }
}
