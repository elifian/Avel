package dev.elifian.avel.common.avsl;

import dev.elifian.avel.common.avsl.AvslModule.Body;
import dev.elifian.avel.common.avsl.AvslModule.Declaration;
import dev.elifian.avel.common.avsl.AvslModule.Location;
import dev.elifian.avel.common.avsl.AvslModule.Pass;
import dev.elifian.avel.common.avsl.AvslTokens.Token;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslLexer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Lowers one pass to GLSL 450 stage sources and records which resources it reads and writes. */
final class AvslPassCompiler {
    static final String OUTPUT_PREFIX = "avsl_out_";
    private static final String SCREEN_OUTPUT = OUTPUT_PREFIX + "screen";
    private static final Set<String> BUILT_IN_SAMPLERS = Set.of("gtexture", "lightmap", "normals", "specular", "noisetex", "depthtex0", "depthtex1", "depthtex2", "shadowtex0", "shadowtex1", "shadowcolor0", "shadowcolor1");
    private static final Set<String> SHADOW_SAMPLERS = Set.of("shadowtex0", "shadowtex1");
    private static final Set<String> ASSIGNMENTS = Set.of("=", "+=", "-=", "*=", "/=", "%=", "&=", "|=", "^=", "<<=", ">>=", "++", "--");
    private static final Set<String> IMAGE_ACCESS = Set.of("imageStore", "imageLoad", "imageSize", "imageAtomicAdd", "imageAtomicMin", "imageAtomicMax", "imageAtomicAnd", "imageAtomicOr", "imageAtomicXor", "imageAtomicExchange", "imageAtomicCompSwap");
    private static final Set<String> STATEMENT_STARTS = Set.of(";", "{", "}");
    private static final Map<String, String> VERTEX_MEMBERS = Map.of("position", "avel_vertex_position()", "color", "avel_vertex_color()", "uv0", "avel_vertex_uv0()", "uv2", "avel_vertex_uv2()", "normal", "avel_vertex_normal()", "entity", "avel_vertex_entity()", "midTex", "avel_vertex_mid_tex()", "midBlock", "avel_vertex_mid_block()", "id", "gl_VertexID", "instance", "gl_InstanceID");
    private static final Map<String, String> FRAGMENT_MEMBERS = Map.of("coord", "gl_FragCoord", "depth", "gl_FragDepth", "front", "gl_FrontFacing", "alphaTested", "avel_isAlphaTested");
    private static final Map<String, String> COMPUTE_MEMBERS = Map.of("id", "gl_GlobalInvocationID", "local", "gl_LocalInvocationID", "group", "gl_WorkGroupID", "index", "gl_LocalInvocationIndex", "groups", "gl_NumWorkGroups");
    private static final Map<String, String> TESS_CONTROL_MEMBERS = Map.of("invocation", "gl_InvocationID", "vertices", "gl_PatchVerticesIn", "primitive", "gl_PrimitiveID", "outer", "gl_TessLevelOuter", "inner", "gl_TessLevelInner");
    private static final Map<String, String> TESS_EVALUATION_MEMBERS = Map.of("coord", "gl_TessCoord", "vertices", "gl_PatchVerticesIn", "primitive", "gl_PrimitiveID", "outer", "gl_TessLevelOuter", "inner", "gl_TessLevelInner");
    private static final Map<String, String> GEOMETRY_MEMBERS = Map.of("primitive", "gl_PrimitiveIDIn", "invocation", "gl_InvocationID");
    private static final Map<String, String> MENU_MEMBERS = Map.of("time", "float menuTime", "resolution", "vec2 menuResolution", "mouse", "vec2 menuMouse", "accent", "vec4 menuAccent");
    private static final String MENU_OPTION_PREFIX = "menuOption_";
    private static final String MENU_HOVER_PREFIX = "menuHover_";
    private static final String LIBRARY_PREFIX = "avel_";
    /**
     * Bool options and dimensions read in code become {@code true} or {@code false} under this prefix; their own macro
     * stays defined or not, for {@code #ifdef}.
     */
    private static final String FLAG_PREFIX = "avsl_flag_";
    private static final String LIBRARY_FOLDER = "/avel/";

