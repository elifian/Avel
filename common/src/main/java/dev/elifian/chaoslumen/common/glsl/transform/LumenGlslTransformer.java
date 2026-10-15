package dev.elifian.chaoslumen.common.glsl.transform;

import dev.elifian.chaoslumen.common.api.shader.LumenShaderHook;
import dev.elifian.chaoslumen.common.glsl.transform.LumenStageAssembler.AssembledStage;
import dev.elifian.chaoslumen.common.glsl.transform.parse.LumenDirectiveScanner;
import dev.elifian.chaoslumen.common.glsl.transform.parse.LumenGlslLexer.Token;
import dev.elifian.chaoslumen.common.glsl.transform.parse.LumenGlslLexer;
import dev.elifian.chaoslumen.common.glsl.transform.rewrite.LumenDeclarationRewriter;
import dev.elifian.chaoslumen.common.glsl.transform.rewrite.LumenLegacyBuiltinRewriter;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramSource;
import dev.elifian.chaoslumen.common.pack.program.LumenShaderStage;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public final class LumenGlslTransformer {
    public static final String PACK_MAIN = "lumen_pack_main";
    public static final String OUTPUT_PREFIX = "lumen_out_";
    public static final String COLOR_ALIAS = "lumen_gcolor";
    public static final String CUSTOM_BLOCK_NAME = "LumenCustom";
    public static final int CUSTOM_BLOCK_BINDING = 1;
    public static final int NATIVE_GLSL_VERSION = 450;
    public static final String RENAMED_PREFIX = "lumen_pack_";
    public static final int CORE_GLSL_VERSION = 330;
    public static final int MINIMUM_GLSL_VERSION = 150;

    private LumenGlslTransformer() {
    }

    public static int graphicsGlslVersion(int maxGlslVersion) {
        return maxGlslVersion >= CORE_GLSL_VERSION ? CORE_GLSL_VERSION : MINIMUM_GLSL_VERSION;
    }

    public static LumenTransformedProgram transform(LumenProgramSource source, LumenTransformContext context) {
        Map<LumenShaderStage, List<Token>> tokensByStage = tokenizeStages(source);
        LumenProgramState program = new LumenProgramState(source, context, tokensByStage);
        Map<LumenShaderStage, String> stageSources = new EnumMap<>(LumenShaderStage.class);
        boolean usesFrameBlock = false;
        boolean usesCustomBlock = false;
        List<String> hooks = new ArrayList<>();
        for (Map.Entry<LumenShaderStage, List<Token>> entry : tokensByStage.entrySet()) {
            LumenStageContext stage = new LumenStageContext(program, entry.getKey(), entry.getValue());
            AssembledStage assembled = transformStage(stage);
            stageSources.put(entry.getKey(), assembled.source());
            usesFrameBlock |= assembled.usesFrameBlock();
            usesCustomBlock |= assembled.usesCustomBlock();
            hooks.addAll(hooksRunBy(stage));
        }
        return new LumenTransformedProgram(Collections.unmodifiableMap(stageSources),
                Collections.unmodifiableMap(program.samplerTypes()), program.bindings(),
                Collections.unmodifiableMap(program.outputs()), usesFrameBlock, usesCustomBlock, List.copyOf(hooks),
                List.copyOf(program.warnings()), List.copyOf(program.errors()),
                List.copyOf(program.unknownUniforms()), program.writesSwayMotion());
    }

    private static Map<LumenShaderStage, List<Token>> tokenizeStages(LumenProgramSource source) {
        Map<LumenShaderStage, List<Token>> tokensByStage = new EnumMap<>(LumenShaderStage.class);
        source.stages().forEach((stage, code) -> tokensByStage.put(stage, LumenGlslLexer.tokenize(code)));
        return tokensByStage;
    }

    private static AssembledStage transformStage(LumenStageContext stage) {
        LumenDirectiveScanner.moveDirectivesToHeader(stage);
        LumenDeclarationRewriter.rewrite(stage);
        LumenLegacyBuiltinRewriter.rewrite(stage);
        warnAboutUnmetExpectations(stage);
        return LumenStageAssembler.assemble(stage);
    }

    private static void warnAboutUnmetExpectations(LumenStageContext stage) {
        if (stage.wrapsMain() && !stage.hasMainDefinition()) {
            stage.warn("no main() definition found");
        }
        boolean expectsAlbedoLookup = stage.program().replacesAlbedo() && stage.isFragment();
        if (expectsAlbedoLookup && !stage.hasReplacedAlbedo()) {
            stage.warn("replaceAlbedo requested but no texture(gtexture/tex, ...) lookup was found");
        }
    }

    private static List<String> hooksRunBy(LumenStageContext stage) {
        List<String> hooks = new ArrayList<>();
        for (LumenShaderHook hook : LumenShaderHook.values()) {
            if (stage.runsHook(hook)) {
                hooks.add(hook.name());
            }
        }
        return hooks;
    }
}
