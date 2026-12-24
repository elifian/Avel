package dev.elifian.avel.common.shader.syntax;

import dev.elifian.avel.common.shader.ir.AvelShaderIr.BinaryOperator;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.UnaryOperator;
import dev.elifian.avel.common.shader.syntax.AvelShaderLexer.Kind;
import dev.elifian.avel.common.shader.syntax.AvelShaderLexer.Token;
import dev.elifian.avel.common.shader.syntax.AvelShaderSyntax.Assign;
import dev.elifian.avel.common.shader.syntax.AvelShaderSyntax.Attribute;
import dev.elifian.avel.common.shader.syntax.AvelShaderSyntax.Binary;
import dev.elifian.avel.common.shader.syntax.AvelShaderSyntax.Block;
import dev.elifian.avel.common.shader.syntax.AvelShaderSyntax.Break;
import dev.elifian.avel.common.shader.syntax.AvelShaderSyntax.Buffer;
import dev.elifian.avel.common.shader.syntax.AvelShaderSyntax.Call;
import dev.elifian.avel.common.shader.syntax.AvelShaderSyntax.Case;
import dev.elifian.avel.common.shader.syntax.AvelShaderSyntax.Conditional;
import dev.elifian.avel.common.shader.syntax.AvelShaderSyntax.Constant;
import dev.elifian.avel.common.shader.syntax.AvelShaderSyntax.Continue;
import dev.elifian.avel.common.shader.syntax.AvelShaderSyntax.Declaration;
import dev.elifian.avel.common.shader.syntax.AvelShaderSyntax.Declarator;
import dev.elifian.avel.common.shader.syntax.AvelShaderSyntax.Dimension;
import dev.elifian.avel.common.shader.syntax.AvelShaderSyntax.Discard;
import dev.elifian.avel.common.shader.syntax.AvelShaderSyntax.DoWhile;
import dev.elifian.avel.common.shader.syntax.AvelShaderSyntax.Expression;
import dev.elifian.avel.common.shader.syntax.AvelShaderSyntax.ExpressionStatement;
import dev.elifian.avel.common.shader.syntax.AvelShaderSyntax.Field;
import dev.elifian.avel.common.shader.syntax.AvelShaderSyntax.File;
import dev.elifian.avel.common.shader.syntax.AvelShaderSyntax.For;
import dev.elifian.avel.common.shader.syntax.AvelShaderSyntax.Function;
import dev.elifian.avel.common.shader.syntax.AvelShaderSyntax.If;
import dev.elifian.avel.common.shader.syntax.AvelShaderSyntax.Image;
import dev.elifian.avel.common.shader.syntax.AvelShaderSyntax.Import;
import dev.elifian.avel.common.shader.syntax.AvelShaderSyntax.Index;
import dev.elifian.avel.common.shader.syntax.AvelShaderSyntax.Interface;
import dev.elifian.avel.common.shader.syntax.AvelShaderSyntax.Layer;
import dev.elifian.avel.common.shader.syntax.AvelShaderSyntax.Literal;
import dev.elifian.avel.common.shader.syntax.AvelShaderSyntax.LiteralKind;
import dev.elifian.avel.common.shader.syntax.AvelShaderSyntax.Materials;
import dev.elifian.avel.common.shader.syntax.AvelShaderSyntax.Member;
import dev.elifian.avel.common.shader.syntax.AvelShaderSyntax.Name;
import dev.elifian.avel.common.shader.syntax.AvelShaderSyntax.Option;
import dev.elifian.avel.common.shader.syntax.AvelShaderSyntax.Parameter;
import dev.elifian.avel.common.shader.syntax.AvelShaderSyntax.Pass;
import dev.elifian.avel.common.shader.syntax.AvelShaderSyntax.Profile;
import dev.elifian.avel.common.shader.syntax.AvelShaderSyntax.Return;
import dev.elifian.avel.common.shader.syntax.AvelShaderSyntax.Screen;
import dev.elifian.avel.common.shader.syntax.AvelShaderSyntax.ScreenItem;
import dev.elifian.avel.common.shader.syntax.AvelShaderSyntax.Setting;
import dev.elifian.avel.common.shader.syntax.AvelShaderSyntax.Settings;
import dev.elifian.avel.common.shader.syntax.AvelShaderSyntax.Shader;
import dev.elifian.avel.common.shader.syntax.AvelShaderSyntax.Shared;
import dev.elifian.avel.common.shader.syntax.AvelShaderSyntax.StageBlock;
import dev.elifian.avel.common.shader.syntax.AvelShaderSyntax.Statement;
import dev.elifian.avel.common.shader.syntax.AvelShaderSyntax.Struct;
import dev.elifian.avel.common.shader.syntax.AvelShaderSyntax.Switch;
import dev.elifian.avel.common.shader.syntax.AvelShaderSyntax.Target;
import dev.elifian.avel.common.shader.syntax.AvelShaderSyntax.Text;
import dev.elifian.avel.common.shader.syntax.AvelShaderSyntax.Texture;
import dev.elifian.avel.common.shader.syntax.AvelShaderSyntax.TypeParameter;
import dev.elifian.avel.common.shader.syntax.AvelShaderSyntax.TypeRef;
import dev.elifian.avel.common.shader.syntax.AvelShaderSyntax.Unary;
import dev.elifian.avel.common.shader.syntax.AvelShaderSyntax.Uniform;
import dev.elifian.avel.common.shader.syntax.AvelShaderSyntax.Variable;
import dev.elifian.avel.common.shader.syntax.AvelShaderSyntax.VariableDeclaration;
import dev.elifian.avel.common.shader.syntax.AvelShaderSyntax.While;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Recursive-descent parser of AvelSL. A syntax error is reported and parsing resumes at the next statement or top-level
 * declaration, so one run reports every independent error.
 */