    /** MENU is the fragment shader of a menu layer. */
    enum Stage {
        VERTEX("vsh"), TESS_CONTROL("tcs"), TESS_EVALUATION("tes"), GEOMETRY("gsh"), FRAGMENT("fsh"), COMPUTE("csh"), MENU("fsh");

        private final String extension;

        Stage(String extension) {
            this.extension = extension;
        }

        /** Stages that see every vertex of a patch or primitive, so their inputs are arrays. */
        boolean isPerPrimitive() {
            return this == TESS_CONTROL || this == TESS_EVALUATION || this == GEOMETRY;
        }

        boolean hasOutputs() {
            return this == VERTEX || isPerPrimitive();
        }
    }

    private final AvslCompiler.Names names;
    private final Pass pass;
    private final Set<String> unreadTargets;
    private final List<String> problems;
    final Set<String> reads = new LinkedHashSet<>();
    final Set<String> writes = new LinkedHashSet<>();
    private final Set<String> buffersWritten = new LinkedHashSet<>();
    private final Set<String> buffersUsed = new LinkedHashSet<>();
    /** Outputs of the last stage compiled, which the next stage reads. */
    private List<String> previousOutputs = List.of();
    /** Dimensions the stages test, in code or in {@code #if} lines; the pass then gets a copy per dimension. */
    final Set<String> testedDimensions = new LinkedHashSet<>();

    /** Writes to {@code unreadTargets} go to plain globals the driver drops, and they leave {@link #writes}. */
    AvslPassCompiler(AvslCompiler.Names names, Pass pass, Set<String> unreadTargets, List<String> problems) {
        this.names = names;
        this.pass = pass;
        this.unreadTargets = unreadTargets;
        this.problems = problems;
    }

    /** Generated stage sources by file extension. */
    Map<String, String> compile() {
        Map<String, String> files = new LinkedHashMap<>();
        if (this.pass.isMenuLayer()) {
            addStage(files, Stage.MENU, this.pass.fragment());
        } else if (this.pass.compute() != null) {
            addStage(files, Stage.COMPUTE, this.pass.compute());
        } else {
            addStage(files, Stage.VERTEX, this.pass.vertex());
            addStage(files, Stage.TESS_CONTROL, this.pass.tessControl());
            addStage(files, Stage.TESS_EVALUATION, this.pass.tessEvaluation());
            addStage(files, Stage.GEOMETRY, this.pass.geometry());
            addStage(files, Stage.FRAGMENT, this.pass.fragment());
        }
        for (String buffer : this.buffersUsed) {
            if (!this.buffersWritten.contains(buffer)) this.reads.add(buffer);
        }
        this.writes.removeAll(this.unreadTargets);
        this.writes.addAll(this.buffersWritten);
        return files;
    }

    private void addStage(Map<String, String> files, Stage stage, Body body) {
        if (body != null) files.put(stage.extension, stageSource(stage, body));
    }

