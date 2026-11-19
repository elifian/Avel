package dev.elifian.avel.common.glsl.transform;

import dev.elifian.avel.common.AvelShaderResources;
import dev.elifian.avel.common.glsl.layout.AvelFrameLayout;
import dev.elifian.avel.common.glsl.layout.AvelVertexLayout;
import dev.elifian.avel.common.glsl.transform.parse.AvelDirectiveScanner;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslLexer;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslLexer.Kind;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslLexer.Token;
import dev.elifian.avel.common.glsl.transform.rewrite.AvelMainWrapper;
import dev.elifian.avel.common.glsl.transform.sanitize.AvelTrigonometry;
import java.util.Map;

final class AvelStageAssembler {
    private static final String REDUCED_TRIGONOMETRY = "transform/reduced_trigonometry.glsl";
    private static final String LATTICE_HASH = "transform/lattice_hash.glsl";
    private static final String COMPUTE_VERSION = "430 core";
    private static final String CORE_PROFILE_SUFFIX = " core";
    private static final int TESSELLATION_GLSL_VERSION = 400;
    private static final String RESTART_LINE_NUMBERS = "#line 1\n";
    private static final int HEADER_CAPACITY = 512;

    private final AvelStageContext stage;
    private final AvelProgramState program;

    private AvelStageAssembler(AvelStageContext stage) {
        this.stage = stage;
        this.program = stage.program();
    }

    static AssembledStage assemble(AvelStageContext stage) {
        return new AvelStageAssembler(stage).assembleStage();
    }

    private AssembledStage assembleStage() {
        String packCode = this.stage.edits().render();
        String version = selectVersion();
        String code = generatedPrelude() + swayTimePrelude() + trigonometryPrelude(packCode) + RESTART_LINE_NUMBERS + endingWithNewline(packCode) + AvelMainWrapper.wrapPackMain(this.stage);
        boolean usesFrameBlock = false;
        boolean usesCustomBlock = false;
        for (Token token : AvelGlslLexer.tokenize(code)) {
            if (token.kind() == Kind.IDENTIFIER) {
                usesFrameBlock |= AvelFrameLayout.contains(token.text());
                usesCustomBlock |= this.program.customUniforms().containsKey(token.text());
            }
        }
        String source = header(version) + code;
        return new AssembledStage(source, usesFrameBlock, usesCustomBlock);
    }

    private String swayTimePrelude() {
        return this.stage.isVertex() && this.program.writesSwayMotion() ? AvelShaderResources.load(AvelMainWrapper.SWAY_TIME_PRELUDE) + AvelMainWrapper.SWAY_TIME_MACRO : "";
    }

    private static String trigonometryPrelude(String packCode) {
        String prelude = "";
        if (packCode.contains(AvelTrigonometry.REDUCED_SINE + "(") || packCode.contains(AvelTrigonometry.REDUCED_COSINE + "(")) prelude += AvelShaderResources.load(REDUCED_TRIGONOMETRY);
        if (packCode.contains(AvelTrigonometry.LATTICE_HASH + "(")) prelude += AvelShaderResources.load(LATTICE_HASH);
        return prelude;
    }

    private String generatedPrelude() {
        return AvelStagePrelude.declareStageVariables(this.stage);
    }

    private static String endingWithNewline(String packCode) {
        boolean needsNewline = !packCode.isEmpty() && packCode.charAt(packCode.length() - 1) != '\n';
        return needsNewline ? packCode + '\n' : packCode;
    }

    private String header(String version) {
        StringBuilder header = new StringBuilder(AvelFrameLayout.glsl().length() + HEADER_CAPACITY);
        header.append("#version ").append(version).append('\n');
        for (String extension : this.stage.extensions()) header.append(extension).append('\n');
        for (String error : this.stage.errors()) header.append("#error avel: ").append(error).append('\n');
        header.append(AvelFrameLayout.glsl());
        appendCustomUniformBlock(header);
        return header.toString();
    }

    private void appendCustomUniformBlock(StringBuilder header) {
        Map<String, String> customUniforms = this.program.customUniforms();
        if (customUniforms.isEmpty()) return;
        header.append("layout(std140) uniform ")
                .append(AvelFrameLayout.CUSTOM_BLOCK_NAME)
                .append(" {\n");
        customUniforms.forEach((name, type) -> header.append("    ").append(type).append(' ').append(name).append(";\n"));
        header.append("};\n");
    }

    private String selectVersion() {
        String requested = requestedVersion();
        int requestedNumber = AvelDirectiveScanner.leadingNumber(requested);
        int version = requestedNumber;
        if (this.stage.packVersion() > version) {
            this.stage.warn("pack requests #version " + this.stage.packVersion() + "; used instead of " + requested);
            version = this.stage.packVersion();
        }
        AvelVertexLayout layout = this.program.context().vertexLayout();
        if (layout != null && layout.glslVersion() > version) version = layout.glslVersion();
        if (this.stage.isTessellation() && version < TESSELLATION_GLSL_VERSION) version = TESSELLATION_GLSL_VERSION;
        if (this.stage.needsVersion430() || this.stage.isCompute()) version = raiseToVersion430(version, requested);
        int maxVersion = this.program.maxGlslVersion();
        if (version > maxVersion) {
            this.stage.warn("#version " + version + " lowered to " + maxVersion + ", the highest this GPU supports");
            version = maxVersion;
        }
        return version == requestedNumber ? requested : version + CORE_PROFILE_SUFFIX;
    }

    private int raiseToVersion430(int version, String requested) {
        String feature = this.stage.isCompute() ? "compute shaders" : "images/SSBOs/shared memory";
        if (!this.program.supportsVersion430()) {
            this.stage.fail("uses " + feature + ", which need GLSL 430; this GPU supports GLSL " + this.program.maxGlslVersion());
            return version;
        }
        if (version >= AvelProgramState.COMPUTE_AND_STORAGE_GLSL_VERSION) return version;
        this.stage.warn("uses " + feature + "; #version raised from " + requested + " to 430 core");
        return AvelProgramState.COMPUTE_AND_STORAGE_GLSL_VERSION;
    }

    private String requestedVersion() {
        String requested = this.program.context().glslVersion();
        if (requested != null && !requested.isBlank()) return requested.trim();
        if (this.program.source().isCompute()) return COMPUTE_VERSION;
        return AvelGlslTransformer.graphicsGlslVersion(this.program.maxGlslVersion()) + CORE_PROFILE_SUFFIX;
    }

    record AssembledStage(String source, boolean usesFrameBlock, boolean usesCustomBlock) {
    }
}
