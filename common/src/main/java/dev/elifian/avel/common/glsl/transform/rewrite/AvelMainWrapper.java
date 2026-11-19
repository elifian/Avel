package dev.elifian.avel.common.glsl.transform.rewrite;

import dev.elifian.avel.common.AvelShaderResources;
import dev.elifian.avel.common.api.shader.AvelShaderHook;
import dev.elifian.avel.common.api.shader.AvelShaderInjection;
import dev.elifian.avel.common.glsl.directive.AvelAlphaTest;
import dev.elifian.avel.common.glsl.layout.AvelDrawFlag;
import dev.elifian.avel.common.glsl.layout.AvelFrameLayout;
import dev.elifian.avel.common.glsl.transform.AvelGlslTransformer;
import dev.elifian.avel.common.glsl.transform.AvelProgramState;
import dev.elifian.avel.common.glsl.transform.AvelStageContext;
import dev.elifian.avel.common.glsl.transform.AvelStagePrelude;
import dev.elifian.avel.common.glsl.transform.AvelSurfaceDefines;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslDeclarations;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslDeclarations.Declarator;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslDeclarations.ParsedStatement;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslDeclarations.StatementKind;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslLexer;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslTypes;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;

public final class AvelMainWrapper {
    private static final int INITIAL_CAPACITY = 512;
    private static final String RESOURCE_FOLDER = "transform/";
    private static final String RESOURCE_EXTENSION = ".glsl";
    private static final String STATEMENT_INDENT = "    ";
    private static final String GENERATED_MAIN_START = "void main() {\n";
    private static final String GENERATED_MAIN_END = "}\n";
    private static final String UNSET_TEX_COORD = "vec4(0.0, 0.0, 0.0, 1.0)";
    private static final String ALPHA_FUNCTION_DEFINE_PREFIX = "AVEL_ALPHA_FUNC_";
    private static final String SURFACE_VERTEX_DECLARATIONS = "surface_vertex_declarations";
    private static final String SURFACE_FRAGMENT_DECLARATIONS = "surface_fragment_declarations";
    private static final String SURFACE_VERTEX_OUTPUTS = "surface_vertex";
    private static final String SURFACE_READ = "surface_read";
    private static final String SURFACE_WRITE = "surface_write";
    private static final String SURFACE_TEXTURE_SAMPLER = "avel_surfaceTexture";
    private static final String SURFACE_TEXTURE_TYPE = "sampler2D";
    private static final String DYNAMIC_LIGHT_FUNCTIONS = "light/dynamic_lights.glsl";
    private static final String LIGHTMAP_VERTEX = "light/lightmap_vertex.glsl";
    private static final float FULL_BRIGHT_LIGHTMAP = (240.0f + 8.0f) / 256.0f;
    /** Sorted because the iteration order of Map.of changes with every JVM start and would change the shader text that caches are keyed by. */
    public static final Map<String, String> LIGHTMAP_DEFINES = new TreeMap<>(Map.of("AVEL_DRAW_FLAG_UNLIT", Integer.toString(AvelDrawFlag.UNLIT.mask()), "AVEL_FULL_BRIGHT_LIGHTMAP", Float.toString(FULL_BRIGHT_LIGHTMAP)));
    public static final Map<String, String> OPAQUE_VERTEX_ALPHA_DEFINES = Map.of("AVEL_DRAW_FLAG_OPAQUE_VERTEX_ALPHA", Integer.toString(AvelDrawFlag.OPAQUE_VERTEX_ALPHA.mask()));

    public static final String SWAY_TIME_PRELUDE = RESOURCE_FOLDER + "sway_time" + RESOURCE_EXTENSION;
    /** Ends the sway time prelude: the code after it reads the sway time, the text that sets it comes before. */
    public static final String SWAY_TIME_MACRO = "#define frameTimeCounter avel_readSwayTime()\n";
    private static final String SWAY_VERTEX_DECLARATIONS = "sway_vertex_declarations";
    private static final String SWAY_FRAGMENT_DECLARATIONS = "sway_fragment_declarations";
    /** Clip w from which a vertex that read the sway time skips the runs at the previous frame's time and keeps its own position. */
    public static final String SWAY_MOTION_DISTANCE = "64.0";

    private final AvelStageContext stage;
    private final AvelProgramState program;
    private final AvelFragmentOutputs outputs;
    private final StringBuilder footer = new StringBuilder(INITIAL_CAPACITY);

    private AvelMainWrapper(AvelStageContext stage) {
        this.stage = stage;
        this.program = stage.program();
        this.outputs = new AvelFragmentOutputs(stage);
    }