public final class AvelShaderParser {
    private static final Set<String> LOCAL_QUALIFIERS = Set.of("const", "out", "flat", "smooth", "noperspective", "patch");
    private static final Set<String> PARAMETER_QUALIFIERS = Set.of("in", "out", "inout", "const");
    private static final Set<String> STATEMENT_WORDS = Set.of("if", "for", "while", "do", "switch", "return", "discard", "break", "continue", "case", "default", "else");
    private static final Map<String, BinaryOperator> COMPOUND_ASSIGNMENTS = Map.ofEntries(
            Map.entry("+=", BinaryOperator.ADD), Map.entry("-=", BinaryOperator.SUBTRACT), Map.entry("*=", BinaryOperator.MULTIPLY),
            Map.entry("/=", BinaryOperator.DIVIDE), Map.entry("%=", BinaryOperator.MODULO), Map.entry("<<=", BinaryOperator.SHIFT_LEFT),
            Map.entry(">>=", BinaryOperator.SHIFT_RIGHT), Map.entry("&=", BinaryOperator.BIT_AND), Map.entry("|=", BinaryOperator.BIT_OR),
            Map.entry("^=", BinaryOperator.BIT_XOR));
    /* Binary operators by precedence level, loosest first; every level is left associative. */
    private static final List<Map<String, BinaryOperator>> BINARY_LEVELS = List.of(
            Map.of("||", BinaryOperator.OR),
            Map.of("^^", BinaryOperator.XOR),
            Map.of("&&", BinaryOperator.AND),
            Map.of("|", BinaryOperator.BIT_OR),
            Map.of("^", BinaryOperator.BIT_XOR),
            Map.of("&", BinaryOperator.BIT_AND),
            Map.of("==", BinaryOperator.EQUAL, "!=", BinaryOperator.NOT_EQUAL),
            Map.of("<", BinaryOperator.LESS, ">", BinaryOperator.GREATER, "<=", BinaryOperator.LESS_EQUAL, ">=", BinaryOperator.GREATER_EQUAL),
            Map.of("<<", BinaryOperator.SHIFT_LEFT, ">>", BinaryOperator.SHIFT_RIGHT),
            Map.of("+", BinaryOperator.ADD, "-", BinaryOperator.SUBTRACT),
            Map.of("*", BinaryOperator.MULTIPLY, "/", BinaryOperator.DIVIDE, "%", BinaryOperator.MODULO));

    private final String file;
    private final String text;
    private final List<Token> tokens;
    private final List<AvelShaderProblem> problems;
    private int index;
    private int errorIndex;

    private AvelShaderParser(String file, String text, List<AvelShaderProblem> problems) {
        this.file = file;
        this.text = text;
        this.problems = problems;
        this.tokens = AvelShaderLexer.tokenize(file, text, problems);
    }

    /** Parses {@code text}, loaded as module {@code file}; errors go to {@code problems} and the declarations around them are kept. */
    public static File parse(String file, String text, List<AvelShaderProblem> problems) {
        AvelShaderParser parser = new AvelShaderParser(file, text, problems);
        return new File(file, parser.declarations());
    }

    private static final class SyntaxError extends RuntimeException {
        private static final long serialVersionUID = 1L;

        private SyntaxError() {
            super(null, null, false, false);
        }
    }

    private List<Declaration> declarations() {
        List<Declaration> declarations = new ArrayList<>();
        while (this.peek().kind() != Kind.END) {
            int start = this.index;
            try {
                this.declaration(declarations);
            } catch (SyntaxError error) {
                this.recoverTopLevel(start);
            }
        }
        return declarations;
    }

    /* Skips to the token after the ';' or the closing '}' that ends the broken declaration. */
    private void recoverTopLevel(int start) {
        this.rewindToError(start);
        if (this.index == start) this.index++;
        int depth = 0;
        while (this.peek().kind() != Kind.END) {
            Token token = this.next();
            if (token.is("{")) {
                depth++;
            } else if (token.is("}")) {
                depth--;
                if (depth <= 0) {
                    if (this.peek().is(";")) this.index++;
                    return;
                }
            } else if (token.is(";") && depth <= 0) {
                return;
            }
        }
    }

    private void declaration(List<Declaration> declarations) {
        Token first = this.peek();
        AvelShaderLocation location = this.location(first);
        if (first.kind() != Kind.IDENTIFIER) throw this.error(first, "expected a declaration, got '" + first.text() + "'");
        switch (first.text()) {
            case "import" -> declarations.add(this.importDeclaration(location));
            case "private" -> {
                this.next();
                this.privateDeclaration(declarations);
            }
            case "option" -> declarations.add(this.option(location));
            case "target" -> declarations.add(this.target(location));
            case "image" -> declarations.add(this.image(location));
            case "buffer" -> declarations.add(this.buffer(location));
            case "texture" -> declarations.add(this.texture(location));
            case "uniform" -> declarations.add(this.uniform(location));
            case "shared" -> declarations.add(this.shared(location));
            case "extern" -> declarations.add(this.externDeclaration(location));
            case "variable" -> declarations.add(this.variable(location));
            case "dimension" -> declarations.add(this.dimension(location));
            case "blocks", "items", "entities" -> declarations.add(this.materials(location));
            case "world", "shadow", "menu" -> declarations.add(this.settings(location));
            case "profile" -> declarations.add(this.profile(location));
            case "screen" -> declarations.add(this.screen(location));
            case "text" -> declarations.add(this.text(location));
            case "pass" -> declarations.add(this.pass(location));
            case "layer" -> declarations.add(this.layer(location));
            case "shader" -> declarations.add(this.shader(location));
            case "raw" -> throw this.error(first, "raw blocks are gone: declare host resources in the prelude and write shader code in AvelSL");
            case "in", "out", "layout", "varying", "attribute", "precision" -> throw this.error(first, "'" + first.text() + "' declarations do not exist in AvelSL: use out in a stage block for interpolants and target, image, texture or uniform for resources");
            default -> this.typedDeclaration(declarations, false);
        }
    }

