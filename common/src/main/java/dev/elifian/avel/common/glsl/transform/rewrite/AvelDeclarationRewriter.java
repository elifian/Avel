package dev.elifian.avel.common.glsl.transform.rewrite;

import dev.elifian.avel.common.glsl.transform.AvelGlslTransformer;
import dev.elifian.avel.common.glsl.transform.AvelProgramState;
import dev.elifian.avel.common.glsl.transform.AvelStageContext;
import dev.elifian.avel.common.glsl.transform.AvelStagePrelude;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslDeclarations.Declarator;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslDeclarations.ParsedStatement;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslDeclarations;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslLexer;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslTypes;
import dev.elifian.avel.common.glsl.transform.parse.AvelTokenEdits;
import dev.elifian.avel.common.pack.program.AvelAddonPrograms;
import dev.elifian.avel.common.runtime.uniform.AvelFrameLayout;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public final class AvelDeclarationRewriter {
    private static final int FIRST_OUTPUT_LOCATION = 0;
    private static final int NO_EXPLICIT_LOCATION = -1;
    private static final String MAIN_FUNCTION = "main";
    private static final String PACK_TEXTURE_SAMPLER = "texture";
    private static final String MAIN_TEXTURE_SAMPLER = "gtexture";
    private static final String ENTITY_COLOR_UNIFORM = "entityColor";

    private final AvelStageContext stage;
    private final AvelTokenEdits edits;
    private final AvelProgramState program;
    private final AvelLayoutAdapter layoutAdapter;
    private final Set<String> topLevelNames = new LinkedHashSet<>();
    private final List<ParsedStatement> unlocatedOutputs = new ArrayList<>();

    private AvelDeclarationRewriter(AvelStageContext stage) {
        this.stage = stage;
        this.edits = stage.edits();
        this.program = stage.program();
        this.layoutAdapter = new AvelLayoutAdapter(stage);
    }

    public static void rewrite(AvelStageContext stage) {
        new AvelDeclarationRewriter(stage).rewriteTopLevelDeclarations();
    }

    private void rewriteTopLevelDeclarations() {
        for (ParsedStatement parsed : AvelGlslDeclarations.parse(this.edits.tokens())) {
            this.layoutAdapter.adaptToGpu(parsed);
            switch (parsed.kind()) {
                case FUNCTION -> rewriteFunction(parsed);
                case DECLARATION -> rewriteVariableDeclaration(parsed);
                case OTHER -> {
                }
            }
        }
        locateOutputs();
        this.stage.declaredNames().addAll(this.topLevelNames);
        renameCollidingSymbols();
    }

    private void rewriteFunction(ParsedStatement parsed) {
        int nameIndex = parsed.functionNameIndex();
        String name = this.edits.token(nameIndex).text();
        if (!name.equals(MAIN_FUNCTION)) {
            this.topLevelNames.add(name);
            return;
        }
        if (this.stage.wrapsMain()) {
            this.edits.replaceToken(nameIndex, AvelGlslTransformer.PACK_MAIN);
        }
        if (parsed.isDefinition()) {
            this.stage.recordMainDefinition();
        }
    }

    private void rewriteVariableDeclaration(ParsedStatement parsed) {
        if (parsed.hasQualifier("uniform")) {
            rewriteUniform(parsed);
            return;
        }
        AvelConstantOverrides.apply(this.stage, parsed);
        Set<String> removedAttributes = Set.of();
        boolean isInput = parsed.hasQualifier("in") || parsed.hasQualifier("attribute");
        if (this.stage.isVertex() && isInput) {
            removedAttributes = removeLayoutSuppliedAttributes(parsed);
        } else if (isInput || parsed.hasQualifier("varying")) {
            warnAboutAttributesOutsideVertexStage(parsed);
        }
        if (this.stage.isFragment() && parsed.hasQualifier("out")) {
            recordFragmentOutputs(parsed);
        }
        for (Declarator declarator : parsed.declarators()) {
            if (!removedAttributes.contains(declarator.name())) {
                this.topLevelNames.add(declarator.name());
            }
        }
    }

    private void warnAboutAttributesOutsideVertexStage(ParsedStatement parsed) {
        for (Declarator declarator : parsed.declarators()) {
            if (AvelPackAttributes.isSuppliedByVertexLayout(declarator.name())) {
                this.stage.warn("vertex attribute " + declarator.name() + " is only available in the vertex stage");
            }
        }
    }

    private void recordFragmentOutputs(ParsedStatement parsed) {
        int location = parsed.hasLayout() ? AvelGlslDeclarations.layoutIntegerValue(this.edits.tokens(), parsed.layoutFrom(), parsed.layoutTo(), "location") : NO_EXPLICIT_LOCATION;
        if (location < FIRST_OUTPUT_LOCATION) {
            this.unlocatedOutputs.add(parsed);
            return;
        }
        for (Declarator declarator : parsed.declarators()) {
            this.program.outputs().put(declarator.name(), location++);
            recordDeclaredOutput(declarator.name(), parsed.type());
        }
    }

    private void recordDeclaredOutput(String name, String type) {
        this.stage.declaredOutputs().add(name);
        this.stage.declaredOutputTypes().put(name, type);
    }

    private void rewriteUniform(ParsedStatement parsed) {
        if (AvelGlslTypes.isOpaque(parsed.type())) {
            recordSamplers(parsed);
            return;
        }
        List<Declarator> keptDeclarators = new ArrayList<>();
        boolean isChanged = false;
        for (Declarator declarator : parsed.declarators()) {
            isChanged |= remapUniform(parsed.type() + declarator.arraySuffix(), declarator, keptDeclarators);
        }
        if (isChanged) {
            rewriteDeclaration(parsed, keptDeclarators);
        }
    }

    private void recordSamplers(ParsedStatement parsed) {
        if (AvelGlslTypes.isImage(parsed.type())) {
            this.stage.requireVersion430();
        }
        for (Declarator declarator : parsed.declarators()) {
            if (declarator.name().equals(PACK_TEXTURE_SAMPLER)) {
                this.stage.recordTextureSamplerDeclaration();
                this.program.samplerTypes().put(MAIN_TEXTURE_SAMPLER, parsed.type());
            } else {
                this.program.samplerTypes().put(declarator.name(), parsed.type());
            }
        }
    }

    private boolean remapUniform(String packType, Declarator declarator, List<Declarator> keptDeclarators) {
        String name = declarator.name();
        if (isForwardedEntityColor(name)) {
            readForwardedEntityColor(packType, declarator, keptDeclarators);
            return true;
        }
        String addonName = this.program.source().id().addonName();
        String addonMember = addonName == null ? null : AvelAddonPrograms.drawProjectionMember(addonName, name);
        boolean isCustomUniform = this.program.customUniforms().containsKey(name);
        String overriddenFrameMember = addonMember != null ? addonMember : isCustomUniform ? null : frameMemberReadInstead(name);
        if (overriddenFrameMember != null) {
            readFrameMemberInstead(packType, declarator, overriddenFrameMember, keptDeclarators);
            return true;
        }
        BlockMember blockMember = blockMemberNamed(name);
        if (blockMember == null) {
            keptDeclarators.add(declarator);
            this.program.unknownUniforms().add(name);
            return false;
        }
        if (!packType.equals(blockMember.type())) {
            adaptBlockMember(packType, declarator, blockMember, keptDeclarators);
        }
        return true;
    }

    private boolean isForwardedEntityColor(String name) {
        return name.equals(ENTITY_COLOR_UNIFORM) && this.program.forwardsEntityColor() && (this.stage.isVertex() || this.stage.isFragment());
    }

    private void readForwardedEntityColor(String packType, Declarator declarator, List<Declarator> keptDeclarators) {
        String adapter = AvelGlslTypes.convertUniform("vec4", packType, AvelStagePrelude.ENTITY_COLOR);
        if (adapter != null) {
            this.stage.adapters().put(declarator.name(), adapter);
            return;
        }
        keptDeclarators.add(declarator);
        this.program.unknownUniforms().add(declarator.name());
    }

    private String frameMemberReadInstead(String name) {
        if (this.program.drawsForeignGeometryWithBaseProgram()) {
            String drawMember = AvelFrameLayout.foreignGeometryOverridable(name);
            if (drawMember != null) {
                return drawMember;
            }
        }
        if (this.program.readsSceneDepth()) {
            String sceneMember = AvelFrameLayout.sceneDepthOverridable(name);
            if (sceneMember != null) {
                return sceneMember;
            }
        }
        String skyProgramMember = AvelFrameLayout.skyProgramOverridable(name);
        boolean readsSkySun = skyProgramMember != null && this.program.shadesSkyOrScreen();
        return readsSkySun ? skyProgramMember : AvelFrameLayout.overridable(name);
    }

    private void readFrameMemberInstead(String packType, Declarator declarator, String frameMember, List<Declarator> keptDeclarators) {
        String frameMemberType = AvelGlslTypes.frameMemberType(frameMember);
        String adapter = AvelGlslTypes.convertUniform(frameMemberType, packType, frameMember);
        if (adapter != null) {
            this.stage.adapters().put(declarator.name(), adapter);
            return;
        }
        keptDeclarators.add(declarator);
        this.program.unknownUniforms().add(declarator.name());
    }

    private BlockMember blockMemberNamed(String name) {
        String frameMemberType = AvelGlslTypes.frameMemberType(name);
        if (frameMemberType != null) {
            return new BlockMember(AvelFrameLayout.BLOCK_NAME, frameMemberType);
        }
        String customType = this.program.customUniforms().get(name);
        return customType == null ? null : new BlockMember(AvelGlslTransformer.CUSTOM_BLOCK_NAME, customType);
    }

    private void adaptBlockMember(String packType, Declarator declarator, BlockMember blockMember, List<Declarator> keptDeclarators) {
        String name = declarator.name();
        String packUniform = "uniform " + packType + " " + name;
        String adapter = AvelGlslTypes.convertUniform(blockMember.type(), packType, name);
        if (adapter != null) {
            this.stage.adapters().put(name, adapter);
            this.stage.warn(packUniform + " reads " + blockMember.blockName() + " " + blockMember.type() + " " + name + " as " + adapter);
            return;
        }
        String renamed = AvelGlslTransformer.RENAMED_PREFIX + name;
        this.stage.renames().put(name, renamed);
        keptDeclarators.add(declarator);
        this.stage.warn(packUniform + " is incompatible with " + blockMember.blockName() + " " + blockMember.type() + "; kept as plain uniform " + renamed);
    }

    private Set<String> removeLayoutSuppliedAttributes(ParsedStatement parsed) {
        List<Declarator> keptDeclarators = new ArrayList<>();
        Set<String> removedNames = new HashSet<>();
        for (Declarator declarator : parsed.declarators()) {
            AvelPackAttributes.Attribute attribute = AvelPackAttributes.find(declarator.name());
            if (attribute == null) {
                keptDeclarators.add(declarator);
                continue;
            }
            removedNames.add(declarator.name());
            readAttributeFromLayout(parsed.type() + declarator.arraySuffix(), declarator.name(), attribute);
        }
        if (!removedNames.isEmpty()) {
            rewriteDeclaration(parsed, keptDeclarators);
        }
        return removedNames;
    }

    private void readAttributeFromLayout(String packType, String name, AvelPackAttributes.Attribute attribute) {
        String adapter = AvelGlslTypes.convertAttribute(attribute.type(), packType, attribute.expression());
        if (adapter == null) {
            this.stage.warn("attribute " + packType + " " + name + " cannot be built from " + attribute.type());
            adapter = attribute.expression();
        }
        this.stage.adapters().put(name, adapter);
    }

    private void rewriteDeclaration(ParsedStatement parsed, List<Declarator> keptDeclarators) {
        int from = parsed.statement().from();
        int to = parsed.statement().to();
        if (keptDeclarators.isEmpty()) {
            this.edits.replaceKeepingLineCount(from, to, "");
            return;
        }
        StringBuilder declaration = new StringBuilder(this.edits.replacedText(from, parsed.prefixEnd() + 1));
        declaration.append(' ');
        for (int i = 0; i < keptDeclarators.size(); i++) {
            Declarator declarator = keptDeclarators.get(i);
            if (i > 0) {
                declaration.append(", ");
            }
            declaration.append(this.stage.renames().getOrDefault(declarator.name(), declarator.name()));
            declaration.append(sourceText(declarator.nameIndex() + 1, declarator.to() + 1));
        }
        declaration.append(';');
        String coreDeclaration = declaration.toString().replace("attribute ", "in ").replace("varying ", "in ");
        this.edits.replaceKeepingLineCount(from, to, coreDeclaration);
    }

    private String sourceText(int from, int toExclusive) {
        return AvelGlslLexer.text(this.edits.tokens(), from, toExclusive);
    }

    private void locateOutputs() {
        Set<Integer> usedLocations = new HashSet<>(this.program.outputs().values());
        int nextLocation = FIRST_OUTPUT_LOCATION;
        for (ParsedStatement parsed : this.unlocatedOutputs) {
            if (parsed.declarators().size() != 1) {
                this.stage.warn("fragment output declaration with several names has no layout(location); left " + "unlocated");
                continue;
            }
            while (usedLocations.contains(nextLocation)) {
                nextLocation++;
            }
            usedLocations.add(nextLocation);
            String name = parsed.declarators().get(0).name();
            this.program.outputs().put(name, nextLocation);
            recordDeclaredOutput(name, parsed.type());
            this.edits.insertBefore(parsed.statement().from(), this.program.outputLocationQualifier(nextLocation));
        }
    }

    private void renameCollidingSymbols() {
        for (String name : this.topLevelNames) {
            String collidesWith = collisionOf(name);
            if (collidesWith == null) continue;
            String renamed = AvelGlslTransformer.RENAMED_PREFIX + name;
            this.stage.renames().put(name, renamed);
            this.stage.warn("pack symbol " + name + " collides with " + collidesWith + "; renamed to " + renamed);
        }
    }

    private String collisionOf(String name) {
        if (AvelFrameLayout.contains(name) || this.program.customUniforms().containsKey(name)) {
            return "a uniform block member";
        }
        return this.program.layoutDeclaresAttribute(name) ? "a vertex layout attribute" : null;
    }

    private record BlockMember(String blockName, String type) {
    }
}