    public static String wrapPackMain(AvelStageContext stage) {
        if (!stage.wrapsMain()) return "";
        AvelMainWrapper wrapper = new AvelMainWrapper(stage);
        wrapper.declareInjections();
        if (wrapper.program.writesSwayMotion()) {
            wrapper.declareSwayGlobals();
            wrapper.appendResource(stage.isVertex() ? SWAY_VERTEX_DECLARATIONS : SWAY_FRAGMENT_DECLARATIONS);
            if (!stage.isVertex()) wrapper.appendResource("sway_fragment_output");
        }
        wrapper.footer.append(GENERATED_MAIN_START);
        if (stage.isVertex()) wrapper.appendVertexMain();
        else wrapper.appendFragmentMain();
        wrapper.footer.append(GENERATED_MAIN_END);
        return wrapper.footer.toString();
    }

    private void declareInjections() {
        if (appliesSceneLightmap()) appendShaderFile(DYNAMIC_LIGHT_FUNCTIONS, Map.of());
        if (this.program.usesSurface()) declareSurface();
        if (this.program.fadesIntoForeignGeometry()) {
            this.footer.append(this.stage.isVertex() ? "out" : "in").append(" float avel_vanillaFadeDistance;\n");
        }
        if (this.program.hidesBehindVanillaColumns()) {
            this.footer.append(this.stage.isVertex() ? "out" : "in").append(" vec2 avel_foreignOffset;\n");
        }
        String foreignFragment = this.program.foreignFragment();
        if (!this.stage.isVertex() && !foreignFragment.isEmpty()) {
            appendEndingWithNewline(foreignFragment);
            collectSamplers(foreignFragment);
        }
        for (AvelShaderInjection injection : this.program.injections()) {
            declareVaryings(injection);
            String declarations = injection.declarationSource();
            if (declarations.isBlank() || !isDeclaredInThisStage(injection)) continue;
            appendEndingWithNewline(declarations);
            collectSamplers(declarations);
        }
    }

    private void declareSwayGlobals() {
        String assignments = this.stage.swayGlobalAssignments();
        if (!assignments.isEmpty()) {
            this.footer.append("void ")
                    .append(AvelSwayGlobals.FUNCTION)
                    .append("() {\n")
                    .append(assignments)
                    .append("}\n");
        }
    }

    private void updateSwayGlobals() {
        if (!this.stage.swayGlobalAssignments().isEmpty()) appendStatement(AvelSwayGlobals.FUNCTION + "()");
    }

    private void declareSurface() {
        if (this.stage.isVertex()) {
            appendResource(SURFACE_VERTEX_DECLARATIONS);
            return;
        }
        appendResource(SURFACE_FRAGMENT_DECLARATIONS);
        this.program.samplerTypes().put(SURFACE_TEXTURE_SAMPLER, SURFACE_TEXTURE_TYPE);
    }

    private void declareVaryings(AvelShaderInjection injection) {
        String direction = this.stage.isVertex() ? "out " : "in ";
        injection.varyings().forEach((name, type) -> {
            String interpolation = type.isInteger() ? "flat " : "";
            this.footer.append(interpolation)
                    .append(direction)
                    .append(type.glslName())
                    .append(' ')
                    .append(name)
                    .append(";\n");
        });
    }

    private boolean isDeclaredInThisStage(AvelShaderInjection injection) {
        boolean hasVertexHooks = hasHookIn(injection, true);
        boolean hasFragmentHooks = hasHookIn(injection, false);
        return this.stage.isVertex() ? hasVertexHooks || !hasFragmentHooks : hasFragmentHooks || !hasVertexHooks;
    }

    private static boolean hasHookIn(AvelShaderInjection injection, boolean isVertexStage) {
        for (AvelShaderHook hook : AvelShaderHook.values()) {
            if (hook.isVertexStage() == isVertexStage && injection.hasHook(hook)) return true;
        }
        return false;
    }

    private void collectSamplers(String declarations) {
        for (ParsedStatement parsed : AvelGlslDeclarations.parse(AvelGlslLexer.tokenize(declarations))) {
            boolean isOpaqueUniform = parsed.kind() == StatementKind.DECLARATION && parsed.hasQualifier("uniform") && AvelGlslTypes.isOpaque(parsed.type());
            if (!isOpaqueUniform) continue;
            for (Declarator declarator : parsed.declarators()) {
                this.program.samplerTypes().put(declarator.name(), parsed.type());
            }
        }
    }