    private void privateDeclaration(List<Declaration> declarations) {
        Token token = this.peek();
        if (token.isWord("option") || token.isWord("target") || token.isWord("image") || token.isWord("buffer") || token.isWord("texture") || token.isWord("uniform") || token.isWord("pass") || token.isWord("layer") || token.isWord("import") || token.isWord("blocks") || token.isWord("items") || token.isWord("entities")) {
            throw this.error(token, "only structs, interfaces, constants and functions can be private");
        }
        this.typedDeclaration(declarations, true);
    }

    private void typedDeclaration(List<Declaration> declarations, boolean isPrivate) {
        AvelShaderLocation location = this.location(this.peek());
        if (this.peekWord("struct")) {
            declarations.add(this.struct(location, isPrivate));
        } else if (this.peekWord("interface")) {
            declarations.add(this.interfaceDeclaration(location, isPrivate));
        } else if (this.peekWord("const")) {
            this.next();
            this.constants(declarations, isPrivate);
        } else {
            TypeRef type = this.type();
            Token name = this.identifierToken();
            if (this.peek().is("(") || this.peek().is("<")) {
                declarations.add(this.function(type, name, isPrivate));
                return;
            }
            throw this.error(name, "top-level variables do not exist in AvelSL: use const for a constant, a local inside a function, or a buffer for shared state");
        }
    }

    private Import importDeclaration(AvelShaderLocation location) {
        this.next();
        String path = this.string();
        String alias = null;
        if (this.peekWord("as")) {
            this.next();
            alias = this.identifier();
        }
        this.expect(";");
        return new Import(path, alias, location);
    }

    private Option option(AvelShaderLocation location) {
        this.next();
        boolean isLive = false;
        if (this.peekWord("live")) {
            this.next();
            isLive = true;
        }
        TypeRef type = this.type();
        String name = this.identifier();
        this.expect("=");
        Expression value = this.assignment();
        List<Attribute> attributes = this.attributes();
        this.expect(";");
        return new Option(name, type, isLive, value, attributes, location);
    }

    private Target target(AvelShaderLocation location) {
        this.next();
        String name = this.identifier();
        this.expect(":");
        String format = this.identifier();
        List<Attribute> attributes = this.attributes();
        this.expect(";");
        return new Target(name, format, attributes, location);
    }

    private Image image(AvelShaderLocation location) {
        this.next();
        String name = this.identifier();
        this.expect(":");
        String format = this.identifier();
        List<Attribute> attributes = this.attributes();
        this.expect(";");
        return new Image(name, format, attributes, location);
    }

    private Buffer buffer(AvelShaderLocation location) {
        this.next();
        String name = this.identifier();
        List<Attribute> attributes = this.attributes();
        this.expect("{");
        List<Field> members = new ArrayList<>();
        while (!this.peek().is("}")) {
            if (this.peek().kind() == Kind.END) throw this.error(this.peek(), "buffer " + name + " is missing its closing '}'");
            this.fields(members);
        }
        this.next();
        if (this.peek().is(";")) this.next();
        return new Buffer(name, members, attributes, location);
    }

    private Texture texture(AvelShaderLocation location) {
        this.next();
        Token first = this.identifierToken();
        if (this.peek().kind() == Kind.IDENTIFIER) {
            TypeRef type = new TypeRef(first.text(), List.of(), this.location(first));
            String name = this.identifier();
            this.expect(";");
            return new Texture(name, type, null, List.of(), location);
        }
        this.expect("=");
        Token value = this.next();
        String text;
        if (value.kind() == Kind.STRING) {
            text = unquote(value.text());
        } else if (value.kind() == Kind.INTEGER) {
            text = value.text();
        } else {
            throw this.error(value, "texture needs a quoted path, or in a core shader the shader texture unit, like texture mask = 3;");
        }
        List<Attribute> attributes = this.attributes();
        this.expect(";");
        return new Texture(first.text(), null, text, attributes, location);
    }

    private Uniform uniform(AvelShaderLocation location) {
        this.next();
        TypeRef type = this.type();
        String name = this.identifier();
        if (this.peek().is(";")) {
            this.next();
            return new Uniform(type, name, null, false, location);
        }
        this.expect("=");
        return new Uniform(type, name, this.rawUntilSemicolon(), false, location);
    }

    private Shared shared(AvelShaderLocation location) {
        this.next();
        TypeRef type = this.type();
        String name = this.identifier();
        TypeRef declared = this.withDimensions(type, this.dimensions());
        this.expect(";");
        return new Shared(declared, name, location);
    }

