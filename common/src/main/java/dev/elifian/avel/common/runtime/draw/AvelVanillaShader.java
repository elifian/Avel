package dev.elifian.avel.common.runtime.draw;

import dev.elifian.avel.common.api.shader.AvelModProgram;
import dev.elifian.avel.common.api.shader.AvelProgramFamily;
import dev.elifian.avel.common.api.shader.AvelShaderInjection;
import dev.elifian.avel.common.avsl.compile.AvslCoreShader;
import dev.elifian.avel.common.glsl.layout.AvelVertexLayout;
import dev.elifian.avel.common.pack.program.AvelDimension;
import dev.elifian.avel.common.pack.program.AvelProgramKind;
import dev.elifian.avel.common.pack.properties.directive.AvelAlphaTest;
import dev.elifian.avel.common.runtime.pass.AvelRenderStage;
import dev.elifian.avel.common.runtime.program.AvelProgram;
import dev.elifian.avel.common.world.AvelWorldPhase;
import java.util.Arrays;
import java.util.List;

public final class AvelVanillaShader {
    static final AvelRenderStage PHASE_RENDER_STAGE = null;
    private static final int DRAW_PASS_COUNT = DrawPass.values().length;

    private final Object owner;
    private final AvelDimension dimension;
    private final AvelProgramFamily providedFamily;
    private final AvelModProgram modProgram;
    private final List<AvelShaderInjection> shaderInjections;
    private final AvelRenderStage fixedRenderStage;
    private final AvelVertexLayout layout;
    private final Draw[] drawsByPhaseAndPass = new Draw[AvelWorldPhase.values().length * DRAW_PASS_COUNT];
    private int injectionSelectionVersion;

    AvelVanillaShader(Object owner, AvelDimension dimension, AvelProgramFamily providedFamily, AvelModProgram modProgram, List<AvelShaderInjection> shaderInjections, AvelRenderStage fixedRenderStage, AvelVertexLayout layout) {
        this.owner = owner;
        this.dimension = dimension;
        this.providedFamily = providedFamily;
        this.modProgram = modProgram;
        this.shaderInjections = shaderInjections;
        this.fixedRenderStage = fixedRenderStage;
        this.layout = layout;
    }

    boolean isCurrentFor(Object binding, AvelDimension activeDimension) {
        return this.owner == binding && this.dimension == activeDimension;
    }

    AvelProgramFamily providedFamily() {
        return this.providedFamily;
    }

    AvelModProgram modProgram() {
        return this.modProgram;
    }

    List<AvelShaderInjection> shaderInjections() {
        return this.shaderInjections;
    }

    AvelVertexLayout layout() {
        return this.layout;
    }

    AvelRenderStage renderStage(AvelRenderStage phaseRenderStage) {
        return this.fixedRenderStage != PHASE_RENDER_STAGE ? this.fixedRenderStage : phaseRenderStage;
    }

    Draw draw(AvelWorldPhase phase, DrawPass pass, int currentInjectionSelectionVersion) {
        if (this.injectionSelectionVersion != currentInjectionSelectionVersion) {
            Arrays.fill(this.drawsByPhaseAndPass, null);
            this.injectionSelectionVersion = currentInjectionSelectionVersion;
        }
        return this.drawsByPhaseAndPass[drawIndex(phase, pass)];
    }

    void rememberDraw(AvelWorldPhase phase, DrawPass pass, Draw draw) {
        this.drawsByPhaseAndPass[drawIndex(phase, pass)] = draw;
    }

    private static int drawIndex(AvelWorldPhase phase, DrawPass pass) {
        return phase.ordinal() * DRAW_PASS_COUNT + pass.ordinal();
    }

    enum DrawPass {
        GBUFFERS, GBUFFERS_AFTER_DEFERRED, SHADOW
    }

    record Draw(AvelProgramKind kind, AvelProgram program, AvelAlphaTest alphaTest, boolean writesShadowDepth) {
        static final Draw KEEP_VANILLA = new Draw(null, null, null, false);

        boolean keepsVanilla() {
            return this.program == null;
        }
    }

    //#if MC < 26.3
    public interface Holder {
        AvelVanillaShader avel$vanillaShader();

        void avel$setVanillaShader(AvelVanillaShader shader);

        AvslCoreShader avel$coreShader();
    }
    //#endif
}