    private void appendVertexMain() {
        AvelLegacyVaryings legacyVaryings = this.program.legacyVaryings();
        appendResource("vertex_main_initialise");
        if (this.program.honoursOpaqueVertexAlpha()) {
            appendResource("vertex_main_opaque_vertex_alpha", OPAQUE_VERTEX_ALPHA_DEFINES);
        }
        if (this.program.drawsTerrain()) appendResource("vertex_main_rotate_baked_shade");
        if (this.program.drawsForeignSceneGeometry()) appendResource("vertex_main_shade_foreign_geometry");
        if (this.program.fadesIntoForeignGeometry()) {
            appendStatement("avel_vanillaFadeDistance = length(avel_position.xz)");
        }
        if (this.program.hidesBehindVanillaColumns()) appendStatement("avel_foreignOffset = avel_position.xz");
        if (appliesSceneLightmap()) appendShaderFile(LIGHTMAP_VERTEX, LIGHTMAP_DEFINES);
        if (this.program.forwardsVertexAlpha()) appendResource("vertex_main_forward_alpha");
        if (this.program.forwardsEntityColor()) appendResource("vertex_main_forward_entity_color");
        runHooks(AvelShaderHook.VERTEX_BEFORE);
        if (legacyVaryings.hasFrontColor()) appendResource("vertex_main_forward_front_color");
        if (legacyVaryings.hasFogCoordinate()) appendResource("vertex_main_reset_fog_coordinate");
        for (int index : legacyVaryings.allTexCoords()) {
            appendStatement(AvelStagePrelude.texCoordName(index) + " = " + UNSET_TEX_COORD);
        }
        boolean writesSway = this.program.writesSwayMotion() && this.stage.hasMainDefinition();
        if (writesSway) {
            appendStatement("avel_swayTime = frameTimeCounter");
            updateSwayGlobals();
            appendStatement("avel_swayTimeRead = false");
        }
        callPackMain();
        if (writesSway) {
            appendStatement("avel_swayPrevious = gl_Position");
            appendStatement("avel_swayTimeRead = avel_swayTimeRead && gl_Position.w < " + SWAY_MOTION_DISTANCE);
            appendResource("vertex_main_sway_previous_needed");
            this.footer.append(STATEMENT_INDENT).append("if (avel_swayTimeRead) {\n");
            appendStatement("avel_swayTime = avel_previousFrameTimeCounter");
            updateSwayGlobals();
            appendResource("vertex_main_sway_previous_position");
            callPackMain();
            appendStatement("avel_swayPrevious = gl_Position");
            appendResource("vertex_main_sway_current_position");
            appendStatement("avel_swayTime = frameTimeCounter");
            updateSwayGlobals();
            callPackMain();
            this.footer.append(STATEMENT_INDENT).append("}\n");
        }
        if (this.program.usesSurface()) appendResource(SURFACE_VERTEX_OUTPUTS);
        runHooks(AvelShaderHook.VERTEX_AFTER);
        if (writesSway) {
            appendStatement("avel_swayCurrent = gl_Position");
        } else if (this.program.writesSwayMotion()) {
            appendStatement("avel_swayPrevious = gl_Position");
            appendStatement("avel_swayCurrent = gl_Position");
        }
        if (this.program.writesSwayMotion()) {
            appendResource(this.program.drawsVanillaEntities() ? "vertex_main_sway_entity_motion" : "vertex_main_sway_object_motion");
            appendResource("vertex_main_sway_output");
        }
    }

    private void appendFragmentMain() {
        boolean isSceneProgram = this.program.isGbuffersProgram();
        if (isSceneProgram) {
            appendResource("fragment_main_discard_hidden_sky_object", Map.of("AVEL_SKY_OBJECT_NONE", Integer.toString(AvelFrameLayout.SKY_OBJECT_NONE)));
        }
        if (this.program.drawsForeignSceneGeometry()) {
            appendStatement("if (texelFetch(avel_mainDepth0, ivec2(gl_FragCoord.xy), 0).r < 1.0) discard");
        }
        if (this.program.hidesBehindVanillaColumns()) {
            appendResource("fragment_main_hide_behind_vanilla_columns", Map.of("AVEL_VANILLA_COLUMNS_MASK", Integer.toString(AvelFrameLayout.VANILLA_COLUMNS_RING_SIZE - 1)));
        }
        if (this.program.fadesIntoForeignGeometry()) appendResource("fragment_main_fade_into_foreign_geometry");
        if (this.program.replacesAlbedo()) appendResource("fragment_main_reset_albedo");
        runHooks(AvelShaderHook.FRAGMENT_BEFORE);
        callPackMain();
        String gcolorOutput = this.outputs.gcolorOutput();
        if (isSceneProgram && gcolorOutput != null) {
            appendResource("fragment_main_tint_sun_and_moon", sunAndMoonDefines(gcolorOutput));
        }
        if (gcolorOutput != null && !this.program.foreignFragment().isEmpty()) {
            appendStatement(gcolorOutput + ".rgb = avel_foreignShade(" + gcolorOutput + ".rgb)");
        }
        if (this.stage.appliesFixedFunctionAlphaTest()) appendResource("fragment_main_alpha_test", alphaTestDefines());
        this.outputs.declaredOutputAliases().forEach(this::appendDefine);
        if (gcolorOutput != null && !this.program.injections().isEmpty()) defineGcolorAlias(gcolorOutput);
        if (this.program.usesSurface()) appendSurfaceHooks();
        runHooks(AvelShaderHook.FRAGMENT_AFTER);
        if (this.program.writesSwayMotion()) appendResource("fragment_main_sway_motion");
    }