    /** {@code extern uniform T name[N];} or {@code extern T name(parameters);}: the host's GLSL declares or defines it. */
    private Declaration externDeclaration(AvelShaderLocation location) {
        this.next();
        if (this.peekWord("uniform")) {
            this.next();
            TypeRef type = this.type();
            String name = this.identifier();
            TypeRef declared = this.withDimensions(type, this.dimensions());
            this.expect(";");
            return new Uniform(declared, name, null, true, location);
        }
        TypeRef returnType = this.type();
        Token name = this.identifierToken();
        List<Parameter> parameters = this.parameters();
        this.expect(";");
        return new Function(returnType, name.text(), List.of(), parameters, null, false, this.location(name));
    }

    private Variable variable(AvelShaderLocation location) {
        this.next();
        TypeRef type = this.type();
        String name = this.identifier();
        this.expect("=");
        return new Variable(type, name, this.rawUntilSemicolon(), location);
    }

    private Dimension dimension(AvelShaderLocation location) {
        this.next();
        String name = this.identifier();
        this.expect("=");
        List<String> ids = new ArrayList<>();
        ids.add(this.string());
        while (this.peek().is(",")) {
            this.next();
            ids.add(this.string());
        }
        this.expect(";");
        return new Dimension(name, ids, location);
    }

    private Materials materials(AvelShaderLocation location) {
        String keyword = this.next().text();
        String name = this.identifier();
        this.expect("(");
        List<String> ids = new ArrayList<>();
        ids.add(this.string());
        while (this.peek().is(",")) {
            this.next();
            ids.add(this.string());
        }
        this.expect(")");
        String number = null;
        if (this.peek().is("=")) {
            this.next();
            Token value = this.next();
            if (value.kind() != Kind.INTEGER) throw this.error(value, keyword + " " + name + " takes a whole number after =, like " + keyword + " " + name + "(...) = 10004;");
            number = value.text();
        }
        this.expect(";");
        return new Materials(keyword, name, ids, number, location);
    }

    private Settings settings(AvelShaderLocation location) {
        String block = this.next().text();
        this.expect("{");
        List<Setting> settings = new ArrayList<>();
        while (!this.peek().is("}")) {
            Token key = this.identifierToken();
            this.expect("=");
            settings.add(new Setting(key.text(), this.rawUntilSemicolon(), this.location(key)));
        }
        this.next();
        return new Settings(block, settings, location);
    }

    private Profile profile(AvelShaderLocation location) {
        this.next();
        String name = this.identifier();
        String parent = null;
        if (this.peek().is(":")) {
            this.next();
            parent = this.identifier();
        }
        this.expect("{");
        List<Setting> values = new ArrayList<>();
        while (!this.peek().is("}")) {
            Token key = this.identifierToken();
            this.expect("=");
            values.add(new Setting(key.text(), this.rawUntilSemicolon(), this.location(key)));
        }
        this.next();
        return new Profile(name, parent, values, location);
    }

    /* Items are words separated by commas; a trailing comma is allowed. */
    private Screen screen(AvelShaderLocation location) {
        this.next();
        String name = this.identifier();
        List<Attribute> attributes = this.attributes();
        this.expect("{");
        List<ScreenItem> items = new ArrayList<>();
        while (!this.peek().is("}")) {
            Token item = this.identifierToken();
            items.add(new ScreenItem(item.text(), this.location(item)));
            if (!this.peek().is("}")) this.expect(",");
        }
        this.next();
        return new Screen(name, attributes, items, location);
    }

    /* A key is the source text up to '=', so lang keys such as value.SHADOW_SOFTNESS.0.5 keep their dots and digits. */
    private Text text(AvelShaderLocation location) {
        this.next();
        String language = this.identifier();
        this.expect("{");
        List<Setting> texts = new ArrayList<>();
        while (!this.peek().is("}")) {
            Token first = this.peek();
            while (!this.peek().is("=")) {
                if (this.peek().kind() == Kind.END || this.peek().is(";") || this.peek().is("}")) throw this.error(this.peek(), "expected '=' after the text key");
                this.index++;
            }
            String key = this.text.substring(first.offset(), this.peek().offset()).strip();
            this.next();
            texts.add(new Setting(key, this.string(), this.location(first)));
            this.expect(";");
        }
        this.next();
        return new Text(language, texts, location);
    }

    private Pass pass(AvelShaderLocation location) {
        this.next();
        String name = this.identifier();
        if (this.peek().is(".")) throw this.error(this.peek(), "a pass name is one word; Iris slot names like composite.bloom are gone, the pass order is the order of the pass blocks");
        List<Attribute> attributes = this.attributes();
        return new Pass(name, attributes, this.stageBlocks(), location);
    }

    private Layer layer(AvelShaderLocation location) {
        this.next();
        String name = this.identifier();
        List<Attribute> attributes = this.attributes();
        if (this.peek().is(";")) {
            this.next();
            return new Layer(name, attributes, null, location);
        }
        return new Layer(name, attributes, this.block(), location);
    }

    private Shader shader(AvelShaderLocation location) {
        this.next();
        List<Attribute> attributes = this.attributes();
        return new Shader(attributes, this.stageBlocks(), location);
    }

    private List<StageBlock> stageBlocks() {
        this.expect("{");
        List<StageBlock> stages = new ArrayList<>();
        while (!this.peek().is("}")) {
            Token stage = this.identifierToken();
            List<String> layout = List.of();
            if (this.peek().is("(")) layout = this.parenthesizedArguments();
            stages.add(new StageBlock(stage.text(), layout, this.block(), this.location(stage)));
        }
        this.next();
        return stages;
    }