    private String stageSource(Stage stage, Body body) {
        StageWriter writer = new StageWriter(stage, body);
        String main = writer.rewrite(body.tokens(), true);
        StringBuilder source = new StringBuilder(stage == Stage.MENU ? "#version 410 core\n" : "#version 450 core\n");
        for (String directive : this.names.module().directives) {
            source.append(directive).append('\n');
            noteDimensions(directive);
        }
        for (String flag : writer.flags) {
            String value = FLAG_PREFIX + flag;
            source.append("#ifdef ").append(flag).append("\n#define ").append(value).append(" true\n#else\n#define ").append(value).append(" false\n#endif\n");
        }
        for (String sampler : writer.samplers) {
            boolean isShadow = this.names.isHardwareShadow() && SHADOW_SAMPLERS.contains(sampler);
            source.append("uniform ").append(isShadow ? "sampler2DShadow " : "sampler2D ").append(sampler).append(";\n");
        }
        if (stage != Stage.COMPUTE && stage != Stage.MENU) {
            for (String input : this.previousOutputs) source.append("in ").append(stage.isPerPrimitive() ? perVertex(input) : input).append(";\n");
            for (String output : writer.outputs) source.append("out ").append(output).append(";\n");
            this.previousOutputs = writer.outputs;
        }
        List<String> layout = body.layout();
        if (stage == Stage.TESS_CONTROL) {
            source.append("layout(vertices = ").append(layout.get(0)).append(") out;\n");
        } else if (stage == Stage.TESS_EVALUATION) {
            source.append("layout(").append(String.join(", ", layout)).append(") in;\n");
        } else if (stage == Stage.GEOMETRY) {
            source.append("layout(").append(layout.get(0)).append(") in;\nlayout(").append(layout.get(1)).append(", max_vertices = ").append(layout.get(2)).append(") out;\n");
        } else if (stage == Stage.FRAGMENT) {
            if (writer.usesScreenUv) source.append("layout(location = 0) in vec2 texcoord;\n");
            int location = 0;
            for (String target : this.writes) {
                if (!this.unreadTargets.contains(target)) source.append("layout(location = ").append(location++).append(") out ");
                source.append(outputType(target)).append(' ').append(OUTPUT_PREFIX).append(target).append(";\n");
            }
            if (writer.writesScreen) source.append("layout(location = 0) out vec4 ").append(SCREEN_OUTPUT).append(";\n");
        } else if (stage == Stage.MENU) {
            for (String uniform : writer.menuUniforms) source.append("uniform ").append(uniform).append(";\n");
            if (writer.usesScreenUv) source.append("layout(location = 0) in vec2 texcoord;\n");
            if (writer.writesScreen) source.append("layout(location = 0) out vec4 ").append(SCREEN_OUTPUT).append(";\n");
        } else if (stage == Stage.COMPUTE) {
            String[] axes = {"x", "y", "z"};
            source.append("layout(");
            for (int i = 0; i < layout.size(); i++) source.append(i == 0 ? "" : ", ").append("local_size_").append(axes[i]).append(" = ").append(layout.get(i));
            source.append(") in;\n");
        }
        for (String raw : this.names.module().rawBlocks) source.append(raw.strip()).append('\n');
        appendDeclarations(source, writer, false);
        for (AvslModule.Buffer buffer : this.names.module().buffers) {
            String members = writer.buffers.get(buffer.name());
            if (members != null) source.append("buffer ").append(buffer.name()).append(' ').append(members.strip()).append(";\n");
        }
        appendDeclarations(source, writer, true);
        Location mainStart = body.tokens().isEmpty() ? body.location() : new Location(body.location().file(), body.tokens().get(0).line());
        return source.append(AvslSourceLines.origin(mainStart)).append("void main() {").append(main.stripTrailing()).append("\n}\n").toString();
    }

    /** Constants and structs go before buffers so member arrays can be sized by them; functions go after. */
    private void appendDeclarations(StringBuilder source, StageWriter writer, boolean isFunction) {
        for (Declaration declaration : this.names.module().declarations) {
            String text = writer.declarations.get(declaration);
            if (text != null && declaration.isFunction() == isFunction) {
                source.append(declaration.guard().wrap(AvslSourceLines.origin(declaration.location()) + text.strip() + "\n" + AvslSourceLines.end().strip())).append('\n');
            }
        }
    }

    /** Per-vertex arrays stay as declared; patch values aren't per vertex. */
    private static String perVertex(String declaration) {
        boolean isPatch = AvslTokens.tokenize(declaration).stream().anyMatch(token -> token.isWord("patch"));
        return isPatch || declaration.endsWith("]") ? declaration : declaration + "[]";
    }

    private String outputType(String target) {
        String format = this.names.targets().get(target).format();
        if (format.endsWith("UI")) return "uvec4";
        if (format.endsWith("I")) return "ivec4";
        return "vec4";
    }

    private void noteDimensions(String directive) {
        for (Token token : AvslTokens.tokenize(directive.replace('#', ' '))) {
            if (token.isIdentifier() && this.names.isDimension(token.text())) this.testedDimensions.add(token.text());
        }
    }

