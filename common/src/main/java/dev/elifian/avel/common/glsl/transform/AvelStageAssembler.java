package dev.elifian.avel.common.glsl.transform;

import dev.elifian.avel.common.glsl.layout.AvelVertexLayout;
import dev.elifian.avel.common.glsl.resource.AvelShaderResources;
import dev.elifian.avel.common.glsl.transform.parse.AvelDirectiveScanner;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslLexer.Kind;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslLexer.Token;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslLexer;
import dev.elifian.avel.common.glsl.transform.rewrite.AvelMainWrapper;
import dev.elifian.avel.common.glsl.transform.rewrite.AvelSamplerBindings;
import dev.elifian.avel.common.glsl.transform.sanitize.AvelTrigonometry;
import dev.elifian.avel.common.runtime.uniform.AvelFrameLayout;
import java.util.List;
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
        List<Token> tokens = AvelGlslLexer.tokenize(code);
        for (Token token : tokens) {
            if (token.kind() == Kind.IDENTIFIER) {
                usesFrameBlock |= AvelFrameLayout.contains(token.text());
                usesCustomBlock |= this.program.customUniforms().containsKey(token.text());
            }
        }
        if (this.program.declaresBindings()) code = AvelSamplerBindings.bind(this.stage, tokens);
        String source = header(version) + code;
        return new AssembledStage(source, usesFrameBlock, usesCustomBlock);
    }

    private String swayTimePrelude() {
        return this.stage.isVertex() && this.program.writesSwayMotion() ? AvelShaderResources.load(AvelMainWrapper.SWAY_TIME_PRELUDE) : "";
    }

    private static String trigonometryPrelude(String packCode) {
        String prelude = "";
        if (packCode.contains(AvelTrigonometry.REDUCED_SINE + "(") || packCode.contains(AvelTrigonometry.REDUCED_COSINE + "(")) {
            prelude += AvelShaderResources.load(REDUCED_TRIGONOMETRY);
        }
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
        boolean declaresBindings = this.program.declaresBindings();
        header.append(declaresBindings ? AvelFrameLayout.boundGlsl() : AvelFrameLayout.glsl());
        if (declaresBindings) appendFrameMemberOverrides(header);
        appendCustomUniformBlock(header, declaresBindings);
        if (declaresBindings) appendBoundResources(header);
        return header.toString();
    }

    private void appendFrameMemberOverrides(StringBuilder header) {
        for (AvelFrameLayout.Member member : AvelFrameLayout.members()) {
            String readInstead = this.program.frameMemberReadInstead(member.name());
            if (readInstead != null) {
                header.append("#define ").append(member.name()).append(' ').append(readInstead).append('\n');
            }
        }
    }

    private void appendCustomUniformBlock(StringBuilder header, boolean declaresBinding) {
        Map<String, String> customUniforms = this.program.customUniforms();
        if (customUniforms.isEmpty()) return;
        String blockLayout = declaresBinding ? "layout(std140, binding = " + AvelGlslTransformer.CUSTOM_BLOCK_BINDING + ")" : "layout(std140)";
        header.append(blockLayout)
                .append(" uniform ")
                .append(AvelGlslTransformer.CUSTOM_BLOCK_NAME)
                .append(" {\n");
        customUniforms.forEach((name, type) -> header.append("    ").append(type).append(' ').append(name).append(";\n"));
        header.append("};\n");
    }

    private void appendBoundResources(StringBuilder header) {
        this.program.source().directives().boundResources().forEach((name, resource) -> {
            header.append("layout(binding = ").append(this.program.binding(resource.uniform(), resource.type()));
            if (resource.isImage()) header.append(", ").append(resource.imageFormat());
            header.append(") uniform ")
                    .append(resource.type())
                    .append(' ')
                    .append(resource.uniform())
                    .append(";\n#define ")
                    .append(name)
                    .append(' ')
                    .append(resource.uniform())
                    .append('\n');
        });
    }

    private String selectVersion() {
        if (this.program.declaresBindings()) return nativeVersion();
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

    private String nativeVersion() {
        int maxVersion = this.program.maxGlslVersion();
        if (maxVersion < AvelGlslTransformer.NATIVE_GLSL_VERSION) {
            this.stage.fail("native packs need GLSL " + AvelGlslTransformer.NATIVE_GLSL_VERSION + "; this GPU supports GLSL " + maxVersion);
        }
        AvelVertexLayout layout = this.program.context().vertexLayout();
        int version = layout != null ? Math.max(AvelGlslTransformer.NATIVE_GLSL_VERSION, layout.glslVersion()) : AvelGlslTransformer.NATIVE_GLSL_VERSION;
        return version + CORE_PROFILE_SUFFIX;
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