    private Struct struct(AvelShaderLocation location, boolean isPrivate) {
        this.next();
        String name = this.identifier();
        List<String> interfaces = new ArrayList<>();
        if (this.peek().is(":")) {
            this.next();
            interfaces.add(this.qualifiedName());
            while (this.peek().is(",")) {
                this.next();
                interfaces.add(this.qualifiedName());
            }
        }
        this.expect("{");
        List<Field> fields = new ArrayList<>();
        List<Function> methods = new ArrayList<>();
        while (!this.peek().is("}")) {
            if (this.peek().kind() == Kind.END) throw this.error(this.peek(), "struct " + name + " is missing its closing '}'");
            int start = this.index;
            TypeRef type = this.type();
            Token member = this.identifierToken();
            if (this.peek().is("(") || this.peek().is("<")) {
                methods.add(this.function(type, member, false));
                continue;
            }
            this.index = start;
            this.fields(fields);
        }
        this.next();
        if (this.peek().is(";")) this.next();
        return new Struct(name, interfaces, fields, methods, isPrivate, location);
    }

    private Interface interfaceDeclaration(AvelShaderLocation location, boolean isPrivate) {
        this.next();
        String name = this.identifier();
        this.expect("{");
        List<Function> methods = new ArrayList<>();
        while (!this.peek().is("}")) {
            if (this.peek().kind() == Kind.END) throw this.error(this.peek(), "interface " + name + " is missing its closing '}'");
            TypeRef type = this.type();
            Token method = this.identifierToken();
            List<Parameter> parameters = this.parameters();
            if (this.peek().is("{")) throw this.error(this.peek(), "interface methods have no body; implement " + method.text() + " in the structs");
            this.expect(";");
            methods.add(new Function(type, method.text(), List.of(), parameters, null, false, this.location(method)));
        }
        this.next();
        if (this.peek().is(";")) this.next();
        return new Interface(name, methods, isPrivate, location);
    }

    private void constants(List<Declaration> declarations, boolean isPrivate) {
        TypeRef type = this.type();
        do {
            Token name = this.identifierToken();
            TypeRef declared = this.withDimensions(type, this.dimensions());
            if (!this.peek().is("=")) throw this.error(this.peek(), "constant " + name.text() + " needs a value");
            this.next();
            declarations.add(new Constant(declared, name.text(), this.assignment(), isPrivate, this.location(name)));
        } while (this.accept(","));
        this.expect(";");
    }

    private void fields(List<Field> fields) {
        TypeRef type = this.type();
        do {
            Token name = this.identifierToken();
            fields.add(new Field(this.withDimensions(type, this.dimensions()), name.text(), this.location(name)));
        } while (this.accept(","));
        this.expect(";");
    }

    private Function function(TypeRef returnType, Token name, boolean isPrivate) {
        List<TypeParameter> typeParameters = new ArrayList<>();
        if (this.peek().is("<")) {
            this.next();
            do {
                Token parameter = this.identifierToken();
                List<String> bounds = new ArrayList<>();
                if (this.accept(":")) {
                    bounds.add(this.qualifiedName());
                    while (this.accept("&")) bounds.add(this.qualifiedName());
                }
                typeParameters.add(new TypeParameter(parameter.text(), bounds, this.location(parameter)));
            } while (this.accept(","));
            this.expect(">");
        }
        List<Parameter> parameters = this.parameters();
        if (!this.peek().is("{")) throw this.error(this.peek(), "function " + name.text() + " needs a body; AvelSL has no prototypes, declarations may come in any order");
        return new Function(returnType, name.text(), typeParameters, parameters, this.block(), isPrivate, this.location(name));
    }

    private List<Parameter> parameters() {
        this.expect("(");
        List<Parameter> parameters = new ArrayList<>();
        if (this.peekWord("void") && this.peekAt(1).is(")")) this.next();
        if (this.accept(")")) return parameters;
        do {
            Token first = this.peek();
            String qualifier = "";
            if (first.kind() == Kind.IDENTIFIER && PARAMETER_QUALIFIERS.contains(first.text())) {
                this.next();
                qualifier = first.text();
            }
            TypeRef type = this.type();
            Token name = this.identifierToken();
            parameters.add(new Parameter(qualifier, this.withDimensions(type, this.dimensions()), name.text(), this.location(name)));
        } while (this.accept(","));
        this.expect(")");
        return parameters;
    }

    private TypeRef type() {
        Token first = this.peek();
        String name = this.qualifiedName();
        return new TypeRef(name, this.dimensions(), this.location(first));
    }

    private String qualifiedName() {
        Token first = this.identifierToken();
        if (STATEMENT_WORDS.contains(first.text())) throw this.error(first, "expected a type, got '" + first.text() + "'");
        if (this.peek().is(".") && this.peekAt(1).kind() == Kind.IDENTIFIER) {
            this.next();
            return first.text() + "." + this.identifier();
        }
        return first.text();
    }

    private List<Expression> dimensions() {
        List<Expression> dimensions = new ArrayList<>();
        while (this.peek().is("[")) {
            this.next();
            if (this.accept("]")) {
                dimensions.add(null);
                continue;
            }
            dimensions.add(this.expression());
            this.expect("]");
        }
        return dimensions;
    }

    private TypeRef withDimensions(TypeRef type, List<Expression> dimensions) {
        if (dimensions.isEmpty()) return type;
        List<Expression> all = new ArrayList<>(dimensions);
        all.addAll(type.dimensions());
        return new TypeRef(type.name(), all, type.location());
    }