    private void problem(Location location, int line, String message) {
        this.problems.add(location.file() + ":" + line + ": " + message);
    }

    private final class StageWriter {
        private final Stage stage;
        private final Body main;
        private final List<String> outputs = new ArrayList<>();
        private final Set<String> flags = new LinkedHashSet<>();
        private final Set<String> menuUniforms = new LinkedHashSet<>();
        private final Set<String> samplers = new LinkedHashSet<>();
        private final Map<String, String> buffers = new HashMap<>();
        private final Map<Declaration, String> declarations = new HashMap<>();
        private boolean usesScreenUv;
        private boolean writesScreen;
        private Location location;

        StageWriter(Stage stage, Body main) {
            this.stage = stage;
            this.main = main;
        }

        String rewrite(List<Token> tokens, boolean isMain) {
            Location previous = this.location;
            if (isMain) this.location = this.main.location();
            StringBuilder out = new StringBuilder();
            int depth = 0;
            for (int i = 0; i < tokens.size(); i++) {
                Token token = tokens.get(i);
                if (token.kind() == AvelGlslLexer.Kind.PREPROCESSOR) {
                    if (this.stage == Stage.MENU) checkMenuCondition(token);
                    else noteDimensions(token.text());
                }
                if (token.is("{")) depth++;
                if (token.is("}")) depth--;
                if (!token.isIdentifier() || isMember(tokens, i)) {
                    out.append(token.text());
                    continue;
                }
                String word = token.text();
                int member = memberAfter(tokens, i);
                if (member >= 0 && isBuiltInObject(word)) {
                    out.append(builtInMember(word, tokens.get(member), tokens, member, isMain));
                    i = member;
                } else if (isMain && (depth == 0 || this.stage.isPerPrimitive()) && this.stage.hasOutputs() && word.equals("out") && isStatementStart(tokens, i)) {
                    i = output(tokens, i, out);
                } else if (isMain && word.equals("position") && this.stage.isPerPrimitive() && isIndexed(tokens, i)) {
                    i = vertexPosition(tokens, i, out);
                } else {
                    out.append(reference(word, token, tokens, i, isMain));
                }
            }
            this.location = previous;
            return out.toString();
        }

        private String reference(String word, Token token, List<Token> tokens, int index, boolean isMain) {
            AvslCompiler.Names names = AvslPassCompiler.this.names;
            boolean writesPosition = this.stage == Stage.VERTEX || this.stage == Stage.TESS_EVALUATION || this.stage == Stage.GEOMETRY;
            if (isMain && writesPosition && word.equals("position")) return "gl_Position";
            if (this.stage == Stage.MENU) {
                String menuWord = menuReference(word, token);
                if (menuWord != null) return menuWord;
                return declared(word);
            }
            if (names.targets().containsKey(word)) return target(word, token, tokens, index, isMain);
            if (names.images().contains(word)) {
                int open = AvslTokens.previousSignificant(tokens, index);
                boolean isAccessed = open >= 1 && tokens.get(open).is("(") && IMAGE_ACCESS.contains(tokens.get(AvslTokens.previousSignificant(tokens, open)).text());
                if (isAccessed && this.stage == Stage.COMPUTE) AvslPassCompiler.this.writes.add(word);
                else if (isAccessed) problem(this.location, token.line(), "image " + word + " is written by compute passes; sample it with texture() here");
                else AvslPassCompiler.this.reads.add(word);
                return word;
            }
            if (names.textures().contains(word)) {
                AvslPassCompiler.this.reads.add(word);
                return word;
            }
            String buffer = names.bufferMembers().get(word);
            if (buffer != null) {
                if (!this.buffers.containsKey(buffer)) {
                    this.buffers.put(buffer, "");
                    for (AvslModule.Buffer declared : names.module().buffers) {
                        if (declared.name().equals(buffer)) this.buffers.put(buffer, rewrite(declared.members(), false));
                    }
                }
                AvslPassCompiler.this.buffersUsed.add(buffer);
                if (isAssigned(tokens, index) || isAtomicTarget(tokens, index)) AvslPassCompiler.this.buffersWritten.add(buffer);
                return word;
            }
            if (BUILT_IN_SAMPLERS.contains(word)) {
                this.samplers.add(word);
                return word;
            }
            if (names.isDimension(word)) AvslPassCompiler.this.testedDimensions.add(word);
            if (names.isDimension(word) || names.options().get(word) == AvslModule.OptionType.BOOL) {
                this.flags.add(word);
                return FLAG_PREFIX + word;
            }
            return declared(word);
        }

