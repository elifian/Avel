package dev.elifian.chaoslumen.common.glsl.transform.rewrite;

import dev.elifian.chaoslumen.common.glsl.transform.LumenGlslTransformer;
import dev.elifian.chaoslumen.common.glsl.transform.LumenProgramState;
import dev.elifian.chaoslumen.common.glsl.transform.LumenStageContext;
import dev.elifian.chaoslumen.common.glsl.transform.LumenStagePrelude;
import dev.elifian.chaoslumen.common.glsl.transform.parse.LumenGlslDeclarations.Declarator;
import dev.elifian.chaoslumen.common.glsl.transform.parse.LumenGlslDeclarations.ParsedStatement;
import dev.elifian.chaoslumen.common.glsl.transform.parse.LumenGlslDeclarations;
import dev.elifian.chaoslumen.common.glsl.transform.parse.LumenGlslLexer;
import dev.elifian.chaoslumen.common.glsl.transform.parse.LumenGlslTypes;
import dev.elifian.chaoslumen.common.glsl.transform.parse.LumenTokenEdits;
import dev.elifian.chaoslumen.common.pack.program.LumenAddonPrograms;
import dev.elifian.chaoslumen.common.runtime.uniform.LumenFrameLayout;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public final class LumenDeclarationRewriter {
    private static final int FIRST_OUTPUT_LOCATION = 0;
    private static final int NO_EXPLICIT_LOCATION = -1;
    private static final String MAIN_FUNCTION = "main";
    private static final String PACK_TEXTURE_SAMPLER = "texture";
    private static final String MAIN_TEXTURE_SAMPLER = "gtexture";
    private static final String ENTITY_COLOR_UNIFORM = "entityColor";

    private final LumenStageContext stage;
    private final LumenTokenEdits edits;
    private final LumenProgramState program;
    private final LumenLayoutAdapter layoutAdapter;
    private final Set<String> topLevelNames = new LinkedHashSet<>();
    private final List<ParsedStatement> unlocatedOutputs = new ArrayList<>();

    private LumenDeclarationRewriter(LumenStageContext stage) {
        this.stage = stage;
        this.edits = stage.edits();
        this.program = stage.program();
        this.layoutAdapter = new LumenLayoutAdapter(stage);
    }

    public static void rewrite(LumenStageContext stage) {
        new LumenDeclarationRewriter(stage).rewriteTopLevelDeclarations();
    }

    private void rewriteTopLevelDeclarations() {
        for (ParsedStatement parsed : LumenGlslDeclarations.parse(this.edits.tokens())) {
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
        renameSymbolsCollidingWithUniformBlocks();
    }

    private void rewriteFunction(ParsedStatement parsed) {
        int nameIndex = parsed.functionNameIndex();
        String name = this.edits.token(nameIndex).text();
        if (!name.equals(MAIN_FUNCTION)) {
            this.topLevelNames.add(name);
            return;
        }
        if (this.stage.wrapsMain()) {
            this.edits.replaceToken(nameIndex, LumenGlslTransformer.PACK_MAIN);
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
        LumenConstantOverrides.apply(this.stage, parsed);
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
            if (LumenPackAttributes.isSuppliedByVertexLayout(declarator.name())) {
                this.stage.warn("vertex attribute " + declarator.name() + " is only available in the vertex stage");
            }
        }
    }

    private void recordFragmentOutputs(ParsedStatement parsed) {
        int location = parsed.hasLayout() ? LumenGlslDeclarations.layoutIntegerValue(this.edits.tokens(),
                parsed.layoutFrom(), parsed.layoutTo(), "location") : NO_EXPLICIT_LOCATION;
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
        if (LumenGlslTypes.isOpaque(parsed.type())) {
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
        if (LumenGlslTypes.isImage(parsed.type())) {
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
        String addonMember = addonName == null ? null : LumenAddonPrograms.drawProjectionMember(addonName, name);
        boolean isCustomUniform = this.program.customUniforms().containsKey(name);
        String overriddenFrameMember = addonMember != null ? addonMember
                : isCustomUniform ? null : frameMemberReadInstead(name);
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
        return name.equals(ENTITY_COLOR_UNIFORM) && this.program.forwardsEntityColor()
                && (this.stage.isVertex() || this.stage.isFragment());
    }

    private void readForwardedEntityColor(String packType, Declarator declarator, List<Declarator> keptDeclarators) {
        String adapter = LumenGlslTypes.convertUniform("vec4", packType, LumenStagePrelude.ENTITY_COLOR);
        if (adapter != null) {
            this.stage.adapters().put(declarator.name(), adapter);
            return;
        }
        keptDeclarators.add(declarator);
        this.program.unknownUniforms().add(declarator.name());
    }

    private String frameMemberReadInstead(String name) {
        if (this.program.drawsForeignGeometryWithBaseProgram()) {
            String drawMember = LumenFrameLayout.foreignGeometryOverridable(name);
            if (drawMember != null) {
                return drawMember;
            }
        }
        if (this.program.readsSceneDepth()) {
            String sceneMember = LumenFrameLayout.sceneDepthOverridable(name);
            if (sceneMember != null) {
                return sceneMember;
            }
        }
        String skyProgramMember = LumenFrameLayout.skyProgramOverridable(name);
        boolean readsSkySun = skyProgramMember != null && this.program.shadesSkyOrScreen();
        return readsSkySun ? skyProgramMember : LumenFrameLayout.overridable(name);
    }

    private void readFrameMemberInstead(String packType, Declarator declarator, String frameMember,
            List<Declarator> keptDeclarators) {
        String frameMemberType = LumenGlslTypes.frameMemberType(frameMember);
        String adapter = LumenGlslTypes.convertUniform(frameMemberType, packType, frameMember);
        if (adapter != null) {
            this.stage.adapters().put(declarator.name(), adapter);
            return;
        }
        keptDeclarators.add(declarator);
        this.program.unknownUniforms().add(declarator.name());
    }

    private BlockMember blockMemberNamed(String name) {
        String frameMemberType = LumenGlslTypes.frameMemberType(name);
        if (frameMemberType != null) {
            return new BlockMember(LumenFrameLayout.BLOCK_NAME, frameMemberType);
        }
        String customType = this.program.customUniforms().get(name);
        return customType == null ? null : new BlockMember(LumenGlslTransformer.CUSTOM_BLOCK_NAME, customType);
    }

    private void adaptBlockMember(String packType, Declarator declarator, BlockMember blockMember,
            List<Declarator> keptDeclarators) {
        String name = declarator.name();
        String packUniform = "uniform " + packType + " " + name;
        String adapter = LumenGlslTypes.convertUniform(blockMember.type(), packType, name);
        if (adapter != null) {
            this.stage.adapters().put(name, adapter);
            this.stage.warn(packUniform + " reads " + blockMember.blockName() + " " + blockMember.type() + " " + name
                    + " as " + adapter);
            return;
        }
        String renamed = LumenGlslTransformer.RENAMED_PREFIX + name;
        this.stage.renames().put(name, renamed);
        keptDeclarators.add(declarator);
        this.stage.warn(packUniform + " is incompatible with " + blockMember.blockName() + " " + blockMember.type()
                + "; kept as plain uniform " + renamed);
    }

    private Set<String> removeLayoutSuppliedAttributes(ParsedStatement parsed) {
        List<Declarator> keptDeclarators = new ArrayList<>();
        Set<String> removedNames = new HashSet<>();
        for (Declarator declarator : parsed.declarators()) {
            LumenPackAttributes.Attribute attribute = LumenPackAttributes.find(declarator.name());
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

    private void readAttributeFromLayout(String packType, String name, LumenPackAttributes.Attribute attribute) {
        String adapter = LumenGlslTypes.convertAttribute(attribute.type(), packType, attribute.expression());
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
        return LumenGlslLexer.text(this.edits.tokens(), from, toExclusive);
    }

    private void locateOutputs() {
        Set<Integer> usedLocations = new HashSet<>(this.program.outputs().values());
        int nextLocation = FIRST_OUTPUT_LOCATION;
        for (ParsedStatement parsed : this.unlocatedOutputs) {
            if (parsed.declarators().size() != 1) {
                this.stage.warn("fragment output declaration with several names has no layout(location); left "
                        + "unlocated");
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

    private void renameSymbolsCollidingWithUniformBlocks() {
        for (String name : this.topLevelNames) {
            if (!LumenFrameLayout.contains(name) && !this.program.customUniforms().containsKey(name)) {
                continue;
            }
            String renamed = LumenGlslTransformer.RENAMED_PREFIX + name;
            this.stage.renames().put(name, renamed);
            this.stage.warn("pack symbol " + name + " collides with a uniform block member; renamed to " + renamed);
        }
    }

    private record BlockMember(String blockName, String type) {
    }
}
