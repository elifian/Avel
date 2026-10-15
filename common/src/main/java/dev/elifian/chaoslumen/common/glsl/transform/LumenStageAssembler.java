package dev.elifian.chaoslumen.common.glsl.transform;

import dev.elifian.chaoslumen.common.glsl.resource.LumenShaderResources;
import dev.elifian.chaoslumen.common.glsl.transform.parse.LumenDirectiveScanner;
import dev.elifian.chaoslumen.common.glsl.transform.parse.LumenGlslLexer.Kind;
import dev.elifian.chaoslumen.common.glsl.transform.parse.LumenGlslLexer.Token;
import dev.elifian.chaoslumen.common.glsl.transform.parse.LumenGlslLexer;
import dev.elifian.chaoslumen.common.glsl.transform.rewrite.LumenMainWrapper;
import dev.elifian.chaoslumen.common.glsl.transform.rewrite.LumenSamplerBindings;
import dev.elifian.chaoslumen.common.runtime.uniform.LumenFrameLayout;
import java.util.List;
import java.util.Map;

final class LumenStageAssembler {
    private static final String COMPUTE_VERSION = "430 core";
    private static final String CORE_PROFILE_SUFFIX = " core";
    private static final int TESSELLATION_GLSL_VERSION = 400;
    private static final String RESTART_LINE_NUMBERS = "#line 1\n";
    private static final int HEADER_CAPACITY = 512;

    private final LumenStageContext stage;
    private final LumenProgramState program;

    private LumenStageAssembler(LumenStageContext stage) {
        this.stage = stage;
        this.program = stage.program();
    }

    static AssembledStage assemble(LumenStageContext stage) {
        return new LumenStageAssembler(stage).assembleStage();
    }

    private AssembledStage assembleStage() {
        String packCode = this.stage.edits().render();
        String version = selectVersion();
        String code = generatedPrelude() + swayTimePrelude() + RESTART_LINE_NUMBERS + endingWithNewline(packCode)
                + LumenMainWrapper.wrapPackMain(this.stage);
        boolean usesFrameBlock = false;
        boolean usesCustomBlock = false;
        List<Token> tokens = LumenGlslLexer.tokenize(code);
        for (Token token : tokens) {
            if (token.kind() == Kind.IDENTIFIER) {
                usesFrameBlock |= LumenFrameLayout.contains(token.text());
                usesCustomBlock |= this.program.customUniforms().containsKey(token.text());
            }
        }
        if (this.program.declaresBindings()) {
            code = LumenSamplerBindings.bind(this.stage, tokens);
        }
        String source = header(version) + code;
        return new AssembledStage(source, usesFrameBlock, usesCustomBlock);
    }

    private String swayTimePrelude() {
        return this.stage.isVertex() && this.program.writesSwayMotion()
                ? LumenShaderResources.load(LumenMainWrapper.SWAY_TIME_PRELUDE) : "";
    }

    private String generatedPrelude() {
        return LumenStagePrelude.declareStageVariables(this.stage);
    }

    private static String endingWithNewline(String packCode) {
        boolean needsNewline = !packCode.isEmpty() && packCode.charAt(packCode.length() - 1) != '\n';
        return needsNewline ? packCode + '\n' : packCode;
    }

    private String header(String version) {
        StringBuilder header = new StringBuilder(LumenFrameLayout.glsl().length() + HEADER_CAPACITY);
        header.append("#version ").append(version).append('\n');
        for (String extension : this.stage.extensions()) {
            header.append(extension).append('\n');
        }
        for (String error : this.stage.errors()) {
            header.append("#error lumen: ").append(error).append('\n');
        }
        boolean declaresBindings = this.program.declaresBindings();
        header.append(declaresBindings ? LumenFrameLayout.boundGlsl() : LumenFrameLayout.glsl());
        appendCustomUniformBlock(header, declaresBindings);
        if (declaresBindings) {
            appendBoundResources(header);
        }
        return header.toString();
    }