    private List<Attribute> attributes() {
        List<Attribute> attributes = new ArrayList<>();
        while (this.peek().kind() == Kind.IDENTIFIER) {
            Token name = this.next();
            if (!this.peek().is("(")) {
                attributes.add(new Attribute(name.text(), List.of(), null, this.location(name)));
                continue;
            }
            if (name.text().equals("when")) {
                this.next();
                int start = this.peek().offset();
                Expression condition = this.expression();
                Token close = this.peek();
                this.expect(")");
                attributes.add(new Attribute("when", List.of(this.text.substring(start, close.offset()).strip()), condition, this.location(name)));
                continue;
            }
            attributes.add(new Attribute(name.text(), this.parenthesizedArguments(), null, this.location(name)));
        }
        return attributes;
    }

    /* Reads '(' a, b c, ... ')' and returns the source text of each top-level argument. */
    private List<String> parenthesizedArguments() {
        Token open = this.peek();
        this.expect("(");
        List<String> arguments = new ArrayList<>();
        int depth = 0;
        int start = this.peek().offset();
        while (true) {
            Token token = this.next();
            if (token.kind() == Kind.END) throw this.error(open, "missing ')'");
            if (token.is("(") || token.is("[") || token.is("{")) {
                depth++;
            } else if ((token.is(")") || token.is("]") || token.is("}")) && depth > 0) {
                depth--;
            } else if (token.is(")") || token.is(",") && depth == 0) {
                String argument = this.text.substring(start, token.offset()).strip();
                if (!argument.isEmpty() || token.is(",")) arguments.add(argument);
                if (token.is(")")) return arguments;
                start = this.peek().offset();
            }
        }
    }

    private String rawUntilSemicolon() {
        Token first = this.peek();
        int depth = 0;
        while (true) {
            Token token = this.peek();
            if (token.kind() == Kind.END) throw this.error(first, "missing ';'");
            if (token.is("(") || token.is("[") || token.is("{")) depth++;
            else if (token.is(")") || token.is("]") || token.is("}")) depth--;
            else if (token.is(";") && depth == 0) break;
            this.index++;
        }
        String raw = this.text.substring(first.offset(), this.peek().offset()).strip();
        this.next();
        return raw;
    }

    private Block block() {
        Token open = this.peek();
        this.expect("{");
        List<Statement> statements = new ArrayList<>();
        while (!this.peek().is("}")) {
            if (this.peek().kind() == Kind.END) {
                this.error(open, "missing '}' for the block opened here");
                return new Block(statements, this.location(open));
            }
            int start = this.index;
            try {
                Statement statement = this.statement();
                if (statement != null) statements.add(statement);
            } catch (SyntaxError error) {
                this.recoverStatement(start);
            }
        }
        this.next();
        return new Block(statements, this.location(open));
    }

    /* Recovery starts at the offending token, so a token consumed before the error was noticed cannot hide the next declaration. */
    private void rewindToError(int start) {
        if (this.errorIndex >= start && this.errorIndex < this.index) this.index = this.errorIndex;
    }

    /* Skips past the ';' or the balanced '}' that ends the broken statement, stopping before the '}' of the enclosing block. */
    private void recoverStatement(int start) {
        this.rewindToError(start);
        if (this.index == start && !this.peek().is("}")) this.index++;
        int depth = 0;
        while (this.peek().kind() != Kind.END) {
            Token token = this.peek();
            if (token.is("}") && depth == 0) return;
            this.index++;
            if (token.is("{")) {
                depth++;
            } else if (token.is("}")) {
                depth--;
                if (depth == 0) return;
            } else if (token.is(";") && depth == 0) {
                return;
            }
        }
    }

    private Statement statement() {
        Token token = this.peek();
        AvelShaderLocation location = this.location(token);
        if (token.is("{")) return this.block();
        if (token.is(";")) {
            this.next();
            return null;
        }
        if (token.kind() == Kind.IDENTIFIER) {
            switch (token.text()) {
                case "if" -> {
                    this.next();
                    this.expect("(");
                    Expression condition = this.expression();
                    this.expect(")");
                    Statement then = this.nested();
                    Statement otherwise = null;
                    if (this.peekWord("else")) {
                        this.next();
                        otherwise = this.nested();
                    }
                    return new If(condition, then, otherwise, location);
                }
                case "for" -> {
                    return this.forStatement(location);
                }
                case "while" -> {
                    this.next();
                    this.expect("(");
                    Expression condition = this.expression();
                    this.expect(")");
                    return new While(condition, this.nested(), location);
                }
                case "do" -> {
                    this.next();
                    Statement body = this.nested();
                    this.expectWord("while");
                    this.expect("(");
                    Expression condition = this.expression();
                    this.expect(")");
                    this.expect(";");
                    return new DoWhile(body, condition, location);
                }
                case "switch" -> {
                    return this.switchStatement(location);
                }
                case "return" -> {
                    this.next();
                    Expression value = this.peek().is(";") ? null : this.expression();
                    this.expect(";");
                    return new Return(value, location);
                }
                case "discard" -> {
                    this.next();
                    this.expect(";");
                    return new Discard(location);
                }
                case "break" -> {
                    this.next();
                    this.expect(";");
                    return new Break(location);
                }
                case "continue" -> {
                    this.next();
                    this.expect(";");
                    return new Continue(location);
                }
                default -> {
                    if (this.isDeclarationStart()) return this.variableDeclaration(location);
                }
            }
        }
        Expression expression = this.expression();
        this.expect(";");
        return new ExpressionStatement(expression, location);
    }

