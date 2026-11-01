package dev.elifian.avel.common.avsl.convert;

import dev.elifian.avel.common.avsl.parse.AvslTokens;
import dev.elifian.avel.common.avsl.parse.AvslTokens.Token;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslLexer;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslTypes;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class AvslClassicStage {
    record Declaration(String name, String key, String text, String guard, String file) {
    }

    record Varying(String name, String qualifiedType, String array, String guard) {
    }

    record Output(int location, String name, String type) {
    }

    record Pack(Set<String> constantOptions, Set<String> customUniforms, boolean isShadowHardwareFiltered, Set<String> volumeTextures, Map<String, String> optionDefaults) {
    }

    private record Statement(int from, int to) {
    }

    private record GuardFrame(String excluded, String condition) {
    }

    private record Declarator(String name, String array, int initFrom, int initTo) {
    }

    private record Attribute(String expression, String type) {
    }

    private static final Set<String> QUALIFIERS = Set.of("uniform", "in", "out", "varying", "attribute", "const", "flat", "smooth", "noperspective", "centroid", "invariant", "highp", "mediump", "lowp", "precise", "patch", "sample", "coherent", "volatile", "restrict", "readonly", "writeonly");
    private static final Set<String> INTERPOLATION = Set.of("flat", "smooth", "noperspective", "centroid");
    private static final Set<String> AVSL_OBJECTS = Set.of("position", "vertex", "fragment", "screen", "compute", "tess", "geometry", "avel", "menu", "hover");
    private static final Pattern LOCATION = Pattern.compile("location\\s*=\\s*(\\d+)");
    private static final Pattern COLOR_BUFFER = Pattern.compile("colortex(\\d+)");
    private static final Pattern SHADOW_COLOR = Pattern.compile("shadowcolor(\\d*)");
    private static final Pattern WORD = Pattern.compile("\\b\\w+\\b");
    private static final Set<String> BUILT_IN_SAMPLERS = Set.of("lightmap", "normals", "specular", "noisetex", "depthtex0", "depthtex1", "depthtex2", "shadowtex0", "shadowtex1", "shadowtex0HW", "shadowtex1HW", "gtexture");
    private static final Set<String> DRAW_MATRICES = Set.of("modelViewMatrix", "projectionMatrix", "normalMatrix", "textureMatrix");
    private static final Set<String> FLOAT_BUILT_INS = Set.of("clamp", "min", "max", "mix", "step", "smoothstep", "mod", "pow", "atan");
    private static final String ALWAYS = "1";
    private static final String LIGHTMAP_MATRIX = "mat4(vec4(0.00390625, 0.0, 0.0, 0.0), vec4(0.0, 0.00390625, 0.0, 0.0), vec4(0.0, 0.0, 0.00390625, 0.0), vec4(0.03125, 0.03125, 0.03125, 1.0))";
    private static final String RAW_LIGHTMAP = "vec4(vertex.uv2 * 256.0 - 8.0, 0.0, 1.0)";
    private static final Map<String, String> TEXTURE_FUNCTIONS = Map.ofEntries(Map.entry("texture2D", "texture"), Map.entry("texture3D", "texture"), Map.entry("textureCube", "texture"), Map.entry("texture2DLod", "textureLod"), Map.entry("texture3DLod", "textureLod"), Map.entry("textureCubeLod", "textureLod"), Map.entry("texture2DProj", "textureProj"), Map.entry("texture2DGrad", "textureGrad"), Map.entry("texture2DGradARB", "textureGrad"), Map.entry("texture2DLodEXT", "textureLod"), Map.entry("shadow2D", "shadow2DCompat"), Map.entry("shadow2DLod", "shadow2DLodCompat")); private static final Map<String, String> MATRICES = Map.of(
            "gl_ModelViewMatrix", "modelViewMatrix", "gl_ProjectionMatrix", "projectionMatrix", "gl_NormalMatrix", "mat3(normalMatrix)", "gl_ModelViewProjectionMatrix", "(projectionMatrix * modelViewMatrix)", "gl_ModelViewMatrixInverse", "inverse(modelViewMatrix)", "gl_ProjectionMatrixInverse", "inverse(projectionMatrix)"); private static final Map<String, String> VERTEX_NAMES = Map.of(
            "gl_Vertex", "vertex.position", "gl_Color", "vertex.color", "gl_Normal", "vertex.normal", "gl_MultiTexCoord0", "vec4(vertex.uv0, 0.0, 1.0)", "gl_MultiTexCoord1", RAW_LIGHTMAP, "gl_MultiTexCoord2", RAW_LIGHTMAP, "gl_VertexID", "vertex.id", "gl_InstanceID", "vertex.instance", "dhMaterialId", "vertex.dhMaterial"); private static final Map<String, String> FRAGMENT_NAMES = Map.of(
            "gl_FragCoord", "fragment.coord", "gl_FragDepth", "fragment.depth", "gl_FrontFacing", "fragment.front");
    private static final Map<String, Attribute> ATTRIBUTES = Map.of("vaPosition", new Attribute("vertex.position.xyz", "vec3"), "vaColor", new Attribute("vertex.color", "vec4"), "vaUV0", new Attribute("vertex.uv0", "vec2"), "vaUV2", new Attribute("ivec2(vertex.uv2 * 256.0 - 8.0)", "ivec2"), "vaNormal", new Attribute("vertex.normal", "vec3"), "mc_Entity", new Attribute("vec4(vec2(vertex.entity), 0.0, 0.0)", "vec4"), "mc_midTexCoord", new Attribute("vec4(vertex.midTex, 0.0, 1.0)", "vec4"), "at_midBlock", new Attribute("vertex.midBlock", "vec4")); private static final Map<String, Attribute> MISSING_ATTRIBUTES = Map.of(
            "at_tangent", new Attribute("vec4(1.0, 0.0, 0.0, 1.0)", "vec4"), "vaUV1", new Attribute("ivec2(0)", "ivec2"), "at_velocity", new Attribute("vec3(0.0)", "vec3")); 
    final List<Declaration> declarations = new ArrayList<>();
    final List<Varying> varyings = new ArrayList<>();
    final Map<Integer, Output> outputs = new LinkedHashMap<>();
    final Set<Integer> colorTargets = new TreeSet<>();
    final Set<Integer> shadowTargets = new TreeSet<>();
    final Set<String> rawUniforms = new LinkedHashSet<>();
    final Map<String, String> unknownUniforms = new LinkedHashMap<>();
    final Map<String, String> constants = new HashMap<>();

    private final List<Token> tokens;
    private final boolean isVertex;
    private final String mainName;
    private final String where;
    private final Pack pack;
    private final Map<String, String> textures;
    private final List<String> notes;
    private final Map<String, String> samplers = new HashMap<>();
    private final StringBuilder globalInitializers = new StringBuilder();
    private final Map<String, String> replacedNames = new HashMap<>();
    private final Set<String> legacyNames = new LinkedHashSet<>();
    private final List<GuardFrame> guardFrames = new ArrayList<>();
    private final Set<String> intNames;
    private int nextOutputLocation;
    private String sourceFile;

    AvslClassicStage(String text, boolean isVertex, String mainName, String where, Pack pack, Map<String, String> textures, List<String> notes) {
        this.tokens = AvslTokens.tokenize(text);
        this.intNames = intNames();
        this.isVertex = isVertex;
        this.mainName = mainName;
        this.where = where;
        this.pack = pack;
        this.textures = textures;
        this.notes = notes;
        List<Statement> statements = statements();
        for (Statement statement : statements) collectSampler(statement.from(), statement.to());
        for (Statement statement : statements) statement(statement.from(), statement.to());
        initializeGlobalsInMain();
        declareLegacyNames();
    }

    void renameVaryings(Map<String, String> renames) {
        this.varyings.replaceAll(varying -> new Varying(renames.getOrDefault(varying.name(), varying.name()), varying.qualifiedType(), varying.array(), varying.guard()));
        this.outputs.replaceAll((location, output) -> new Output(location, renames.getOrDefault(output.name(), output.name()), output.type()));
    }

    private List<Statement> statements() {
        List<Statement> statements = new ArrayList<>();
        int index = 0;
        while (index < this.tokens.size() - 1) {
            Token token = this.tokens.get(index);
            if (token.isTrivia()) {
                index++;
                continue;
            }
            int end = token.kind() == AvelGlslLexer.Kind.PREPROCESSOR ? index + 1 : statementEnd(index);
            statements.add(new Statement(index, end));
            index = end;
        }
        return statements;
    }

    private int statementEnd(int from) {
        int index = from;
        while (index < this.tokens.size() - 1) {
            Token token = this.tokens.get(index);
            if (token.is("(") || token.is("[")) {
                index = AvslTokens.matchingClose(this.tokens, index) + 1;
            } else if (token.is("{")) {
                int close = AvslTokens.matchingClose(this.tokens, index);
                int before = AvslTokens.previousSignificant(this.tokens, index);
                if (before >= 0 && this.tokens.get(before).is(")")) return close + 1;
                index = close + 1;
            } else if (token.is(";")) {
                return index + 1;
            } else {
                index++;
            }
        }
        return index;
    }

    private void collectSampler(int from, int to) {
        int typeIndex = afterQualifiers(from, to);
        if (typeIndex < 0 || !hasQualifier(from, typeIndex, "uniform")) return;
        String type = this.tokens.get(typeIndex).text();
        if (!AvelGlslTypes.isOpaque(type)) return;
        boolean comparesDepth = type.equals("sampler2DShadow") && this.pack.isShadowHardwareFiltered();
        boolean isVolumeSampler = type.endsWith("sampler3D");
        for (Declarator declarator : declarators(typeIndex, to)) {
            String name = declarator.name();
            String classicName = this.pack.optionDefaults().getOrDefault(name, name);
            String texture = packTexture(classicName);
            boolean isTextureRead = texture != null && this.pack.volumeTextures().contains(texture) == isVolumeSampler;
            String renamed = isTextureRead ? texture : samplerName(classicName);
            if (renamed != null && comparesDepth && renamed.startsWith("shadowtex") && !renamed.endsWith("HW")) {
                renamed += "HW";
            }
            if (renamed != null) this.samplers.put(name, renamed);
        }
    }

    private String samplerName(String name) {
        Matcher color = COLOR_BUFFER.matcher(name);
        if (color.matches()) return colorTarget(Integer.parseInt(color.group(1)));
        int legacy = AvslClassicProperties.LEGACY_BUFFERS.indexOf(name);
        if (legacy >= 0) return colorTarget(legacy);
        Matcher shadowColor = SHADOW_COLOR.matcher(name);
        if (shadowColor.matches()) {
            int index = shadowColor.group(1).isEmpty() ? 0 : Integer.parseInt(shadowColor.group(1));
            this.shadowTargets.add(index);
            return "scolor" + index;
        }
        return switch (name) {
            case "texture", "tex" -> "gtexture";
            case "gdepthtex" -> "depthtex0";
            case "watershadow" -> "shadowtex0";
            case "shadow" -> hasSampler("watershadow") ? "shadowtex1" : "shadowtex0";
            default -> BUILT_IN_SAMPLERS.contains(name) ? name : null;
        };
    }

    private String packTexture(String name) {
        if (this.textures.containsKey(name)) return this.textures.get(name);
        List<String> legacyBuffers = AvslClassicProperties.LEGACY_BUFFERS;
        Matcher color = COLOR_BUFFER.matcher(name);
        int index = color.matches() ? Integer.parseInt(color.group(1)) : legacyBuffers.indexOf(name);
        if (index < 0) return null;
        if (!color.matches()) return this.textures.get("colortex" + index);
        return index < legacyBuffers.size() ? this.textures.get(legacyBuffers.get(index)) : null;
    }

    private boolean hasSampler(String name) {
        for (Token token : this.tokens) {
            if (token.isWord(name)) return true;
        }
        return false;
    }

    private String colorTarget(int index) {
        this.colorTargets.add(index);
        return "ctex" + index;
    }

    private void statement(int from, int to) {
        Token first = this.tokens.get(from);
        if (first.kind() == AvelGlslLexer.Kind.PREPROCESSOR) {
            directive(first.text().strip());
            return;
        }
        if (first.isWord("precision")) return;
        int typeIndex = afterQualifiers(from, to);
        if (typeIndex < 0) return;
        Token type = this.tokens.get(typeIndex);
        if (type.is(";")) return;
        if (type.isWord("struct")) {
            struct(from, typeIndex, to);
        } else if (isFunction(typeIndex, to)) {
            function(from, typeIndex, to);
        } else if (hasQualifier(from, typeIndex, "uniform")) {
            uniform(from, typeIndex, to);
        } else if (hasQualifier(from, typeIndex, "attribute") || this.isVertex && hasQualifier(from, typeIndex, "in")) {
            attribute(typeIndex, to);
        } else if (hasQualifier(from, typeIndex, "varying") || hasQualifier(from, typeIndex, "in") || this.isVertex && hasQualifier(from, typeIndex, "out")) {
            varying(from, typeIndex, to);
        } else if (hasQualifier(from, typeIndex, "out")) {
            output(from, typeIndex, to);
        } else {
            variable(typeIndex, to, hasQualifier(from, typeIndex, "const"));
        }
    }

    private void directive(String line) {
        String[] words = line.substring(1).strip().split("\\s+", 2);
        String argument = words.length > 1 ? words[1].strip() : "";
        switch (words[0]) {
            case "if" -> this.guardFrames.add(new GuardFrame("", argument));
            case "ifdef" -> this.guardFrames.add(new GuardFrame("", "defined(" + argument + ")"));
            case "ifndef" -> this.guardFrames.add(new GuardFrame("", "!defined(" + argument + ")"));
            case "elif" -> nextBranch(argument);
            case "else" -> nextBranch(ALWAYS);
            case "endif" -> {
                if (!this.guardFrames.isEmpty()) this.guardFrames.remove(this.guardFrames.size() - 1);
            }
            case "define" -> {
                String name = argument.split("[^\\w]", 2)[0];
                declare(name, "#define " + name, withSamplersRenamed(line));
            }
            case AvslClassicPreprocessor.SOURCE_MARKER -> this.sourceFile = argument;
            default -> this.notes.add(this.where + ": dropped " + line);
        }
    }

    private void declare(String name, String key, String text) {
        this.declarations.add(new Declaration(name, key, text, guard(), name.equals(this.mainName) ? this.where : this.sourceFile));
    }

    void declareUnknownUniform(String name, String text) {
        this.declarations.add(new Declaration(name, name, text, null, this.sourceFile));
    }

    private void nextBranch(String condition) {
        if (this.guardFrames.isEmpty()) return;
        GuardFrame frame = this.guardFrames.get(this.guardFrames.size() - 1);
        String excluded = frame.excluded().isEmpty() ? "!(" + frame.condition() + ")" : frame.excluded() + " && !(" + frame.condition() + ")";
        this.guardFrames.set(this.guardFrames.size() - 1, new GuardFrame(excluded, condition));
    }

    private String guard() {
        List<String> parts = new ArrayList<>();
        for (GuardFrame frame : this.guardFrames) {
            if (!frame.excluded().isEmpty()) parts.add(frame.excluded());
            if (!frame.condition().equals(ALWAYS)) parts.add("(" + frame.condition() + ")");
        }
        return parts.isEmpty() ? null : String.join(" && ", parts);
    }

    private int afterQualifiers(int from, int to) {
        int index = AvslTokens.skipTrivia(this.tokens, from);
        while (index < to) {
            Token token = this.tokens.get(index);
            if (token.isWord("layout")) {
                int open = AvslTokens.skipTrivia(this.tokens, index + 1);
                index = AvslTokens.skipTrivia(this.tokens, AvslTokens.matchingClose(this.tokens, open) + 1);
            } else if (token.isIdentifier() && QUALIFIERS.contains(token.text())) {
                index = AvslTokens.skipTrivia(this.tokens, index + 1);
            } else {
                return index;
            }
        }
        return -1;
    }

    private boolean hasQualifier(int from, int typeIndex, String qualifier) {
        for (int i = from; i < typeIndex; i++) {
            if (this.tokens.get(i).isWord(qualifier)) return true;
        }
        return false;
    }

    private int location(int from, int typeIndex) {
        Matcher location = LOCATION.matcher(AvslTokens.text(this.tokens, from, typeIndex));
        return location.find() ? Integer.parseInt(location.group(1)) : -1;
    }

    private boolean isFunction(int typeIndex, int to) {
        int afterType = AvslTokens.skipTrivia(this.tokens, typeIndex + 1);
        if (this.tokens.get(afterType).is("[")) afterType = AvslTokens.matchingClose(this.tokens, afterType) + 1;
        for (int i = afterType; i < to; i++) {
            Token token = this.tokens.get(i);
            if (token.is("(")) return true;
            if (token.is("=") || token.is(";") || token.is("[") || token.is(",")) return false;
        }
        return false;
    }

    private List<Declarator> declarators(int typeIndex, int to) {
        List<Declarator> declarators = new ArrayList<>();
        int index = AvslTokens.skipTrivia(this.tokens, typeIndex + 1);
        if (this.tokens.get(index).is("[")) {
            index = AvslTokens.skipTrivia(this.tokens, AvslTokens.matchingClose(this.tokens, index) + 1);
        }
        while (index < to && this.tokens.get(index).isIdentifier()) {
            String name = this.tokens.get(index).text();
            index = AvslTokens.skipTrivia(this.tokens, index + 1);
            String array = "";
            if (this.tokens.get(index).is("[")) {
                int close = AvslTokens.matchingClose(this.tokens, index);
                array = AvslTokens.text(this.tokens, index, close + 1).strip();
                index = AvslTokens.skipTrivia(this.tokens, close + 1);
            }
            int initFrom = -1;
            int initTo = -1;
            if (this.tokens.get(index).is("=")) {
                initFrom = index + 1;
                index = initializerEnd(index, to);
                initTo = index;
            }
            declarators.add(new Declarator(name, array, initFrom, initTo));
            if (index >= to || !this.tokens.get(index).is(",")) break;
            index = AvslTokens.skipTrivia(this.tokens, index + 1);
        }
        return declarators;
    }

    private int initializerEnd(int from, int to) {
        int index = from;
        while (index < to && !this.tokens.get(index).is(",") && !this.tokens.get(index).is(";")) {
            Token token = this.tokens.get(index);
            index = token.is("(") || token.is("[") || token.is("{") ? AvslTokens.matchingClose(this.tokens, index) + 1 : index + 1;
        }
        return index;
    }

    private String typeText(int typeIndex) {
        int after = AvslTokens.skipTrivia(this.tokens, typeIndex + 1);
        String type = this.tokens.get(typeIndex).text();
        if (this.tokens.get(after).is("[")) {
            type += AvslTokens.text(this.tokens, after, AvslTokens.matchingClose(this.tokens, after) + 1).strip();
        }
        return type;
    }

    private void struct(int from, int structIndex, int to) {
        int nameIndex = AvslTokens.skipTrivia(this.tokens, structIndex + 1);
        String name = this.tokens.get(nameIndex).text();
        int close = AvslTokens.matchingClose(this.tokens, AvslTokens.skipTrivia(this.tokens, nameIndex + 1));
        declare(name, name, rewrite(from, close + 1, false).strip() + ";");
        variable(name, declarators(close, to), false);
    }

    private void function(int from, int typeIndex, int to) {
        int open = typeIndex;
        while (!this.tokens.get(open).is("(")) open++;
        int nameIndex = AvslTokens.previousSignificant(this.tokens, open);
        String name = this.tokens.get(nameIndex).text();
        if (name.equals("main")) name = this.mainName;
        String header = AvslTokens.text(this.tokens, AvslTokens.skipTrivia(this.tokens, from), nameIndex).strip();
        String text = header + " " + name + rewrite(nameIndex + 1, to, true);
        String key = name + "(" + parameterTypes(open, AvslTokens.matchingClose(this.tokens, open)) + ")";
        declare(name, key, text.strip());
    }

    private String parameterTypes(int open, int close) {
        List<String> types = new ArrayList<>();
        List<String> words = new ArrayList<>();
        for (int i = open + 1; i <= close; i++) {
            Token token = this.tokens.get(i);
            if (token.is(",") || i == close) {
                if (words.size() > 1) words.remove(words.size() - 1);
                types.add(String.join(" ", words));
                words.clear();
            } else if (!token.isTrivia()) {
                words.add(token.text());
            }
        }
        return String.join(",", types);
    }

    private void uniform(int from, int typeIndex, int to) {
        String type = typeText(typeIndex);
        if (this.tokens.get(AvslTokens.skipTrivia(this.tokens, typeIndex + 1)).is("{")) {
            this.notes.add(this.where + ": uniform block " + type + " has no AvelSL form; left in raw { }");
            this.rawUniforms.add(AvslTokens.text(this.tokens, typeIndex, to).strip());
            return;
        }
        for (Declarator declarator : declarators(typeIndex, to)) {
            String name = declarator.name();
            if (this.samplers.containsKey(name)) continue;
            if (AvelGlslTypes.isOpaque(type)) rawSampler(from, typeIndex, type, declarator);
            else uniform(name, type, declarator.array());
        }
    }

    private void rawSampler(int from, int typeIndex, String type, Declarator declarator) {
        this.notes.add(this.where + ": sampler " + declarator.name() + " is not a target or built-in texture; declare it as an AvelSL texture or image");
        String qualifiers = AvslTokens.text(this.tokens, from, typeIndex).strip().replaceAll("\\s+", " ");
        this.rawUniforms.add(qualifiers + " " + type + " " + declarator.name() + declarator.array() + ";");
    }

    private void uniform(String name, String type, String array) {
        String replacement = uniformReplacement(name, type);
        if (replacement != null) {
            this.replacedNames.put(name, replacement);
            return;
        }
        if (DRAW_MATRICES.contains(name) || this.pack.customUniforms().contains(name)) return;
        String builtIn = AvelGlslTypes.frameMemberType(name);
        if (builtIn == null) {
            this.unknownUniforms.put(name, type + " " + name + array + ";");
        } else if (type.equals("bool") && builtIn.equals("int")) {
            this.replacedNames.put(name, "(" + name + " != 0)");
        } else if (!builtIn.equals(type + array)) {
            this.notes.add(this.where + ": " + name + " is declared as " + type + " but Avel's is " + builtIn);
        }
    }

    private static String uniformReplacement(String name, String type) {
        if (name.equals("chunkOffset")) return "vec3(0.0)";
        if (name.equals("normalMatrix") && type.equals("mat3")) return "mat3(normalMatrix)";
        if (name.equals("modelViewMatrixInverse") || name.equals("projectionMatrixInverse")) {
            return "inverse(" + name.substring(0, name.length() - "Inverse".length()) + ")";
        }
        return null;
    }

    private void attribute(int typeIndex, int to) {
        String type = typeText(typeIndex);
        for (Declarator declarator : declarators(typeIndex, to)) {
            String name = declarator.name();
            Attribute attribute = ATTRIBUTES.get(name);
            if (attribute == null) {
                attribute = MISSING_ATTRIBUTES.getOrDefault(name, new Attribute(type + "(0)", type));
                this.notes.add(this.where + ": attribute " + name + " has no AvelSL vertex member; replaced by " + attribute.expression());
            }
            String converted = AvelGlslTypes.convertAttribute(attribute.type(), type, attribute.expression());
            this.replacedNames.put(name, "(" + (converted == null ? attribute.expression() : converted) + ")");
        }
    }

    private void varying(int from, int typeIndex, int to) {
        String type = typeText(typeIndex);
        StringBuilder qualifiers = new StringBuilder();
        for (int i = from; i < typeIndex; i++) {
            Token token = this.tokens.get(i);
            if (token.isIdentifier() && INTERPOLATION.contains(token.text())) {
                qualifiers.append(token.text()).append(' ');
            }
        }
        for (Declarator declarator : declarators(typeIndex, to)) {
            String name = rename(declarator.name());
            declare(name, name, type + " " + name + declarator.array() + ";");
            this.varyings.add(new Varying(name, qualifiers + type, declarator.array(), guard()));
        }
    }

    private void output(int from, int typeIndex, int to) {
        String type = typeText(typeIndex);
        int location = location(from, typeIndex);
        for (Declarator declarator : declarators(typeIndex, to)) {
            String name = rename(declarator.name());
            int index = location >= 0 ? location : this.nextOutputLocation;
            this.nextOutputLocation = index + 1;
            declare(name, name, type + " " + name + declarator.array() + ";");
            if (!declarator.array().isEmpty()) {
                this.notes.add(this.where + ": output array " + name + " needs its elements copied to targets by hand");
            }
            this.outputs.put(index, new Output(index, name, type));
        }
    }

    private void variable(int typeIndex, int to, boolean isConstant) {
        variable(typeText(typeIndex), declarators(typeIndex, to), isConstant);
    }

    private void variable(String type, List<Declarator> declarators, boolean isConstant) {
        for (Declarator declarator : declarators) {
            String name = declarator.name();
            String initializer = declarator.initFrom() < 0 ? null : onOwnLines(rewrite(declarator.initFrom(), declarator.initTo(), true).strip());
            if (isConstant && initializer != null) {
                this.constants.put(name, initializer);
                boolean isSetting = name.endsWith("Format") && AvslClassicConverter.isPipelineSetting(name);
                if (this.pack.constantOptions().contains(name) || isSetting) continue;
            }
            String renamed = rename(name);
            if (!isConstant && initializer != null && readsVariables(declarator.initFrom(), declarator.initTo())) {
                declare(renamed, renamed, type + " " + renamed + declarator.array() + ";");
                String assignment = "    " + renamed + " = " + initializer + ";\n";
                this.globalInitializers.append(guard() == null ? assignment : "#if " + guard() + "\n" + assignment + "#endif\n");
                continue;
            }
            String text = (isConstant ? "const " : "") + type + " " + renamed + declarator.array() + (initializer == null ? "" : " = " + initializer) + ";";
            declare(renamed, renamed, text);
        }
    }

    private boolean readsVariables(int from, int to) {
        for (int i = from; i < to; i++) {
            Token token = this.tokens.get(i);
            if (!token.isIdentifier() || this.constants.containsKey(token.text()) || AvelGlslTypes.componentCount(token.text()) > 0) {
                continue;
            }
            if (!this.tokens.get(AvslTokens.skipTrivia(this.tokens, i + 1)).is("(")) return true;
        }
        return false;
    }

    private static String onOwnLines(String initializer) {
        String text = initializer.startsWith("#") ? "\n" + initializer : initializer;
        return text.substring(text.lastIndexOf('\n') + 1).strip().startsWith("#") ? text + "\n" : text;
    }

    private void initializeGlobalsInMain() {
        if (this.globalInitializers.isEmpty()) return;
        for (int i = 0; i < this.declarations.size(); i++) {
            Declaration main = this.declarations.get(i);
            if (!main.name().equals(this.mainName)) continue;
            int body = main.text().indexOf('{') + 1;
            String text = main.text().substring(0, body) + "\n" + this.globalInitializers + main.text().substring(body);
            this.declarations.set(i, new Declaration(main.name(), main.key(), text, main.guard(), main.file()));
        }
    }

    private void declareLegacyNames() {
        List<Declaration> helpers = new ArrayList<>();
        for (String name : this.legacyNames) {
            if (name.equals("shadow2DCompat")) {
                helpers.addAll(shadowCompat());
                continue;
            }
            String type = name.equals("glFogFragCoord") ? "float" : "vec4";
            helpers.add(new Declaration(name, name, type + " " + name + ";", null, null));
            if (!name.equals("glPosition") && !name.startsWith("glFragData")) {
                this.varyings.add(new Varying(name, type, "", null));
            }
        }
        this.declarations.addAll(0, helpers);
    }

    private String withSamplersRenamed(String line) {
        return WORD.matcher(line).replaceAll(word -> Matcher.quoteReplacement(this.samplers.getOrDefault(word.group(), word.group())));
    }

    private String rename(String name) {
        return AVSL_OBJECTS.contains(name) ? name + "_" : name;
    }

    private String rewrite(int from, int to, boolean renamesObjects) {
        StringBuilder text = new StringBuilder();
        for (int i = from; i < to; i++) {
            Token token = this.tokens.get(i);
            int previous = AvslTokens.previousSignificant(this.tokens, i);
            boolean isMember = previous >= 0 && this.tokens.get(previous).is(".");
            if (token.kind() == AvelGlslLexer.Kind.NUMBER && !isFloatLiteral(token.text()) && isPassedWithFloats(i, previous)) {
                text.append(Long.decode(token.text().replaceAll("[uU]$", "")) + ".0");
            } else if (!token.isIdentifier() || isMember) {
                text.append(token.text());
            } else {
                i = rewriteName(text, i, previous, renamesObjects);
            }
        }
        return text.toString();
    }

    private int rewriteName(StringBuilder text, int index, int previous, boolean renamesObjects) {
        int next = AvslTokens.skipTrivia(this.tokens, index + 1);
        String name = this.tokens.get(index).text();
        boolean isIndexed = name.equals("gl_FragData") || name.equals("gl_TexCoord") || name.equals("gl_TextureMatrix");
        int close = isIndexed && this.tokens.get(next).is("[") ? literalIndexEnd(name, next) : -1;
        if (close >= 0) {
            text.append(indexed(name, Integer.parseInt(this.tokens.get(AvslTokens.skipTrivia(this.tokens, next + 1)).text())));
            return close;
        }
        if (name.equals("gl_Fog") && this.tokens.get(next).is(".")) {
            int member = AvslTokens.skipTrivia(this.tokens, next + 1);
            text.append(fogMember(this.tokens.get(member).text()));
            return member;
        }
        if (name.equals("ftransform") && this.tokens.get(next).is("(")) {
            text.append("(projectionMatrix * modelViewMatrix * vertex.position)");
            return AvslTokens.matchingClose(this.tokens, next);
        }
        if (TEXTURE_FUNCTIONS.containsKey(name) && this.tokens.get(next).is("(")) {
            String function = TEXTURE_FUNCTIONS.get(name);
            if (function.endsWith("Compat")) legacy("shadow2DCompat");
            text.append(function);
        } else if (name.startsWith("gl_")) {
            text.append(builtIn(name));
        } else if (this.replacedNames.containsKey(name)) {
            text.append(this.replacedNames.get(name));
        } else if (this.samplers.containsKey(name) && !this.tokens.get(next).is("(")) {
            text.append(this.samplers.get(name));
        } else {
            String plain = renamesObjects ? rename(name) : name;
            text.append(this.intNames.contains(name) && isPassedWithFloats(index, previous) ? "float(" + plain + ")" : plain);
        }
        return index;
    }

    private static String fogMember(String field) {
        return switch (field) {
            case "color" -> "vec4(fogColor, 1.0)";
            case "scale" -> "(1.0 / (fogEnd - fogStart))";
            default -> "fog" + Character.toUpperCase(field.charAt(0)) + field.substring(1);
        };
    }

    private Set<String> intNames() {
        Set<String> ints = new HashSet<>();
        Set<String> others = new HashSet<>();
        for (int i = 0; i < this.tokens.size(); i++) {
            Token type = this.tokens.get(i);
            if (!type.isIdentifier() || AvelGlslTypes.componentCount(type.text()) == 0) continue;
            int name = AvslTokens.skipTrivia(this.tokens, i + 1);
            while (name < this.tokens.size() && this.tokens.get(name).isIdentifier()) {
                if (this.tokens.get(AvslTokens.skipTrivia(this.tokens, name + 1)).isIdentifier()) break;
                (type.text().equals("int") ? ints : others).add(this.tokens.get(name).text());
                int end = declaratorEnd(name + 1);
                if (end >= this.tokens.size() || !this.tokens.get(end).is(",")) break;
                name = AvslTokens.skipTrivia(this.tokens, end + 1);
            }
        }
        ints.removeAll(others);
        return ints;
    }

    private int declaratorEnd(int from) {
        int depth = 0;
        for (int i = from; i < this.tokens.size(); i++) {
            Token token = this.tokens.get(i);
            if (token.is("(") || token.is("[") || token.is("{")) {
                depth++;
            } else if (token.is(")") || token.is("]") || token.is("}")) {
                if (depth == 0) return i;
                depth--;
            } else if (depth == 0 && (token.is(",") || token.is(";"))) {
                return i;
            }
        }
        return this.tokens.size();
    }

    private boolean isPassedWithFloats(int index, int previous) {
        int next = AvslTokens.skipTrivia(this.tokens, index + 1);
        if (previous < 0 || !(this.tokens.get(previous).is("(") || this.tokens.get(previous).is(","))) return false;
        if (next >= this.tokens.size() || !(this.tokens.get(next).is(")") || this.tokens.get(next).is(","))) {
            return false;
        }
        int open = enclosingOpen(index);
        int callee = open < 0 ? -1 : AvslTokens.previousSignificant(this.tokens, open);
        if (callee < 0 || !FLOAT_BUILT_INS.contains(this.tokens.get(callee).text())) return false;
        int depth = 0;
        for (int i = open + 1; i < AvslTokens.matchingClose(this.tokens, open); i++) {
            Token token = this.tokens.get(i);
            if (token.is("(") || token.is("[")) {
                depth++;
            } else if (token.is(")") || token.is("]")) {
                depth--;
            } else if (depth == 0 && token.kind() == AvelGlslLexer.Kind.NUMBER && isFloatLiteral(token.text())) {
                return true;
            }
        }
        return false;
    }

    private int enclosingOpen(int index) {
        int depth = 0;
        for (int i = index - 1; i >= 0; i--) {
            Token token = this.tokens.get(i);
            if (token.is(")")) {
                depth++;
            } else if (token.is("(")) {
                if (depth == 0) return i;
                depth--;
            } else if (token.is(";") || token.is("{") || token.is("}")) {
                return -1;
            }
        }
        return -1;
    }

    private static boolean isFloatLiteral(String number) {
        String lower = number.toLowerCase();
        return !lower.startsWith("0x") && (lower.contains(".") || lower.contains("e") || lower.endsWith("f"));
    }

    private int literalIndexEnd(String name, int open) {
        int value = AvslTokens.skipTrivia(this.tokens, open + 1);
        int close = AvslTokens.skipTrivia(this.tokens, value + 1);
        if (this.tokens.get(value).kind() != AvelGlslLexer.Kind.NUMBER || !this.tokens.get(close).is("]")) {
            this.notes.add(this.where + ": " + name + " with a computed index needs rewriting by hand");
            return -1;
        }
        return close;
    }

    private String indexed(String name, int index) {
        return switch (name) {
            case "gl_FragData" -> fragmentOutput(index);
            case "gl_TexCoord" -> legacy("glTexCoord" + index);
            default -> index == 0 ? "textureMatrix" : LIGHTMAP_MATRIX;
        };
    }

    private String builtIn(String name) {
        if (MATRICES.containsKey(name)) return MATRICES.get(name);
        if (name.equals("gl_FogFragCoord")) return legacy("glFogFragCoord");
        if (this.isVertex) {
            if (VERTEX_NAMES.containsKey(name)) return VERTEX_NAMES.get(name);
            if (name.equals("gl_Position")) return legacy("glPosition");
            if (name.equals("gl_FrontColor")) return legacy("glFrontColor");
        } else {
            if (FRAGMENT_NAMES.containsKey(name)) return FRAGMENT_NAMES.get(name);
            if (name.equals("gl_Color")) return legacy("glFrontColor");
            if (name.equals("gl_FragColor")) return fragmentOutput(0);
        }
        this.notes.add(this.where + ": " + name + " has no AvelSL name");
        return name;
    }

    private String fragmentOutput(int index) {
        String name = "glFragData" + index;
        this.outputs.putIfAbsent(index, new Output(index, name, "vec4"));
        return legacy(name);
    }

    private String legacy(String name) {
        this.legacyNames.add(name);
        return name;
    }

    private List<Declaration> shadowCompat() {
        List<Declaration> helpers = new ArrayList<>(shadowCompat("sampler2D", "step(coord.z, texture(shadowMap, coord.xy).r)"));
        if (this.pack.isShadowHardwareFiltered()) {
            helpers.addAll(shadowCompat("sampler2DShadow", "texture(shadowMap, coord)"));
        }
        return helpers;
    }

    private static List<Declaration> shadowCompat(String sampler, String lookup) {
        String compat = "vec4 shadow2DCompat(" + sampler + " shadowMap, vec3 coord) { return vec4(" + lookup + "); }";
        String compatLod = "vec4 shadow2DLodCompat(" + sampler + " shadowMap, vec3 coord, float lod) { return shadow2DCompat(shadowMap, coord); }";
        return List.of(new Declaration("shadow2DCompat", "shadow2DCompat(" + sampler + ",vec3)", compat, null, null), new Declaration("shadow2DLodCompat", "shadow2DLodCompat(" + sampler + ",vec3,float)", compatLod, null, null)); }
}
