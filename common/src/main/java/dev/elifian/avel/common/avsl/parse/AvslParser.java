package dev.elifian.avel.common.avsl.parse;

import dev.elifian.avel.common.avsl.parse.AvslModule.Body;
import dev.elifian.avel.common.avsl.parse.AvslModule.Location;
import dev.elifian.avel.common.avsl.parse.AvslModule.OptionType;
import dev.elifian.avel.common.avsl.parse.AvslTokens.Token;
import dev.elifian.avel.common.glsl.resource.AvelShaderResources;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslLexer;
import dev.elifian.avel.common.pack.load.preprocess.AvelTextLines;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class AvslParser {
    private static final Set<String> SCREEN_STAGES = Set.of("setup", "begin", "shadowcomp", "prepare", "deferred", "composite");
    private static final Set<String> RAW_GLSL_WORDS = Set.of("in", "out", "inout", "layout", "varying", "attribute", "precision");
    private static final String LIBRARY_FOLDER = "/avel/";
    private static final List<String> LIBRARY_FILES = List.of("elements", "space", "color", "noise", "gbuffer", "sky", "water", "shadow", "lighting", "waving");
    private static final Set<String> EXPRESSION_TYPES = Set.of("bool", "int", "float", "vec2", "vec3", "vec4", "ivec2", "ivec3", "ivec4");
    private static final Set<String> OPENING_DIRECTIVES = Set.of("if", "ifdef", "ifndef");
    private static final Set<String> CONDITIONAL_DIRECTIVES = Set.of("if", "ifdef", "ifndef", "elif", "else", "endif");
    private static final Set<String> UNGUARDED_ITEMS = Set.of("import", "option", "target", "image", "buffer", "texture", "dimension", "uniform", "variable", "world", "shadow", "raw", "pass", "menu", "layer", "shader");
    private static final int SHADER_TEXTURE_UNITS = 12;

    @FunctionalInterface
    public interface SourceReader {
        String read(String path) throws IOException;
    }

    private final String file;
    private final List<Token> tokens;
    private final AvslModule module;
    private final SourceReader reader;
    private final Set<String> parsedFiles;
    private final List<String> problems;
    private final List<GuardFrame> guards = new ArrayList<>();
    private int index;

    private AvslParser(String file, String text, AvslModule module, SourceReader reader, Set<String> parsedFiles, List<String> problems) {
        this.file = file;
        this.tokens = AvslTokens.tokenize(text);
        this.module = module;
        this.reader = reader;
        this.parsedFiles = parsedFiles;
        this.problems = problems;
    }

    public static AvslModule parse(String file, SourceReader reader, List<String> problems) throws IOException {
        AvslModule module = new AvslModule();
        Set<String> parsedFiles = new LinkedHashSet<>();
        for (String library : LIBRARY_FILES) {
            String path = LIBRARY_FOLDER + library + ".glsl";
            new AvslParser(path, functionsOnly(AvelShaderResources.loadLibrary("shaders" + path)), module, reader, parsedFiles, problems).parseFile();
        }
        parseInto(file, module, reader, parsedFiles, problems);
        return module;
    }

    private static String functionsOnly(String library) {
        StringBuilder functions = new StringBuilder();
        for (String line : AvelTextLines.split(library)) {
            String trimmed = line.strip();
            functions.append(trimmed.startsWith("#") || trimmed.startsWith("uniform ") ? "" : line).append('\n');
        }
        return functions.toString();
    }

    private static void parseInto(String file, AvslModule module, SourceReader reader, Set<String> parsedFiles, List<String> problems) throws IOException {
        parsedFiles.add(file);
        String text = reader.read(file);
        if (text == null) {
            problems.add(file + " does not exist");
            return;
        }
        new AvslParser(file, text, module, reader, parsedFiles, problems).parseFile();
    }

    private void parseFile() throws IOException {
        while (!peek().isEnd()) {
            int start = this.index;
            try {
                parseItem();
            } catch (SyntaxError error) {
                this.problems.add(error.getMessage());
                recover(start);
            }
        }
        for (GuardFrame frame : this.guards) {
            this.problems.add(location(frame.opener()) + ": #" + directiveName(frame.opener().text()) + " has no #endif");
        }
    }

    private void recover(int start) {
        this.index = Math.max(this.index, start + 1);
        while (!peek().isEnd()) {
            Token token = this.tokens.get(this.index);
            if (token.is(";")) {
                this.index++;
                return;
            }
            if (token.is("{")) {
                this.index = AvslTokens.matchingClose(this.tokens, this.index) + 1;
                if (peek().is(";")) this.index++;
                return;
            }
            this.index++;
        }
    }

    private void parseItem() throws IOException {
        Token token = peek();
        if (token.kind() == AvelGlslLexer.Kind.PREPROCESSOR) {
            parseDirective(token);
            return;
        }
        Location location = location(token);
        if (!token.isIdentifier()) throw error(token, "expected a declaration, got '" + token.text() + "'");
        if (!this.guards.isEmpty() && UNGUARDED_ITEMS.contains(token.text())) {
            throw error(token, token.text() + " can't be inside #if; only functions, const, struct and #define can, and passes use when(...)");
        }
        switch (token.text()) {
            case "import" -> parseImport();
            case "option" -> parseOption(location);
            case "target" -> parseTarget(location);
            case "image" -> parseImage(location);
            case "buffer" -> parseBuffer(location);
            case "texture" -> parseTexture(location);
            case "dimension" -> parseDimension(location);
            case "uniform", "variable" -> parseExpression(location);
            case "world" -> parseSettings(this.module.world);
            case "shadow" -> parseSettings(this.module.shadow);
            case "raw" -> parseRaw();
            case "pass" -> parsePass(location);
            case "shader" -> parseShader(location);
            case "menu" -> parseMenu();
            case "layer" -> parseLayer(location);
            case "struct" -> parseStruct(location);
            case "const" -> parseConstant(location);
            default -> {
                if (RAW_GLSL_WORDS.contains(token.text())) {
                    throw error(token, "'" + token.text() + "' declarations are generated by Avel; declare targets and varyings with AvelSL instead, or use a raw block");
                }
                parseFunction(location);
            }
        }
    }

    private void parseDirective(Token token) {
        this.index++;
        String text = token.text().strip();
        String directive = directiveName(text);
        switch (directive) {
            case "include" -> throw error(token, "#include is not used in AvelSL: write import \"file.avsl\"; for pack files and call the Avel library as avel.toWorld(...)");
            case "define" -> this.module.directives.add(guarded(text));
            case "if", "ifdef", "ifndef" -> {
                this.module.conditions.add(new AvslModule.Condition(location(token), text));
                this.guards.add(new GuardFrame(token, new ArrayList<>(List.of(text))));
            }
            case "elif", "else", "endif" -> {
                if (this.guards.isEmpty()) throw error(token, "#" + directive + " without #if");
                GuardFrame frame = this.guards.get(this.guards.size() - 1);
                if (directive.equals("endif")) {
                    this.guards.remove(this.guards.size() - 1);
                } else {
                    if (directive.equals("elif")) {
                        this.module.conditions.add(new AvslModule.Condition(location(token), text));
                    }
                    frame.lines().add(text);
                }
            }
            default -> throw error(token, "#" + directive + " is not allowed in AvelSL: use #define, #if and its family, options and when(...)");
        }
    }

    private static String directiveName(String text) {
        return text.strip().substring(1).strip().split("[\\s(<\"!]", 2)[0];
    }

    private AvslModule.Guard guard() {
        StringBuilder open = new StringBuilder();
        for (GuardFrame frame : this.guards) {
            for (String line : frame.lines()) open.append(line).append('\n');
        }
        return new AvslModule.Guard(open.toString(), this.guards.size());
    }

    private String guarded(String text) {
        return guard().wrap(text);
    }

    private void checkDirectives(List<Token> block) {
        List<Token> open = new ArrayList<>();
        for (Token token : block) {
            if (token.kind() != AvelGlslLexer.Kind.PREPROCESSOR) continue;
            String directive = directiveName(token.text());
            if (!CONDITIONAL_DIRECTIVES.contains(directive)) {
                this.problems.add(error(token, "#" + directive + " is not allowed inside a block; only #if, #ifdef, #ifndef, #elif, #else and #endif are").getMessage());
            } else if (OPENING_DIRECTIVES.contains(directive)) {
                open.add(token);
            } else if (open.isEmpty()) {
                this.problems.add(error(token, "#" + directive + " without #if in this block").getMessage());
            } else if (directive.equals("endif")) {
                open.remove(open.size() - 1);
            }
            if (OPENING_DIRECTIVES.contains(directive) || directive.equals("elif")) {
                this.module.conditions.add(new AvslModule.Condition(location(token), token.text().strip()));
            }
        }
        for (Token opener : open) {
            this.problems.add(error(opener, "#" + directiveName(opener.text()) + " has no #endif in this block").getMessage());
        }
    }

    private void parseImport() throws IOException {
        expectWord("import");
        Token path = next();
        if (path.kind() != AvelGlslLexer.Kind.STRING) throw error(path, "import needs a quoted path");
        expect(";");
        String text = path.text().substring(1, path.text().length() - 1);
        if (text.startsWith(LIBRARY_FOLDER)) {
            throw error(path, "the Avel library needs no import: call its functions as avel.toWorld(...), without the avel_ prefix");
        }
        String imported = resolve(text);
        if (!this.parsedFiles.contains(imported)) {
            parseInto(imported, this.module, this.reader, this.parsedFiles, this.problems);
        }
    }

    private String resolve(String path) {
        if (path.startsWith("/")) return path.substring(1);
        int slash = this.file.lastIndexOf('/');
        return slash < 0 ? path : this.file.substring(0, slash + 1) + path;
    }

    private void parseOption(Location location) {
        expectWord("option");
        Token typeToken = next();
        OptionType type = switch (typeToken.text()) {
            case "bool" -> OptionType.BOOL;
            case "int" -> OptionType.INT;
            case "float" -> OptionType.FLOAT;
            default -> throw error(typeToken, "option type must be bool, int or float, got " + typeToken.text());
        };
        String name = identifier();
        expect("=");
        String value = literal();
        List<String> values = List.of();
        boolean isRange = false;
        boolean isSlider = false;
        String role = null;
        while (!peek().is(";")) {
            Token attribute = next();
            switch (attribute.text()) {
                case "values" -> values = literalList();
                case "range" -> {
                    values = literalList();
                    isRange = true;
                    if (values.size() != 3) throw error(attribute, "range needs min, max and step");
                }
                case "slider" -> isSlider = true;
                case "role" -> {
                    expect("(");
                    role = identifier();
                    expect(")");
                }
                default -> throw error(attribute, "unknown option attribute '" + attribute.text() + "', expected values, range, slider or role");
            }
        }
        expect(";");
        if (type != OptionType.BOOL && values.isEmpty()) {
            throw error(typeToken, "option " + name + " needs values(...) or range(min, max, step)");
        }
        if (type == OptionType.BOOL && !values.isEmpty()) {
            throw error(typeToken, "bool option " + name + " takes no values");
        }
        this.module.options.add(new AvslModule.Option(location, type, name, value, values, isRange, isSlider, role));
    }

    private void parseTarget(Location location) {
        expectWord("target");
        String name = identifier();
        expect(":");
        String format = identifier();
        boolean isShadow = peekWord("shadow");
        if (isShadow) next();
        List<String> clear = null;
        List<AvslModule.Scale> scales = new ArrayList<>();
        List<String> fixedSize = List.of();
        while (!peek().is(";")) {
            Token attribute = next();
            switch (attribute.text()) {
                case "clear" -> {
                    clear = numberList();
                    if (clear.size() != 4) throw error(attribute, "clear needs four numbers");
                }
                case "keep" -> clear = List.of();
                case "scale" -> {
                    List<String> size = numberList();
                    if (size.size() != 2) throw error(attribute, "scale needs two numbers");
                    String when = null;
                    if (peekWord("when")) {
                        next();
                        when = parenthesizedText();
                    }
                    scales.add(new AvslModule.Scale(size, when));
                }
                case "size" -> {
                    fixedSize = numberList();
                    if (fixedSize.size() != 2) throw error(attribute, "size needs two numbers");
                }
                default -> throw error(attribute, "unknown target attribute '" + attribute.text() + "', expected clear, keep, scale or size");
            }
        }
        expect(";");
        if (isShadow && (!scales.isEmpty() || !fixedSize.isEmpty())) {
            throw error(this.tokens.get(this.index - 1), "shadow target " + name + " has the size of the shadow map and takes no scale or size");
        }
        if (!scales.isEmpty() && !fixedSize.isEmpty()) {
            throw error(this.tokens.get(this.index - 1), "target " + name + " takes scale(...) or size(...), not both");
        }
        this.module.targets.add(new AvslModule.Target(location, name, format, isShadow, clear, scales, fixedSize));
    }

    private void parseImage(Location location) {
        expectWord("image");
        String name = identifier();
        expect(":");
        String format = identifier();
        List<String> size = List.of();
        List<String> scale = List.of();
        boolean keep = false;
        while (!peek().is(";")) {
            Token attribute = next();
            switch (attribute.text()) {
                case "size" -> size = numberList();
                case "scale" -> scale = numberList();
                case "keep" -> keep = true;
                default -> throw error(attribute, "unknown image attribute '" + attribute.text() + "', expected size, scale or keep");
            }
        }
        expect(";");
        if (size.isEmpty() == scale.isEmpty()) {
            throw error(this.tokens.get(this.index - 1), "image " + name + " needs exactly one of size(...) and scale(...)");
        }
        this.module.images.add(new AvslModule.Image(location, name, format, size, scale, keep));
    }

    private void parseBuffer(Location location) {
        expectWord("buffer");
        String name = identifier();
        String size = null;
        List<String> scale = List.of();
        while (!peek().is("{")) {
            Token attribute = next();
            switch (attribute.text()) {
                case "size" -> {
                    List<String> sizes = numberList();
                    if (sizes.size() != 1) throw error(attribute, "size takes one number of bytes");
                    size = sizes.get(0);
                }
                case "scale" -> scale = numberList();
                default -> throw error(attribute, "unknown buffer attribute '" + attribute.text() + "', expected size or scale");
            }
        }
        if (size == null) throw error(peek(), "buffer " + name + " needs size(bytes)");
        int open = this.index;
        int close = AvslTokens.matchingClose(this.tokens, open);
        Set<String> members = memberNames(open + 1, close);
        List<Token> text = List.copyOf(this.tokens.subList(open, close + 1));
        this.index = close + 1;
        if (peek().is(";")) this.index++;
        this.module.buffers.add(new AvslModule.Buffer(location, name, size, scale, text, members));
    }

    private Set<String> memberNames(int from, int to) {
        Set<String> names = new LinkedHashSet<>();
        for (int i = from; i < to; i++) {
            if (!this.tokens.get(i).is(";")) continue;
            int last = AvslTokens.previousSignificant(this.tokens, i);
            if (this.tokens.get(last).is("]")) last = AvslTokens.previousSignificant(this.tokens, openingBracket(last));
            if (this.tokens.get(last).isIdentifier()) names.add(this.tokens.get(last).text());
        }
        return names;
    }

    private int openingBracket(int close) {
        int depth = 0;
        for (int i = close; i >= 0; i--) {
            if (this.tokens.get(i).is("]")) depth++;
            else if (this.tokens.get(i).is("[") && --depth == 0) return i;
        }
        return 0;
    }

    private void parseTexture(Location location) {
        expectWord("texture");
        String name = identifier();
        expect("=");
        Token path = next();
        if (path.kind() == AvelGlslLexer.Kind.NUMBER) {
            expect(";");
            this.module.samplers.add(new AvslModule.Sampler(location, name, shaderTextureUnit(path)));
            return;
        }
        if (path.kind() != AvelGlslLexer.Kind.STRING) {
            throw error(path, "texture needs a quoted path, or in a core shader the shader texture unit, like texture mask = 3;");
        }
        String format = null;
        List<String> size = List.of();
        String pixelFormat = null;
        String pixelType = null;
        while (!peek().is(";")) {
            Token attribute = next();
            switch (attribute.text()) {
                case "format" -> {
                    expect("(");
                    format = identifier();
                    expect(")");
                }
                case "size" -> size = numberList();
                case "pixel" -> {
                    expect("(");
                    pixelFormat = identifier();
                    expect(",");
                    pixelType = identifier();
                    expect(")");
                }
                default -> throw error(attribute, "unknown texture attribute '" + attribute.text() + "', expected format, size or pixel");
            }
        }
        expect(";");
        boolean isRaw = format != null || !size.isEmpty() || pixelFormat != null;
        if (isRaw && (format == null || size.isEmpty() || pixelFormat == null)) {
            throw error(path, "raw texture " + name + " needs format(...), size(...) and pixel(format, type)");
        }
        this.module.textures.add(new AvslModule.Texture(location, name, path.text().substring(1, path.text().length() - 1), format, size, pixelFormat, pixelType));
    }

    private int shaderTextureUnit(Token number) {
        int unit;
        try {
            unit = Integer.parseInt(number.text());
        } catch (NumberFormatException notInteger) {
            throw error(number, "a shader texture unit is a whole number, got " + number.text());
        }
        if (unit < 0 || unit >= SHADER_TEXTURE_UNITS) {
            throw error(number, "shader texture units go from 0 to " + (SHADER_TEXTURE_UNITS - 1));
        }
        return unit;
    }

    private void parseDimension(Location location) {
        expectWord("dimension");
        String name = identifier();
        expect("=");
        List<String> ids = new ArrayList<>(List.of(string()));
        while (peek().is(",")) {
            next();
            ids.add(string());
        }
        expect(";");
        this.module.dimensions.add(new AvslModule.Dimension(location, name, ids));
    }

    private void parseExpression(Location location) {
        Token keyword = next();
        boolean isUniform = keyword.text().equals("uniform");
        Token type = next();
        if (!EXPRESSION_TYPES.contains(type.text())) {
            String hint = isUniform && type.text().startsWith("sampler") ? "; samplers come from target, image and texture declarations" : "";
            throw error(type, keyword.text() + " type must be one of " + String.join(", ", EXPRESSION_TYPES) + hint);
        }
        String name = identifier();
        if (!peek().is("=")) {
            throw error(peek(), keyword.text() + " " + name + " needs '= expression'; built-in uniforms are already declared");
        }
        next();
        int start = this.index;
        while (!peek().is(";")) {
            if (peek().isEnd()) throw error(peek(), "missing ';' after " + keyword.text() + " " + name);
            this.index++;
        }
        String value = AvslTokens.text(this.tokens, start, this.index).strip();
        this.index++;
        this.module.expressions.add(new AvslModule.Expression(location, isUniform, type.text(), name, value));
    }

    private void parseSettings(Map<String, AvslModule.Setting> settings) {
        next();
        expect("{");
        while (!peek().is("}")) {
            Location location = location(peek());
            String key = identifier();
            expect("=");
            boolean isName = peek().isIdentifier() && !peekWord("true") && !peekWord("false");
            String value = isName ? identifier() : literal();
            expect(";");
            settings.put(key, new AvslModule.Setting(location, value, isName));
        }
        expect("}");
    }

    private void parseRaw() {
        next();
        if (!peek().is("{")) throw error(peek(), "raw needs a { block }");
        int open = this.index;
        int close = AvslTokens.matchingClose(this.tokens, open);
        this.module.rawBlocks.add(AvslTokens.text(this.tokens, open + 1, close));
        this.index = close + 1;
    }

    private void parseStruct(Location location) {
        int start = this.index;
        next();
        String name = identifier();
        if (!peek().is("{")) throw error(peek(), "struct " + name + " needs a body");
        this.index = AvslTokens.matchingClose(this.tokens, this.index) + 1;
        expect(";");
        addDeclaration(location, Set.of(name), start, false);
    }

    private void parseConstant(Location location) {
        int start = this.index;
        String name = null;
        while (!peek().is(";")) {
            Token token = next();
            int tokenIndex = this.index - 1;
            if (token.isEnd()) throw error(token, "missing ';' after const");
            boolean isNameNext = peek().is("=") || peek().is("[") && !isArrayType(AvslTokens.skipTrivia(this.tokens, this.index));
            if (name == null && token.isIdentifier() && isNameNext) name = token.text();
            if (token.is("(") || token.is("{")) this.index = AvslTokens.matchingClose(this.tokens, tokenIndex) + 1;
        }
        next();
        if (name == null) throw error(this.tokens.get(start), "const needs a name and a value");
        addDeclaration(location, Set.of(name), start, false);
    }

    private void parseFunction(Location location) {
        int start = this.index;
        String name = null;
        while (!peek().is("(")) {
            Token token = next();
            if (token.is("[") && isArrayType(this.index - 1)) {
                this.index = AvslTokens.matchingClose(this.tokens, this.index - 1) + 1;
                continue;
            }
            if (token.isEnd() || token.is("{")) {
                throw error(this.tokens.get(start), "expected a function, struct, const or variable");
            }
            if ((token.is(";") || token.is("=") || token.is("[")) && name != null) {
                parseVariableRest(token);
                addDeclaration(location, Set.of(name), start, false);
                return;
            }
            if (token.is(";")) throw error(this.tokens.get(start), "expected a function, struct, const or variable");
            if (token.isIdentifier()) name = token.text();
        }
        if (name == null) throw error(peek(), "function needs a name");
        this.index = AvslTokens.matchingClose(this.tokens, this.index) + 1;
        if (peek().is(";")) next();
        else if (peek().is("{")) this.index = AvslTokens.matchingClose(this.tokens, this.index) + 1;
        else throw error(peek(), "function " + name + " needs a body");
        addDeclaration(location, Set.of(name), start, true);
    }

    private boolean isArrayType(int open) {
        int after = AvslTokens.skipTrivia(this.tokens, AvslTokens.matchingClose(this.tokens, open) + 1);
        return this.tokens.get(after).isIdentifier();
    }

    private void parseVariableRest(Token stop) {
        if (stop.is(";")) return;
        while (!peek().is(";")) {
            Token token = next();
            if (token.isEnd()) throw error(stop, "missing ';' after the variable");
            if (token.is("(") || token.is("[") || token.is("{")) {
                this.index = AvslTokens.matchingClose(this.tokens, this.index - 1) + 1;
            }
        }
        next();
    }

    private void addDeclaration(Location location, Set<String> names, int start, boolean isFunction) {
        List<Token> declaration = List.copyOf(this.tokens.subList(start, this.index));
        checkDirectives(declaration);
        Set<String> references = new LinkedHashSet<>();
        for (Token token : declaration) {
            if (token.isIdentifier() && !names.contains(token.text())) references.add(token.text());
            if (token.isIdentifier() && token.text().startsWith("gl_")) {
                throw error(token, token.text() + " is raw GLSL; use the AvelSL name for it");
            }
        }
        this.module.declarations.add(new AvslModule.Declaration(location, names, declaration, references, isFunction, guard()));
    }

    private void parsePass(Location location) {
        expectWord("pass");
        Token first = peek();
        PassName passName = passName(first);
        String when = null;
        String blend = null;
        Map<String, String> targetBlend = new LinkedHashMap<>();
        List<String> mipmaps = List.of();
        List<String> groups = List.of();
        List<String> scale = List.of();
        while (!peek().is("{")) {
            Token attribute = next();
            switch (attribute.text()) {
                case "when" -> when = parenthesizedText();
                case "blend" -> blend = parseBlend(targetBlend);
                case "mipmaps" -> mipmaps = nameList();
                case "groups" -> groups = numberList();
                case "scale" -> scale = numberList();
                default -> throw error(attribute, "unknown pass attribute '" + attribute.text() + "', expected when, blend, mipmaps, groups or scale");
            }
        }
        next();
        StageBodies stages = stageBodies();
        if (stages.compute != null && stages.hasDrawStage()) throw error(first, "a compute pass has no other blocks");
        if (stages.tessControl != null && stages.tessEvaluation == null) {
            throw error(first, "a tessControl block needs a tessEvaluation block");
        }
        this.module.passes.add(new AvslModule.Pass(location, passName.type(), passName.name(), when, blend, targetBlend, mipmaps, groups, scale, stages.vertex, stages.tessControl, stages.tessEvaluation, stages.geometry, stages.fragment, stages.compute));
    }

    private void parseShader(Location location) {
        Token keyword = next();
        String lighting = null;
        String family = null;
        while (!peek().is("{")) {
            Token attribute = next();
            switch (attribute.text()) {
                case "lighting" -> lighting = parenthesizedWord();
                case "family" -> family = parenthesizedWord();
                default -> throw error(attribute, "unknown shader attribute '" + attribute.text() + "', expected lighting or family");
            }
        }
        next();
        StageBodies stages = stageBodies();
        if (stages.tessControl != null || stages.tessEvaluation != null || stages.geometry != null || stages.compute != null) {
            throw error(keyword, "a core shader has only vertex and fragment blocks");
        }
        this.module.shaders.add(new AvslModule.Shader(location, lighting, family, stages.vertex, stages.fragment));
    }

    private PassName passName(Token first) {
        List<String> words = new ArrayList<>(List.of(identifier()));
        while (peek().is(".")) {
            next();
            words.add(identifier());
        }
        String stage = words.get(0);
        if (stage.equals("gbuffers")) {
            if (words.size() != 2) {
                throw error(first, "geometry passes are written gbuffers.<what>, like gbuffers.terrain");
            }
            return new PassName("gbuffers/" + words.get(1));
        }
        if (stage.equals("shadow")) {
            if (words.size() > 2) throw error(first, "shadow passes are written shadow or shadow.<variant>");
            return new PassName(String.join("/", words));
        }
        if (stage.equals("final")) {
            if (words.size() != 1) throw error(first, "the final pass has no name");
            return new PassName("final");
        }
        if (SCREEN_STAGES.contains(stage)) {
            if (words.size() > 2) throw error(first, "screen passes are written <stage> or <stage>.<name>");
            return new PassName(stage, String.join("/", words));
        }
        throw error(first, "unknown pass stage " + stage + "; use gbuffers, shadow, setup, begin, shadowcomp, prepare, deferred, composite or final");
    }

    private StageBodies stageBodies() {
        StageBodies stages = new StageBodies();
        while (!peek().is("}")) {
            Token stageToken = next();
            switch (stageToken.text()) {
                case "vertex" -> stages.vertex = body(stageToken, List.of());
                case "tessControl" -> {
                    List<String> vertices = numberList();
                    if (vertices.size() != 1) {
                        throw error(stageToken, "tessControl takes the vertices of a patch, like tessControl(3)");
                    }
                    stages.tessControl = body(stageToken, vertices);
                }
                case "tessEvaluation" -> stages.tessEvaluation = body(stageToken, wordList());
                case "geometry" -> {
                    List<String> layout = wordList();
                    if (layout.size() != 3) {
                        throw error(stageToken, "geometry takes the input, the output and the most vertices, like geometry(triangles, triangle_strip, 3)");
                    }
                    stages.geometry = body(stageToken, layout);
                }
                case "fragment" -> stages.fragment = body(stageToken, List.of());
                case "compute" -> stages.compute = body(stageToken, numberList());
                default -> throw error(stageToken, "expected vertex, tessControl, tessEvaluation, geometry, fragment or compute, got '" + stageToken.text() + "'");
            }
        }
        next();
        return stages;
    }

    private record PassName(String type, String name) {
        PassName(String name) {
            this(name, name);
        }
    }

    private static final class StageBodies {
        Body vertex;
        Body tessControl;
        Body tessEvaluation;
        Body geometry;
        Body fragment;
        Body compute;

        boolean hasDrawStage() {
            return this.vertex != null || this.tessControl != null || this.tessEvaluation != null || this.geometry != null || this.fragment != null;
        }
    }

    private void parseMenu() {
        next();
        expect("{");
        while (!peek().is("}")) {
            Location location = location(peek());
            String key = identifier();
            expect("=");
            String value = string();
            expect(";");
            this.module.menu.put(key, new AvslModule.Setting(location, value, false));
        }
        expect("}");
    }

    private void parseLayer(Location location) {
        Token keyword = next();
        String name = identifier();
        List<String> color = List.of();
        String texture = null;
        String place = null;
        String blend = null;
        String fit = null;
        String opacity = null;
        List<String> pages = List.of();
        while (!peek().is("{") && !peek().is(";")) {
            Token attribute = next();
            switch (attribute.text()) {
                case "color" -> color = stringList();
                case "texture" -> {
                    expect("(");
                    texture = string();
                    expect(")");
                }
                case "place" -> place = parenthesizedWord();
                case "blend" -> blend = parenthesizedWord();
                case "fit" -> fit = parenthesizedWord();
                case "opacity" -> {
                    List<String> values = numberList();
                    if (values.size() != 1) throw error(attribute, "opacity takes one number from 0 to 1");
                    opacity = values.get(0);
                }
                case "pages" -> pages = nameList();
                default -> throw error(attribute, "unknown layer attribute '" + attribute.text() + "', expected color, texture, place, blend, fit, opacity or pages");
            }
        }
        Body body = null;
        if (peek().is("{")) body = body(keyword, List.of());
        else next();
        int sources = (color.isEmpty() ? 0 : 1) + (texture == null ? 0 : 1) + (body == null ? 0 : 1);
        if (sources != 1) {
            throw error(keyword, "layer " + name + " needs exactly one of color(...), texture(...) and a { shader body }");
        }
        this.module.layers.add(new AvslModule.Layer(location, name, color, texture, body, place, blend, fit, opacity, pages));
    }

    private String parenthesizedWord() {
        expect("(");
        String word = identifier();
        expect(")");
        return word;
    }

    private List<String> stringList() {
        expect("(");
        List<String> values = new ArrayList<>();
        while (true) {
            values.add(string());
            Token separator = next();
            if (separator.is(")")) return values;
            if (!separator.is(",")) throw error(separator, "expected ',' or ')'");
        }
    }

    private String string() {
        Token token = next();
        if (token.kind() != AvelGlslLexer.Kind.STRING) {
            throw error(token, "expected a quoted string, got '" + token.text() + "'");
        }
        return token.text().substring(1, token.text().length() - 1);
    }

    private String parseBlend(Map<String, String> targetBlend) {
        expect("(");
        List<String> words = new ArrayList<>();
        String whole = null;
        String target = null;
        while (true) {
            Token token = next();
            if (token.is(":") && words.size() == 1 && target == null) {
                target = words.remove(0);
            } else if (token.is(",") || token.is(")")) {
                if (target != null) {
                    targetBlend.put(target, String.join(" ", words));
                } else if (whole != null || !targetBlend.isEmpty()) {
                    throw error(token, "per-target blend is written blend(target: MODE, other: MODE), after an optional MODE for the whole pass");
                } else {
                    whole = String.join(" ", words);
                }
                if (token.is(")")) return whole;
                words.clear();
                target = null;
            } else if (token.isIdentifier()) {
                words.add(token.text());
            } else {
                throw error(token, "blend takes off or four factors like SRC_ALPHA ONE_MINUS_SRC_ALPHA ONE ONE");
            }
        }
    }

    private Body body(Token stage, List<String> layout) {
        if (!peek().is("{")) throw error(peek(), stage.text() + " needs a { block }");
        int open = this.index;
        int close = AvslTokens.matchingClose(this.tokens, open);
        List<Token> body = List.copyOf(this.tokens.subList(open + 1, close));
        checkDirectives(body);
        for (Token token : body) {
            if (token.isIdentifier() && token.text().startsWith("gl_")) {
                throw error(token, token.text() + " is raw GLSL; use the AvelSL name for it");
            }
        }
        this.index = close + 1;
        return new Body(location(stage), body, layout);
    }

    private String parenthesizedText() {
        if (!peek().is("(")) throw error(peek(), "expected '('");
        int open = this.index;
        int close = AvslTokens.matchingClose(this.tokens, open);
        this.index = close + 1;
        return AvslTokens.text(this.tokens, open + 1, close).strip();
    }

    private List<String> nameList() {
        expect("(");
        List<String> names = new ArrayList<>();
        while (true) {
            names.add(identifier());
            if (next().is(")")) return names;
            if (!this.tokens.get(this.index - 1).is(",")) {
                throw error(this.tokens.get(this.index - 1), "expected ',' or ')'");
            }
        }
    }

    private List<String> wordList() {
        expect("(");
        List<String> words = new ArrayList<>();
        while (true) {
            Token word = next();
            if (!word.isIdentifier() && word.kind() != AvelGlslLexer.Kind.NUMBER) {
                throw error(word, "expected a name or a number, got '" + word.text() + "'");
            }
            words.add(word.text());
            Token separator = next();
            if (separator.is(")")) return words;
            if (!separator.is(",")) throw error(separator, "expected ',' or ')'");
        }
    }

    private List<String> literalList() {
        expect("(");
        List<String> values = new ArrayList<>();
        while (true) {
            values.add(literal());
            Token separator = next();
            if (separator.is(")")) return values;
            if (!separator.is(",")) throw error(separator, "expected ',' or ')'");
        }
    }

    private List<String> numberList() {
        Token start = peek();
        List<String> values = literalList();
        if (values.contains("true") || values.contains("false")) throw error(start, "expected numbers");
        return values;
    }

    private String literal() {
        Token token = next();
        if (token.is("-")) {
            Token number = next();
            if (number.kind() != AvelGlslLexer.Kind.NUMBER) throw error(number, "expected a number after '-'");
            return "-" + decimal(number);
        }
        if (token.kind() == AvelGlslLexer.Kind.NUMBER) return decimal(token);
        if (token.isWord("true") || token.isWord("false")) return token.text();
        throw error(token, "expected a number, true or false, got '" + token.text() + "'");
    }

    private String decimal(Token number) {
        try {
            new BigDecimal(number.text());
            return number.text();
        } catch (NumberFormatException notDecimal) {
            throw error(number, "write numbers as plain decimals, got " + number.text());
        }
    }

    private String identifier() {
        Token token = next();
        if (!token.isIdentifier()) throw error(token, "expected a name, got '" + token.text() + "'");
        return token.text();
    }

    private void expectWord(String word) {
        Token token = next();
        if (!token.isWord(word)) throw error(token, "expected " + word);
    }

    private void expect(String punctuation) {
        Token token = next();
        if (!token.is(punctuation)) throw error(token, "expected '" + punctuation + "', got '" + token.text() + "'");
    }

    private boolean peekWord(String word) {
        return peek().isWord(word);
    }

    private Token peek() {
        this.index = Math.min(AvslTokens.skipTrivia(this.tokens, this.index), this.tokens.size() - 1);
        return this.tokens.get(this.index);
    }

    private Token next() {
        Token token = peek();
        if (!token.isEnd()) this.index++;
        return token;
    }

    private Location location(Token token) {
        return new Location(this.file, token.line());
    }

    private SyntaxError error(Token token, String message) {
        return new SyntaxError(location(token) + ": " + message);
    }

    private static final class SyntaxError extends RuntimeException {
        SyntaxError(String message) {
            super(message, null, false, false);
        }
    }

    private record GuardFrame(Token opener, List<String> lines) {
    }
}
