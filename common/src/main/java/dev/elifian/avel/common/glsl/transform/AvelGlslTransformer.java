package dev.elifian.avel.common.glsl.transform;

import dev.elifian.avel.common.api.shader.AvelShaderHook;
import dev.elifian.avel.common.glsl.transform.AvelStageAssembler.AssembledStage;
import dev.elifian.avel.common.glsl.transform.parse.AvelDirectiveScanner;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslLexer.Token;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslLexer;
import dev.elifian.avel.common.glsl.transform.parse.AvelSixteenBitTypes;
import dev.elifian.avel.common.glsl.transform.rewrite.AvelDeclarationRewriter;
import dev.elifian.avel.common.glsl.transform.rewrite.AvelLegacyBuiltinRewriter;
import dev.elifian.avel.common.glsl.transform.rewrite.AvelSwayGlobals;
import dev.elifian.avel.common.glsl.transform.rewrite.AvelZeroInitialiser;
import dev.elifian.avel.common.glsl.transform.sanitize.AvelBuiltinBlocks;
import dev.elifian.avel.common.glsl.transform.sanitize.AvelConstInitialisers;
import dev.elifian.avel.common.glsl.transform.sanitize.AvelInterfaceBlocks;
import dev.elifian.avel.common.glsl.transform.sanitize.AvelPrecisionQualifiers;
import dev.elifian.avel.common.glsl.transform.sanitize.AvelReservedNames;
import dev.elifian.avel.common.glsl.transform.sanitize.AvelTrigonometry;
import dev.elifian.avel.common.pack.program.AvelProgramSource;
import dev.elifian.avel.common.pack.program.AvelShaderStage;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public final class AvelGlslTransformer {
    public static final String PACK_MAIN = "avel_pack_main";
    public static final String OUTPUT_PREFIX = "avel_out_";
    public static final String COLOR_ALIAS = "avel_gcolor";
    public static final String CUSTOM_BLOCK_NAME = "AvelCustom";
    public static final int CUSTOM_BLOCK_BINDING = 1;
    public static final int NATIVE_GLSL_VERSION = 450;
    public static final String RENAMED_PREFIX = "avel_pack_";
    public static final int CORE_GLSL_VERSION = 330;
    public static final int MINIMUM_GLSL_VERSION = 150;

    private AvelGlslTransformer() {
    }

    public static int graphicsGlslVersion(int maxGlslVersion) {
        return maxGlslVersion >= CORE_GLSL_VERSION ? CORE_GLSL_VERSION : MINIMUM_GLSL_VERSION;
    }

    public static AvelTransformedProgram transform(AvelProgramSource source, AvelTransformContext context) {
        Map<AvelShaderStage, List<Token>> tokensByStage = tokenizeStages(source, context.reducesTrigonometry());
        AvelProgramState program = new AvelProgramState(source, context, tokensByStage);
        Map<AvelShaderStage, String> stageSources = new EnumMap<>(AvelShaderStage.class);
        boolean usesFrameBlock = false;
        boolean usesCustomBlock = false;
        List<String> hooks = new ArrayList<>();
        for (Map.Entry<AvelShaderStage, List<Token>> entry : tokensByStage.entrySet()) {
            AvelStageContext stage = new AvelStageContext(program, entry.getKey(), entry.getValue());
            AssembledStage assembled = transformStage(stage);
            stageSources.put(entry.getKey(), assembled.source());
            usesFrameBlock |= assembled.usesFrameBlock();
            usesCustomBlock |= assembled.usesCustomBlock();
            hooks.addAll(hooksRunBy(stage));
        }
        return new AvelTransformedProgram(Collections.unmodifiableMap(stageSources), Collections.unmodifiableMap(program.samplerTypes()), program.bindings(), Collections.unmodifiableMap(program.outputs()), usesFrameBlock, usesCustomBlock, List.copyOf(hooks), List.copyOf(program.warnings()), List.copyOf(program.errors()), List.copyOf(program.unknownUniforms()), program.writesSwayMotion());
    }

    private static Map<AvelShaderStage, List<Token>> tokenizeStages(AvelProgramSource source, boolean reducesTrigonometry) {
        Map<AvelShaderStage, List<Token>> tokensByStage = new EnumMap<>(AvelShaderStage.class);
        AvelShaderStage upstream = null;
        for (AvelShaderStage stage : AvelShaderStage.values()) {
            String code = source.stages().get(stage);
            if (code == null) continue;
            List<Token> tokens = AvelGlslLexer.tokenize(code);
            AvelSixteenBitTypes.widen(tokens);
            AvelBuiltinBlocks.dropOutputRedeclarations(tokens);
            AvelReservedNames.rename(tokens);
            AvelInterfaceBlocks.flatten(tokens, (upstream == null ? stage : upstream).extension(), stage.extension());
            if (reducesTrigonometry) AvelTrigonometry.reduce(tokens);
            AvelPrecisionQualifiers.strip(tokens);
            AvelConstInitialisers.demote(tokens);
            tokensByStage.put(stage, tokens);
            upstream = stage;
        }
        return tokensByStage;
    }

    private static AssembledStage transformStage(AvelStageContext stage) {
        AvelDirectiveScanner.moveDirectivesToHeader(stage);
        AvelDeclarationRewriter.rewrite(stage);
        AvelLegacyBuiltinRewriter.rewrite(stage);
        AvelSwayGlobals.rewrite(stage);
        AvelZeroInitialiser.rewrite(stage);
        warnAboutUnmetExpectations(stage);
        return AvelStageAssembler.assemble(stage);
    }

    private static void warnAboutUnmetExpectations(AvelStageContext stage) {
        if (stage.wrapsMain() && !stage.hasMainDefinition()) stage.warn("no main() definition found");
        boolean expectsAlbedoLookup = stage.program().replacesAlbedo() && stage.isFragment();
        if (expectsAlbedoLookup && !stage.hasReplacedAlbedo()) {
            stage.warn("replaceAlbedo requested but no texture(gtexture/tex, ...) lookup was found");
        }
    }

    private static List<String> hooksRunBy(AvelStageContext stage) {
        List<String> hooks = new ArrayList<>();
        for (AvelShaderHook hook : AvelShaderHook.values()) {
            if (stage.runsHook(hook)) {
                hooks.add(hook.name());
            }
        }
        return hooks;
    }
}
