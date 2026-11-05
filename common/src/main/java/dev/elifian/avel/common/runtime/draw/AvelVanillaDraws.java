package dev.elifian.avel.common.runtime.draw;

import dev.elifian.avel.common.api.shader.AvelModProgram;
import dev.elifian.avel.common.api.shader.AvelProgramFamily;
import dev.elifian.avel.common.api.shader.AvelShaderInjection;
import dev.elifian.avel.common.pack.program.AvelProgramKind;
import dev.elifian.avel.common.pack.properties.directive.AvelAlphaTest;
import dev.elifian.avel.common.pack.properties.directive.AvelParticleOrdering;
import dev.elifian.avel.common.runtime.control.override.AvelFamilyInjections;
import dev.elifian.avel.common.runtime.draw.AvelVanillaShader.Draw;
import dev.elifian.avel.common.runtime.draw.AvelVanillaShader.DrawPass;
import dev.elifian.avel.common.runtime.frame.AvelFrameState;
import dev.elifian.avel.common.runtime.material.id.AvelVanillaShaderMap;
import dev.elifian.avel.common.runtime.pack.AvelShaderWarmup;
import dev.elifian.avel.common.runtime.program.AvelProgram;
import dev.elifian.avel.common.runtime.program.AvelProgramLibrary;
import dev.elifian.avel.common.world.AvelWorldPhase;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

final class AvelVanillaDraws {
    private static final String UV0_ATTRIBUTE = "UV0";
    private static final String LIGHTMAP_ATTRIBUTE = "UV2";
    private static final String NORMAL_ATTRIBUTE = "Normal";
    private static final String POSITION_ATTRIBUTE = "Position";
    private static final char NAMESPACE_SEPARATOR = ':';
    private static final Set<AvelWorldPhase> GBUFFERS_PHASES = gbuffersPhases();
    private static final Set<AvelWorldPhase> SHADOW_PHASES = EnumSet.of(AvelWorldPhase.TERRAIN_OPAQUE, AvelWorldPhase.ENTITIES, AvelWorldPhase.BLOCK_ENTITIES, AvelWorldPhase.TERRAIN_TRANSLUCENT);

    private final AvelProgramLibrary library;
    private final AvelFrameState frameState;
    private final AvelFamilyInjections familyInjections;

    AvelVanillaDraws(AvelProgramLibrary library, AvelFrameState frameState, AvelFamilyInjections familyInjections) {
        this.library = library;
        this.frameState = frameState;
        this.familyInjections = familyInjections;
    }

    Draw drawFor(String shaderName, AvelVanillaShader shader) {
        AvelWorldPhase phase = this.frameState.geometryPhase();
        if (phase == null) return Draw.KEEP_VANILLA;
        return cachedDraw(shaderName, shader, phase, drawPass());
    }

    void collectCompilations(String shaderName, AvelVanillaShader shader, AvelShaderWarmup.Builder warmup) {
        for (AvelWorldPhase phase : GBUFFERS_PHASES) {
            collectCompilation(shaderName, shader, phase, gbuffersDrawPass(phase), warmup);
        }
        for (AvelWorldPhase phase : SHADOW_PHASES) {
            collectCompilation(shaderName, shader, phase, DrawPass.SHADOW, warmup);
        }
    }

    static List<AvelShaderInjection> withInjections(List<AvelShaderInjection> first, List<AvelShaderInjection> second) {
        if (first.isEmpty()) return second;
        List<AvelShaderInjection> combined = new ArrayList<>(first);
        combined.addAll(second);
        return combined;
    }

    private Draw cachedDraw(String shaderName, AvelVanillaShader shader, AvelWorldPhase phase, DrawPass drawPass) {
        Draw draw = shader.draw(phase, drawPass, this.familyInjections.selectionVersion());
        if (draw == null) {
            draw = resolveDraw(shaderName, shader, phase, drawPass);
            shader.rememberDraw(phase, drawPass, draw);
        }
        return draw;
    }

    private void collectCompilation(String shaderName, AvelVanillaShader shader, AvelWorldPhase phase, DrawPass drawPass, AvelShaderWarmup.Builder warmup) {
        Draw draw = cachedDraw(shaderName, shader, phase, drawPass);
        if (draw.keepsVanilla()) return;
        AvelProgramFamily family = AvelVanillaShaderMap.family(requestedKind(shaderName, shader, phase, drawPass));
        boolean isShadowPass = drawPass == DrawPass.SHADOW;
        boolean isAlphaTested = draw.alphaTest().canDiscard();
        for (List<AvelShaderInjection> familyInjected : this.familyInjections.selections(family, isShadowPass)) {
            AvelProgram program = this.library.program(draw.kind(), withShaderInjections(shader, familyInjected));
            if (this.familyInjections.isActiveSelection(family, isShadowPass, familyInjected)) {
                warmup.addDraw(program, shader.layout(), isAlphaTested);
            } else {
                warmup.addDeferredDraw(program, shader.layout(), isAlphaTested);
            }
        }
    }