        private void checkMenuCondition(Token directive) {
            for (Token token : AvslTokens.tokenize(directive.text().strip().substring(1))) {
                if (token.isIdentifier() && AvslPassCompiler.this.names.options().containsKey(token.text())) {
                    problem(this.location, directive.line(), "menu layers follow live option values, so test " + token.text() + " with if (" + token.text() + "), not #if");
                }
                if (token.isIdentifier() && AvslPassCompiler.this.names.isDimension(token.text())) {
                    problem(this.location, directive.line(), "menu layers are drawn outside any world, so they can't test dimension " + token.text());
                }
            }
        }

        /** Options read their live menu value; resources of the world passes don't exist in the menu. */
        private String menuReference(String word, Token token) {
            AvslCompiler.Names names = AvslPassCompiler.this.names;
            AvslModule.OptionType option = names.options().get(word);
            if (option != null) {
                String uniform = MENU_OPTION_PREFIX + word;
                this.menuUniforms.add("float " + uniform);
                return switch (option) {
                    case BOOL -> "(" + uniform + " > 0.5)";
                    case INT -> "int(" + uniform + ")";
                    case FLOAT -> uniform;
                };
            }
            if (names.isDimension(word)) problem(this.location, token.line(), "menu layers are drawn outside any world, so they can't test dimension " + word);
            boolean isResource = names.targets().containsKey(word) || names.images().contains(word) || names.textures().contains(word) || names.bufferMembers().containsKey(word) || BUILT_IN_SAMPLERS.contains(word);
            if (isResource) problem(this.location, token.line(), word + " belongs to the world passes and is not available in menu layers");
            return isResource ? word : null;
        }

        private String declared(String word) {
            List<Declaration> declared = AvslPassCompiler.this.names.declarations().get(word);
            if (declared != null) {
                for (Declaration declaration : declared) {
                    if (this.declarations.containsKey(declaration)) continue;
                    this.declarations.put(declaration, "");
                    Location previous = this.location;
                    this.location = declaration.location();
                    this.declarations.put(declaration, rewriteDeclaration(declaration));
                    this.location = previous;
                }
            }
            return word;
        }

        private String rewriteDeclaration(Declaration declaration) {
            return rewrite(declaration.tokens(), false);
        }

        private String target(String word, Token token, List<Token> tokens, int index, boolean isMain) {
            if (!isAssigned(tokens, index)) {
                AvslPassCompiler.this.reads.add(word);
                return word;
            }
            Pass pass = AvslPassCompiler.this.pass;
            if (!isMain) {
                problem(this.location, token.line(), "target " + word + " can only be written in a fragment block, not in a function");
            } else if (this.stage != Stage.FRAGMENT) {
                problem(this.location, token.line(), "target " + word + " can only be written in a fragment block");
            } else if (pass.isFinal()) {
                problem(this.location, token.line(), "the final pass can't write targets");
            } else if (AvslPassCompiler.this.names.targets().get(word).isShadow() != writesShadowTargets(pass)) {
                String writer = writesShadowTargets(pass) ? "the " + pass.type() + " pass writes shadow targets" : "only shadow and shadowcomp passes write shadow targets";
                problem(this.location, token.line(), "can't write " + word + " here: " + writer);
            } else {
                AvslPassCompiler.this.writes.add(word);
            }
            return OUTPUT_PREFIX + word;
        }