    private void appendCustomUniformBlock(StringBuilder header, boolean declaresBinding) {
        Map<String, String> customUniforms = this.program.customUniforms();
        if (customUniforms.isEmpty()) {
            return;
        }
        header.append(declaresBinding ? "layout(std140, binding = " + LumenGlslTransformer.CUSTOM_BLOCK_BINDING + ")"
                : "layout(std140)").append(" uniform ").append(LumenGlslTransformer.CUSTOM_BLOCK_NAME).append(" {\n");
        customUniforms.forEach((name, type) -> header.append("    ").append(type).append(' ').append(name)
                .append(";\n"));
        header.append("};\n");
    }

    private void appendBoundResources(StringBuilder header) {
        this.program.source().directives().boundResources().forEach((name, resource) -> {
            header.append("layout(binding = ").append(this.program.binding(resource.uniform(), resource.type()));
            if (resource.isImage()) {
                header.append(", ").append(resource.imageFormat());
            }
            header.append(") uniform ").append(resource.type()).append(' ').append(resource.uniform())
                    .append(";\n#define ").append(name).append(' ').append(resource.uniform()).append('\n');
        });
    }

    private String selectVersion() {
        if (this.program.declaresBindings()) {
            return nativeVersion();
        }
        String requested = requestedVersion();
        int requestedNumber = LumenDirectiveScanner.leadingNumber(requested);
        int version = requestedNumber;
        if (this.stage.packVersion() > version) {
            this.stage.warn("pack requests #version " + this.stage.packVersion() + "; used instead of " + requested);
            version = this.stage.packVersion();
        }
        if (this.stage.isTessellation() && version < TESSELLATION_GLSL_VERSION) {
            version = TESSELLATION_GLSL_VERSION;
        }
        if (this.stage.needsVersion430() || this.stage.isCompute()) {
            version = raiseToVersion430(version, requested);
        }
        int maxVersion = this.program.maxGlslVersion();
        if (version > maxVersion) {
            this.stage.warn("#version " + version + " lowered to " + maxVersion + ", the highest this GPU supports");
            version = maxVersion;
        }
        return version == requestedNumber ? requested : version + CORE_PROFILE_SUFFIX;
    }

    private String nativeVersion() {
        int maxVersion = this.program.maxGlslVersion();
        if (maxVersion < LumenGlslTransformer.NATIVE_GLSL_VERSION) {
            this.stage.fail("native packs need GLSL " + LumenGlslTransformer.NATIVE_GLSL_VERSION
                    + "; this GPU supports GLSL " + maxVersion);
        }
        return LumenGlslTransformer.NATIVE_GLSL_VERSION + CORE_PROFILE_SUFFIX;
    }

    private int raiseToVersion430(int version, String requested) {
        String feature = this.stage.isCompute() ? "compute shaders" : "images/SSBOs/shared memory";
        if (!this.program.supportsVersion430()) {
            this.stage.fail("uses " + feature + ", which need GLSL 430; this GPU supports GLSL "
                    + this.program.maxGlslVersion());
            return version;
        }
        if (version >= LumenProgramState.COMPUTE_AND_STORAGE_GLSL_VERSION) {
            return version;
        }
        this.stage.warn("uses " + feature + "; #version raised from " + requested + " to 430 core");
        return LumenProgramState.COMPUTE_AND_STORAGE_GLSL_VERSION;
    }

    private String requestedVersion() {
        String requested = this.program.context().glslVersion();
        if (requested != null && !requested.isBlank()) {
            return requested.trim();
        }
        if (this.program.source().isCompute()) {
            return COMPUTE_VERSION;
        }
        return LumenGlslTransformer.graphicsGlslVersion(this.program.maxGlslVersion()) + CORE_PROFILE_SUFFIX;
    }

    record AssembledStage(String source, boolean usesFrameBlock, boolean usesCustomBlock) {
    }
}