    private DrawPass drawPass() {
        if (this.frameState.isShadowPass()) return DrawPass.SHADOW;
        boolean areParticlesTranslucent = this.frameState.haveDeferredPassesRun() && this.library.particleOrdering() == AvelParticleOrdering.MIXED;
        return areParticlesTranslucent ? DrawPass.GBUFFERS_AFTER_DEFERRED : DrawPass.GBUFFERS;
    }

    private DrawPass gbuffersDrawPass(AvelWorldPhase phase) {
        boolean isAfterDeferred = phase.ordinal() > AvelWorldPhase.DEFERRED.ordinal();
        boolean areParticlesTranslucent = isAfterDeferred && this.library.particleOrdering() == AvelParticleOrdering.MIXED;
        return areParticlesTranslucent ? DrawPass.GBUFFERS_AFTER_DEFERRED : DrawPass.GBUFFERS;
    }

    private static Set<AvelWorldPhase> gbuffersPhases() {
        Set<AvelWorldPhase> phases = EnumSet.range(AvelWorldPhase.SKY, AvelWorldPhase.HAND_TRANSLUCENT);
        phases.remove(AvelWorldPhase.DEFERRED);
        return phases;
    }

    private Draw resolveDraw(String shaderName, AvelVanillaShader shader, AvelWorldPhase phase, DrawPass drawPass) {
        boolean isShadowPass = drawPass == DrawPass.SHADOW;
        AvelProgramKind requestedKind = requestedKind(shaderName, shader, phase, drawPass);
        AvelProgramKind kind = requestedKind;
        if (kind != null && isShadowPass) kind = AvelVanillaShaderMap.shadowKind(kind);
        if (kind == null || this.library.resolve(kind) == null) return Draw.KEEP_VANILLA;
        AvelProgramFamily family = AvelVanillaShaderMap.family(requestedKind);
        List<AvelShaderInjection> familyInjected = this.familyInjections.get(family, isShadowPass);
        List<AvelShaderInjection> injections = withShaderInjections(shader, familyInjected);
        AvelModProgram modProgram = shader.modProgram();
        AvelProgram program = modProgram == null || isShadowPass ? null : this.library.packAddonProgram(modProgram.stem(), injections);
        if (program == null) program = this.library.program(kind, injections);
        if (program == null) return Draw.KEEP_VANILLA;
        AvelAlphaTest alphaTest = program.alphaTest();
        if (alphaTest == null) alphaTest = AvelVanillaShaderMap.alphaTest(shaderName, phase, isShadowPass);
        boolean writesShadowDepth = isShadowPass && shader.providedFamily() == null && AvelVanillaShaderMap.kind(shaderName, phase) == null;
        return new Draw(kind, program, alphaTest, writesShadowDepth);
    }

    private AvelProgramKind requestedKind(String shaderName, AvelVanillaShader shader, AvelWorldPhase phase, DrawPass drawPass) {
        AvelProgramFamily family = shader.providedFamily();
        AvelProgramKind kind = family != null ? AvelVanillaShaderMap.kind(family, phase) : AvelVanillaShaderMap.kind(shaderName, phase);
        if (kind == null && drawPass != DrawPass.SHADOW && drawsModModel(shaderName, shader)) kind = AvelVanillaShaderMap.modModelKind(phase);
        if (kind == null && drawPass == DrawPass.SHADOW && castsModShadow(shaderName, shader, phase)) {
            return AvelProgramKind.GBUFFERS_ENTITIES;
        }
        boolean isParticleDrawAfterDeferred = kind == AvelProgramKind.GBUFFERS_PARTICLES && drawPass == DrawPass.GBUFFERS_AFTER_DEFERRED;
        return isParticleDrawAfterDeferred ? AvelProgramKind.GBUFFERS_PARTICLES_TRANSLUCENT : kind;
    }

    private static boolean castsModShadow(String shaderName, AvelVanillaShader shader, AvelWorldPhase phase) {
        boolean isEntityPhase = phase == AvelWorldPhase.ENTITIES || phase == AvelWorldPhase.BLOCK_ENTITIES;
        List<String> attributes = shader.layout().attributes();
        return isEntityPhase && shaderName.indexOf(NAMESPACE_SEPARATOR) >= 0 && attributes.contains(POSITION_ATTRIBUTE) && attributes.contains(UV0_ATTRIBUTE);
    }

    private static boolean drawsModModel(String shaderName, AvelVanillaShader shader) {
        List<String> attributes = shader.layout().attributes();
        return shaderName.indexOf(NAMESPACE_SEPARATOR) >= 0 && attributes.contains(POSITION_ATTRIBUTE) && attributes.contains(UV0_ATTRIBUTE) && attributes.contains(LIGHTMAP_ATTRIBUTE) && attributes.contains(NORMAL_ATTRIBUTE);
    }

    private static List<AvelShaderInjection> withShaderInjections(AvelVanillaShader shader, List<AvelShaderInjection> familyInjected) {
        return withInjections(shader.shaderInjections(), familyInjected);
    }
}