        private String builtInMember(String object, Token member, List<Token> tokens, int memberIndex, boolean isMain) {
            String name = member.text();
            String mapped = switch (object) {
                case "vertex" -> this.stage == Stage.VERTEX ? VERTEX_MEMBERS.get(name) : null;
                case "fragment" -> this.stage == Stage.FRAGMENT ? FRAGMENT_MEMBERS.get(name) : null;
                case "compute" -> this.stage == Stage.COMPUTE ? COMPUTE_MEMBERS.get(name) : null;
                case "geometry" -> this.stage == Stage.GEOMETRY ? GEOMETRY_MEMBERS.get(name) : null;
                case "tess" -> this.stage == Stage.TESS_CONTROL ? TESS_CONTROL_MEMBERS.get(name) : this.stage == Stage.TESS_EVALUATION ? TESS_EVALUATION_MEMBERS.get(name) : null;
                case "menu" -> menuMember(MENU_MEMBERS.get(name));
                case "hover" -> AvslPassCompiler.this.names.options().containsKey(name) ? menuMember("float " + MENU_HOVER_PREFIX + name) : null;
                case "avel" -> library(name);
                default -> screenMember(name, tokens, memberIndex, isMain);
            };
            if (mapped == null) {
                Pass pass = AvslPassCompiler.this.pass;
                String owner = pass.isMenuLayer() ? "layer " + pass.name().substring("menu/".length()) : "a " + blockName() + " block of pass " + pass.name();
                problem(this.location, member.line(), object.equals("avel") ? "avel." + name + " is not in the Avel library" : object + "." + name + " is not available in " + owner);
                return object + "." + name;
            }
            return mapped;
        }

        private String screenMember(String name, List<Token> tokens, int memberIndex, boolean isMain) {
            Pass pass = AvslPassCompiler.this.pass;
            boolean isScreenFragment = this.stage == Stage.MENU || this.stage == Stage.FRAGMENT && !pass.isGeometry() && !pass.isShadow() && pass.vertex() == null;
            if (name.equals("uv") && isScreenFragment) {
                this.usesScreenUv = true;
                return "texcoord";
            }
            boolean isScreenOutput = this.stage == Stage.MENU || pass.isFinal() && this.stage == Stage.FRAGMENT;
            if (name.equals("color") && isScreenOutput && isMain && isAssigned(tokens, memberIndex)) {
                this.writesScreen = true;
                return SCREEN_OUTPUT;
            }
            return null;
        }

        private String library(String name) {
            String function = LIBRARY_PREFIX + name;
            List<Declaration> declared = AvslPassCompiler.this.names.declarations().get(function);
            if (declared == null || !declared.get(0).location().file().startsWith(LIBRARY_FOLDER)) return null;
            return declared(function);
        }

        private String blockName() {
            return switch (this.stage) {
                case TESS_CONTROL -> "tessControl";
                case TESS_EVALUATION -> "tessEvaluation";
                default -> this.stage.name().toLowerCase();
            };
        }

        /** {@code position[i]} reads the position of vertex {@code i}; a tessControl block writes its own with it too. */
        private int vertexPosition(List<Token> tokens, int start, StringBuilder out) {
            int open = AvslTokens.skipTrivia(tokens, start + 1);
            int close = AvslTokens.matchingClose(tokens, open);
            boolean isOutput = this.stage == Stage.TESS_CONTROL && isAssigned(tokens, start);
            out.append(isOutput ? "gl_out[" : "gl_in[").append(rewrite(tokens.subList(open + 1, close), true)).append("].gl_Position");
            return close;
        }