    private void appendSurfaceHooks() {
        appendResource(SURFACE_READ, AvelSurfaceDefines.of(this.program.gbuffer(), this.outputs::outputFor, this.stage::warn));
        runHooks(AvelShaderHook.SURFACE);
        appendResource(SURFACE_WRITE);
    }

    private void defineGcolorAlias(String gcolorOutput) {
        if (!gcolorOutput.equals(AvelGlslTransformer.COLOR_ALIAS)) {
            appendDefine(AvelGlslTransformer.COLOR_ALIAS, gcolorOutput);
        }
    }

    public static Map<String, String> sunAndMoonDefines(String gcolorOutput) {
        Map<String, String> defines = new LinkedHashMap<>();
        defines.put("AVEL_GCOLOR_OUTPUT", gcolorOutput);
        defines.put("AVEL_SKY_OBJECT_SUN", Integer.toString(AvelFrameLayout.SKY_OBJECT_SUN));
        defines.put("AVEL_SKY_OBJECT_MOON", Integer.toString(AvelFrameLayout.SKY_OBJECT_MOON));
        return defines;
    }

    private Map<String, String> alphaTestDefines() {
        Map<String, String> defines = new LinkedHashMap<>();
        for (AvelAlphaTest.Function function : AvelAlphaTest.Function.values()) {
            defines.put(ALPHA_FUNCTION_DEFINE_PREFIX + function.name(), Integer.toString(function.ordinal()));
        }
        String vertexAlphaReference = this.program.forwardsVertexAlpha() ? "avel_vertexAlpha" : "alphaTestRef";
        defines.put("AVEL_VERTEX_ALPHA_REFERENCE", vertexAlphaReference);
        return defines;
    }

    private void runHooks(AvelShaderHook hook) {
        for (AvelShaderInjection injection : this.program.injections()) {
            if (!injection.hasHook(hook)) continue;
            String hookSource = injection.hookSource(hook);
            String missingOutput = hook == AvelShaderHook.FRAGMENT_AFTER ? this.outputs.firstMissingOutput(hookSource) : null;
            if (missingOutput != null) {
                this.stage.warn("FRAGMENT_AFTER injection skipped: the pack writes no " + missingOutput);
                continue;
            }
            this.footer.append(STATEMENT_INDENT).append("{\n");
            appendEndingWithNewline(hookSource);
            this.footer.append(STATEMENT_INDENT).append("}\n");
        }
    }

    private void callPackMain() {
        if (this.stage.hasMainDefinition()) appendStatement(AvelGlslTransformer.PACK_MAIN + "()");
    }

    private void appendStatement(String statement) {
        this.footer.append(STATEMENT_INDENT).append(statement).append(";\n");
    }

    private void appendDefine(String name, String value) {
        this.footer.append(AvelShaderResources.defineLine(name, value));
    }

    private void appendResource(String name) {
        appendResource(name, Map.of());
    }

    private void appendResource(String name, Map<String, String> defines) {
        appendShaderFile(RESOURCE_FOLDER + name + RESOURCE_EXTENSION, defines);
    }

    private void appendShaderFile(String path, Map<String, String> defines) {
        this.footer.append(AvelShaderResources.withDefines(AvelShaderResources.load(path), defines));
    }

    private boolean appliesSceneLightmap() {
        return this.stage.isVertex() && this.program.isGbuffersProgram();
    }

    private void appendEndingWithNewline(String text) {
        this.footer.append(text);
        if (!text.endsWith("\n")) this.footer.append('\n');
    }
}