    /* A nested statement body; a lone declaration as an if or loop body is legal GLSL but declares nothing usable. */
    private Statement nested() {
        Statement statement = this.statement();
        return statement == null ? new Block(List.of(), this.location(this.peekAt(-1))) : statement;
    }

    private Statement forStatement(AvelShaderLocation location) {
        this.next();
        this.expect("(");
        Statement init = null;
        if (!this.peek().is(";")) {
            if (this.isDeclarationStart()) {
                init = this.variableDeclaration(this.location(this.peek()));
            } else {
                AvelShaderLocation initLocation = this.location(this.peek());
                init = new ExpressionStatement(this.expression(), initLocation);
                this.expect(";");
            }
        } else {
            this.next();
        }
        Expression condition = this.peek().is(";") ? null : this.expression();
        this.expect(";");
        Expression update = this.peek().is(")") ? null : this.expression();
        this.expect(")");
        return new For(init, condition, update, this.nested(), location);
    }

    private Statement switchStatement(AvelShaderLocation location) {
        this.next();
        this.expect("(");
        Expression selector = this.expression();
        this.expect(")");
        this.expect("{");
        List<Case> cases = new ArrayList<>();
        while (!this.peek().is("}")) {
            Token label = this.peek();
            if (!label.isWord("case") && !label.isWord("default")) throw this.error(label, "expected case or default in switch");
            List<Expression> labels = new ArrayList<>();
            boolean isDefault = false;
            while (this.peekWord("case") || this.peekWord("default")) {
                if (this.next().text().equals("default")) {
                    isDefault = true;
                } else {
                    labels.add(this.conditional());
                }
                this.expect(":");
            }
            List<Statement> statements = new ArrayList<>();
            while (!this.peek().is("}") && !this.peekWord("case") && !this.peekWord("default")) {
                if (this.peek().kind() == Kind.END) throw this.error(this.peek(), "switch is missing its closing '}'");
                Statement statement = this.statement();
                if (statement != null) statements.add(statement);
            }
            cases.add(new Case(labels, isDefault, statements, this.location(label)));
        }
        this.next();
        return new Switch(selector, cases, location);
    }

    /* A declaration starts with qualifiers, or with a type (name, qualified name, array dimensions) followed by a name. */
    private boolean isDeclarationStart() {
        Token first = this.peek();
        if (first.kind() != Kind.IDENTIFIER || STATEMENT_WORDS.contains(first.text())) return false;
        if (LOCAL_QUALIFIERS.contains(first.text())) return true;
        int at = this.index + 1;
        if (this.tokens.get(at).is(".") && this.tokens.get(at + 1).kind() == Kind.IDENTIFIER && this.tokens.get(at + 2).kind() == Kind.IDENTIFIER) at += 2;
        while (this.tokens.get(at).is("[")) {
            int depth = 0;
            do {
                Token token = this.tokens.get(at++);
                if (token.is("[")) depth++;
                else if (token.is("]")) depth--;
                else if (token.kind() == Kind.END) return false;
            } while (depth > 0);
        }
        return this.tokens.get(at).kind() == Kind.IDENTIFIER;
    }

    private VariableDeclaration variableDeclaration(AvelShaderLocation location) {
        List<String> qualifiers = new ArrayList<>();
        while (this.peek().kind() == Kind.IDENTIFIER && LOCAL_QUALIFIERS.contains(this.peek().text())) qualifiers.add(this.next().text());
        TypeRef type = this.type();
        List<Declarator> declarators = new ArrayList<>();
        do {
            Token name = this.identifierToken();
            List<Expression> dimensions = this.dimensions();
            Expression initializer = null;
            if (this.accept("=")) initializer = this.assignment();
            declarators.add(new Declarator(name.text(), dimensions, initializer, this.location(name)));
        } while (this.accept(","));
        this.expect(";");
        return new VariableDeclaration(qualifiers, type, declarators, location);
    }

    private Expression expression() {
        Expression left = this.assignment();
        while (this.peek().is(",")) {
            Token comma = this.next();
            left = new Binary(BinaryOperator.SEQUENCE, left, this.assignment(), this.location(comma));
        }
        return left;
    }

    private Expression assignment() {
        Expression target = this.conditional();
        Token token = this.peek();
        if (token.is("=")) {
            this.next();
            return new Assign(null, target, this.assignment(), this.location(token));
        }
        BinaryOperator compound = token.kind() == Kind.PUNCTUATION ? COMPOUND_ASSIGNMENTS.get(token.text()) : null;
        if (compound != null) {
            this.next();
            return new Assign(compound, target, this.assignment(), this.location(token));
        }
        return target;
    }

    private Expression conditional() {
        Expression condition = this.binary(0);
        if (!this.peek().is("?")) return condition;
        Token question = this.next();
        Expression whenTrue = this.expression();
        this.expect(":");
        Expression whenFalse = this.assignment();
        return new Conditional(condition, whenTrue, whenFalse, this.location(question));
    }

    private Expression binary(int level) {
        if (level == BINARY_LEVELS.size()) return this.unary();
        Expression left = this.binary(level + 1);
        while (true) {
            Token token = this.peek();
            BinaryOperator operator = token.kind() == Kind.PUNCTUATION ? BINARY_LEVELS.get(level).get(token.text()) : null;
            if (operator == null) return left;
            this.next();
            left = new Binary(operator, left, this.binary(level + 1), this.location(token));
        }
    }

