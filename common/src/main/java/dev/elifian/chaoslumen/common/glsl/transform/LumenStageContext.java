package dev.elifian.chaoslumen.common.glsl.transform;

import dev.elifian.chaoslumen.common.api.shader.LumenShaderHook;
import dev.elifian.chaoslumen.common.glsl.transform.LumenGlslLexer.Token;
import dev.elifian.chaoslumen.common.pack.program.LumenShaderStage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

final class LumenStageContext {
    static final int ALPHA_TESTED_OUTPUT_LOCATION = 0;

    private final LumenProgramState program;
    private final LumenShaderStage stage;
    private final LumenTokenEdits edits;
    private final String stageName;
    private final List<String> errors = new ArrayList<>();
    private final List<String> extensions = new ArrayList<>();
    private final Map<String, String> adapters = new HashMap<>();
    private final Map<String, String> renames = new HashMap<>();
    private final Set<String> declaredNames = new HashSet<>();
    private final Set<String> declaredOutputs = new LinkedHashSet<>();
    private final Map<String, String> declaredOutputTypes = new HashMap<>();
    private final Set<Integer> writtenFragData = new TreeSet<>();
    private int packVersion;
    private boolean isCompatibilityProfile = true;
    private boolean needsVersion430;
    private boolean declaresTextureSampler;
    private boolean hasMainDefinition;
    private boolean writesBackColor;
    private boolean writesSecondaryColor;
    private int albedoReplacementCount;

    LumenStageContext(LumenProgramState program, LumenShaderStage stage, List<Token> tokens) {
        this.program = program;
        this.stage = stage;
        this.edits = new LumenTokenEdits(tokens);
        this.stageName = stage.name().toLowerCase(Locale.ROOT);
    }

    LumenProgramState program() {
        return this.program;
    }

    LumenShaderStage stage() {
        return this.stage;
    }

    LumenTokenEdits edits() {
        return this.edits;
    }

    String stageName() {
        return this.stageName;
    }

    boolean isVertex() {
        return this.stage == LumenShaderStage.VERTEX;
    }

    boolean isFragment() {
        return this.stage == LumenShaderStage.FRAGMENT;
    }

    boolean isTessellation() {
        return this.stage == LumenShaderStage.TESS_CONTROL || this.stage == LumenShaderStage.TESS_EVALUATION;
    }

    boolean isCompute() {
        return this.stage == LumenShaderStage.COMPUTE;
    }

    boolean wrapsMain() {
        return (isVertex() || isFragment()) && !this.program.source().isCompute();
    }

    boolean runsHook(LumenShaderHook hook) {
        boolean hookPointExists = hook != LumenShaderHook.SURFACE || this.program.usesSurface();
        return wrapsMain() && hook.isVertexStage() == isVertex() && hookPointExists;
    }

    boolean appliesFixedFunctionAlphaTest() {
        return isFragment() && this.program.replacesVanillaGeometryShader() && this.program.isAlphaTested()
                && this.isCompatibilityProfile && this.writtenFragData.contains(ALPHA_TESTED_OUTPUT_LOCATION);
    }

    void warn(String message) {
        String warning = qualified(message);
        if (!this.program.warnings().contains(warning)) {
            this.program.warnings().add(warning);
        }
    }

    int failAt(int tokenIndex, String message) {
        fail(message);
        return this.edits.markRewritten(tokenIndex);
    }

    void fail(String message) {
        if (this.errors.contains(message)) {
            return;
        }
        this.errors.add(message);
        this.program.warnings().add(qualified(message));
        this.program.errors().add(qualified(message));
    }

    List<String> errors() {
        return this.errors;
    }

    List<String> extensions() {
        return this.extensions;
    }

    Map<String, String> adapters() {
        return this.adapters;
    }

    Map<String, String> renames() {
        return this.renames;
    }

    Set<String> declaredNames() {
        return this.declaredNames;
    }

    Set<String> declaredOutputs() {
        return this.declaredOutputs;
    }

    Map<String, String> declaredOutputTypes() {
        return this.declaredOutputTypes;
    }

    Set<Integer> writtenFragData() {
        return this.writtenFragData;
    }

    int packVersion() {
        return this.packVersion;
    }

    boolean isCompatibilityProfile() {
        return this.isCompatibilityProfile;
    }

    void recordPackVersion(int version, boolean isCompatibilityProfile) {
        this.packVersion = version;
        this.isCompatibilityProfile = isCompatibilityProfile;
    }

    boolean needsVersion430() {
        return this.needsVersion430;
    }

    void requireVersion430() {
        this.needsVersion430 = true;
    }

    boolean declaresTextureSampler() {
        return this.declaresTextureSampler;
    }

    void recordTextureSamplerDeclaration() {
        this.declaresTextureSampler = true;
    }

    boolean hasMainDefinition() {
        return this.hasMainDefinition;
    }

    void recordMainDefinition() {
        this.hasMainDefinition = true;
    }

    boolean writesBackColor() {
        return this.writesBackColor;
    }

    void recordBackColorWrite() {
        this.writesBackColor = true;
    }

    boolean writesSecondaryColor() {
        return this.writesSecondaryColor;
    }

    void recordSecondaryColorWrite() {
        this.writesSecondaryColor = true;
    }

    boolean hasReplacedAlbedo() {
        return this.albedoReplacementCount > 0;
    }

    void recordAlbedoReplacement() {
        this.albedoReplacementCount++;
    }

    private String qualified(String message) {
        return this.stageName + ": " + message;
    }
}