        private int output(List<Token> tokens, int start, StringBuilder out) {
            int end = start + 1;
            int nameIndex = -1;
            while (end < tokens.size() && !tokens.get(end).is("=") && !tokens.get(end).is(";")) {
                if (tokens.get(end).isIdentifier()) nameIndex = end;
                end++;
            }
            if (nameIndex < 0 || end == tokens.size()) {
                problem(this.location, tokens.get(start).line(), "out needs a type and a name, like out vec2 uv = ...;");
                return end;
            }
            String name = tokens.get(nameIndex).text();
            for (String input : AvslPassCompiler.this.previousOutputs) {
                if (declaredName(input).equals(name)) problem(this.location, tokens.get(nameIndex).line(), "out " + name + " has the name of an input of this block; give it its own name and read the input as " + name + "[i]");
            }
            int declarationEnd = AvslTokens.previousSignificant(tokens, end) + 1;
            this.outputs.add(AvslTokens.text(tokens, AvslTokens.skipTrivia(tokens, start + 1), declarationEnd).strip());
            if (tokens.get(end).is(";")) return end;
            out.append(tokens.get(nameIndex).text()).append(' ');
            return end - 1;
        }

        /** {@code uniform} is the declaration, like {@code float menuTime}; returns its name. */
        private String menuMember(String uniform) {
            if (uniform == null) return null;
            this.menuUniforms.add(uniform);
            return uniform.substring(uniform.indexOf(' ') + 1);
        }

        private boolean isBuiltInObject(String word) {
            boolean isMenuObject = this.stage == Stage.MENU && (word.equals("menu") || word.equals("hover"));
            return isMenuObject || word.equals("geometry") || word.equals("tess") || word.equals("vertex") || word.equals("fragment") || word.equals("compute") || word.equals("screen") || word.equals("avel");
        }
    }

    private static boolean writesShadowTargets(Pass pass) {
        return pass.isShadow() || pass.type().equals("shadowcomp");
    }

    private static String declaredName(String declaration) {
        String name = null;
        for (Token token : AvslTokens.tokenize(declaration)) {
            if (token.is("[")) break;
            if (token.isIdentifier()) name = token.text();
        }
        return name;
    }

    private static boolean isIndexed(List<Token> tokens, int index) {
        int next = AvslTokens.skipTrivia(tokens, index + 1);
        return next < tokens.size() && tokens.get(next).is("[");
    }

    private static boolean isMember(List<Token> tokens, int index) {
        int previous = AvslTokens.previousSignificant(tokens, index);
        return previous >= 0 && tokens.get(previous).is(".");
    }

    private static int memberAfter(List<Token> tokens, int index) {
        int dot = AvslTokens.skipTrivia(tokens, index + 1);
        if (dot >= tokens.size() || !tokens.get(dot).is(".")) return -1;
        int member = AvslTokens.skipTrivia(tokens, dot + 1);
        return member < tokens.size() && tokens.get(member).isIdentifier() ? member : -1;
    }

    private static boolean isStatementStart(List<Token> tokens, int index) {
        int previous = AvslTokens.previousSignificant(tokens, index);
        return previous < 0 || tokens.get(previous).kind() == AvelGlslLexer.Kind.PREPROCESSOR || STATEMENT_STARTS.contains(tokens.get(previous).text());
    }

    /** True when the identifier at {@code index}, with any swizzle or index after it, is assigned or incremented. */
    private static boolean isAssigned(List<Token> tokens, int index) {
        int previous = AvslTokens.previousSignificant(tokens, index);
        if (previous >= 0 && (tokens.get(previous).is("++") || tokens.get(previous).is("--"))) return true;
        int next = AvslTokens.skipTrivia(tokens, index + 1);
        while (next < tokens.size()) {
            Token token = tokens.get(next);
            if (token.is(".")) {
                next = AvslTokens.skipTrivia(tokens, AvslTokens.skipTrivia(tokens, next + 1) + 1);
            } else if (token.is("[")) {
                next = AvslTokens.skipTrivia(tokens, AvslTokens.matchingClose(tokens, next) + 1);
            } else {
                return ASSIGNMENTS.contains(token.text());
            }
        }
        return false;
    }

    private static boolean isAtomicTarget(List<Token> tokens, int index) {
        int open = AvslTokens.previousSignificant(tokens, index);
        if (open < 1 || !tokens.get(open).is("(")) return false;
        int function = AvslTokens.previousSignificant(tokens, open);
        return function >= 0 && tokens.get(function).text().startsWith("atomic");
    }
}