    private Expression unary() {
        Token token = this.peek();
        AvelShaderLocation location = this.location(token);
        if (token.kind() == Kind.PUNCTUATION) {
            switch (token.text()) {
                case "-" -> {
                    this.next();
                    return new Unary(UnaryOperator.NEGATE, this.unary(), location);
                }
                case "+" -> {
                    this.next();
                    return this.unary();
                }
                case "!" -> {
                    this.next();
                    return new Unary(UnaryOperator.NOT, this.unary(), location);
                }
                case "~" -> {
                    this.next();
                    return new Unary(UnaryOperator.BIT_NOT, this.unary(), location);
                }
                case "++" -> {
                    this.next();
                    return new Unary(UnaryOperator.PRE_INCREMENT, this.unary(), location);
                }
                case "--" -> {
                    this.next();
                    return new Unary(UnaryOperator.PRE_DECREMENT, this.unary(), location);
                }
                default -> {
                }
            }
        }
        return this.postfix(this.primary());
    }

    private Expression postfix(Expression base) {
        Expression expression = base;
        while (true) {
            Token token = this.peek();
            AvelShaderLocation location = this.location(token);
            if (token.is(".")) {
                this.next();
                expression = new Member(expression, this.identifier(), location);
            } else if (token.is("[")) {
                this.next();
                if (this.peek().is("]") && this.peekAt(1).is("(")) {
                    this.next();
                    expression = new Index(expression, null, location);
                    continue;
                }
                Expression index = this.expression();
                this.expect("]");
                expression = new Index(expression, index, location);
            } else if (token.is("(")) {
                this.next();
                List<Expression> arguments = new ArrayList<>();
                if (this.peekWord("void") && this.peekAt(1).is(")")) this.next();
                if (!this.peek().is(")")) {
                    do {
                        arguments.add(this.assignment());
                    } while (this.accept(","));
                }
                this.expect(")");
                expression = new Call(expression, arguments, location);
            } else if (token.is("++")) {
                this.next();
                expression = new Unary(UnaryOperator.POST_INCREMENT, expression, location);
            } else if (token.is("--")) {
                this.next();
                expression = new Unary(UnaryOperator.POST_DECREMENT, expression, location);
            } else {
                return expression;
            }
        }
    }

    private Expression primary() {
        Token token = this.next();
        AvelShaderLocation location = this.location(token);
        switch (token.kind()) {
            case INTEGER -> {
                boolean isUnsigned = token.text().endsWith("u") || token.text().endsWith("U");
                return new Literal(isUnsigned ? LiteralKind.UINT : LiteralKind.INT, token.text(), location);
            }
            case FLOAT -> {
                return new Literal(LiteralKind.FLOAT, token.text(), location);
            }
            case IDENTIFIER -> {
                if (token.text().equals("true") || token.text().equals("false")) return new Literal(LiteralKind.BOOL, token.text(), location);
                if (STATEMENT_WORDS.contains(token.text())) throw this.error(token, "expected an expression, got '" + token.text() + "'");
                return new Name(token.text(), location);
            }
            case PUNCTUATION -> {
                if (token.is("(")) {
                    Expression inner = this.expression();
                    this.expect(")");
                    return inner;
                }
                throw this.error(token, "expected an expression, got '" + token.text() + "'");
            }
            case STRING -> throw this.error(token, "strings are only allowed in pack declarations");
            default -> throw this.error(token, "unexpected end of file");
        }
    }

    private static String unquote(String text) {
        return text.substring(1, text.length() - 1);
    }

    private String string() {
        Token token = this.next();
        if (token.kind() != Kind.STRING) throw this.error(token, "expected a quoted string, got '" + token.text() + "'");
        return unquote(token.text());
    }

    private String identifier() {
        return this.identifierToken().text();
    }

    private Token identifierToken() {
        Token token = this.next();
        if (token.kind() != Kind.IDENTIFIER) throw this.error(token, "expected a name, got '" + (token.kind() == Kind.END ? "end of file" : token.text()) + "'");
        return token;
    }

    private void expect(String punctuation) {
        Token token = this.peek();
        if (!token.is(punctuation)) throw this.error(token, "expected '" + punctuation + "', got '" + (token.kind() == Kind.END ? "end of file" : token.text()) + "'");
        this.index++;
    }

    private void expectWord(String word) {
        Token token = this.peek();
        if (!token.isWord(word)) throw this.error(token, "expected '" + word + "', got '" + token.text() + "'");
        this.index++;
    }

    private boolean accept(String punctuation) {
        if (!this.peek().is(punctuation)) return false;
        this.index++;
        return true;
    }

    private boolean peekWord(String word) {
        return this.peek().isWord(word);
    }

    private Token peek() {
        return this.tokens.get(this.index);
    }

    private Token peekAt(int offset) {
        return this.tokens.get(Math.min(Math.max(this.index + offset, 0), this.tokens.size() - 1));
    }

    private Token next() {
        Token token = this.tokens.get(this.index);
        if (token.kind() != Kind.END) this.index++;
        return token;
    }

    private AvelShaderLocation location(Token token) {
        return new AvelShaderLocation(this.file, token.line());
    }

    private SyntaxError error(Token token, String message) {
        this.problems.add(new AvelShaderProblem(this.location(token), message));
        this.errorIndex = this.tokens.indexOf(token);
        return new SyntaxError();
    }
}
