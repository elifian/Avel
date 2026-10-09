package dev.elifian.chaoslumen.common.glsl.transform;

import dev.elifian.chaoslumen.common.glsl.transform.LumenGlslLexer.Kind;
import dev.elifian.chaoslumen.common.glsl.transform.LumenGlslLexer.Token;
import dev.elifian.chaoslumen.common.runtime.uniform.LumenFrameLayout;
import java.util.Map;

final class LumenStageAssembler {
    private static final String COMPUTE_VERSION = "430 core";
    private static final String CORE_PROFILE_SUFFIX = " core";
    private static final String RESTART_LINE_NUMBERS = "#line 1\n";
    private static final int HEADER_CAPACITY = 512;
    private static final String DISTANT_HORIZONS_MATERIALS = """
            const int DH_BLOCK_UNKNOWN = 0;
            const int DH_BLOCK_LEAVES = 1;
            const int DH_BLOCK_STONE = 2;
            const int DH_BLOCK_WOOD = 3;
            const int DH_BLOCK_METAL = 4;
            const int DH_BLOCK_DIRT = 5;
            const int DH_BLOCK_LAVA = 6;
            const int DH_BLOCK_DEEPSLATE = 7;
            const int DH_BLOCK_SNOW = 8;
            const int DH_BLOCK_SAND = 9;
            const int DH_BLOCK_TERRACOTTA = 10;
            const int DH_BLOCK_NETHER_STONE = 11;
            const int DH_BLOCK_WATER = 12;
            const int DH_BLOCK_GRASS = 13;
            const int DH_BLOCK_AIR = 14;
            const int DH_BLOCK_ILLUMINATED = 15;
            """;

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
        String code = generatedPrelude() + distantHorizonsPrelude() + swayTimePrelude() + RESTART_LINE_NUMBERS
                + endingWithNewline(packCode) + LumenMainWrapper.wrapPackMain(this.stage);
        boolean usesFrameBlock = false;
        boolean usesCustomBlock = false;
        for (Token token : LumenGlslLexer.tokenize(code)) {
            if (token.kind() == Kind.IDENTIFIER) {
                usesFrameBlock |= LumenFrameLayout.contains(token.text());
                usesCustomBlock |= this.program.customUniforms().containsKey(token.text());
            }
        }
        String source = header(version) + code;
        return new AssembledStage(source, usesFrameBlock, usesCustomBlock);
    }

    private String swayTimePrelude() {
        return this.stage.isVertex() && this.program.writesSwayMotion() ? LumenMainWrapper.SWAY_TIME_PRELUDE : "";
    }
    private String distantHorizonsPrelude() {
        return switch (this.program.context().kind()) {
            case DH_TERRAIN, DH_WATER, DH_SHADOW -> {
                this.program.samplers().add("dhDepthTex");
                this.program.samplers().add("dhDepthTex1");
                yield DISTANT_HORIZONS_MATERIALS;
            }
            default -> "";
        };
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
        header.append(LumenFrameLayout.glsl());
        appendCustomUniformBlock(header);
        return header.toString();
    }

    private void appendCustomUniformBlock(StringBuilder header) {
        Map<String, String> customUniforms = this.program.customUniforms();
        if (customUniforms.isEmpty()) {
            return;
        }
        header.append("layout(std140) uniform ").append(LumenGlslTransformer.CUSTOM_BLOCK_NAME).append(" {\n");
        customUniforms.forEach((name, type) -> header.append("    ").append(type).append(' ').append(name).append(";\n"));
        header.append("};\n");
    }

    private String selectVersion() {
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
