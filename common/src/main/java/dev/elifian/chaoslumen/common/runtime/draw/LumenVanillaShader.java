package dev.elifian.chaoslumen.common.runtime.draw;

import dev.elifian.chaoslumen.common.api.shader.LumenModProgram;
import dev.elifian.chaoslumen.common.api.shader.LumenProgramFamily;
import dev.elifian.chaoslumen.common.api.shader.LumenShaderInjection;
import dev.elifian.chaoslumen.common.glsl.layout.LumenVertexLayout;
import dev.elifian.chaoslumen.common.pack.program.LumenDimension;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramKind;
import dev.elifian.chaoslumen.common.pack.properties.directive.LumenAlphaTest;
import dev.elifian.chaoslumen.common.runtime.pass.LumenRenderStage;
import dev.elifian.chaoslumen.common.runtime.program.LumenProgram;
import dev.elifian.chaoslumen.common.world.LumenWorldPhase;
import java.util.Arrays;
import java.util.List;

public final class LumenVanillaShader {
    static final LumenRenderStage PHASE_RENDER_STAGE = null;
    private static final int DRAW_PASS_COUNT = DrawPass.values().length;

    private final LumenVanillaShaderBinding owner;
    private final LumenDimension dimension;
    private final LumenProgramFamily providedFamily;
    private final LumenModProgram modProgram;
    private final List<LumenShaderInjection> shaderInjections;
    private final LumenRenderStage fixedRenderStage;
    private final LumenVertexLayout layout;
    private final Draw[] drawsByPhaseAndPass = new Draw[LumenWorldPhase.values().length * DRAW_PASS_COUNT];
    private int injectionSelectionVersion;

    LumenVanillaShader(LumenVanillaShaderBinding owner, LumenDimension dimension, LumenProgramFamily providedFamily,
            LumenModProgram modProgram, List<LumenShaderInjection> shaderInjections,
            LumenRenderStage fixedRenderStage, LumenVertexLayout layout) {
        this.owner = owner;
        this.dimension = dimension;
        this.providedFamily = providedFamily;
        this.modProgram = modProgram;
        this.shaderInjections = shaderInjections;
        this.fixedRenderStage = fixedRenderStage;
        this.layout = layout;
    }

    boolean isCurrentFor(LumenVanillaShaderBinding binding, LumenDimension activeDimension) {
        return this.owner == binding && this.dimension == activeDimension;
    }

    LumenProgramFamily providedFamily() {
        return this.providedFamily;
    }

    LumenModProgram modProgram() {
        return this.modProgram;
    }

    List<LumenShaderInjection> shaderInjections() {
        return this.shaderInjections;
    }

    LumenVertexLayout layout() {
        return this.layout;
    }

    LumenRenderStage renderStage(LumenRenderStage phaseRenderStage) {
        return this.fixedRenderStage != PHASE_RENDER_STAGE ? this.fixedRenderStage : phaseRenderStage;
    }

    Draw draw(LumenWorldPhase phase, DrawPass pass, int currentInjectionSelectionVersion) {
        if (this.injectionSelectionVersion != currentInjectionSelectionVersion) {
            Arrays.fill(this.drawsByPhaseAndPass, null);
            this.injectionSelectionVersion = currentInjectionSelectionVersion;
        }
        return this.drawsByPhaseAndPass[drawIndex(phase, pass)];
    }

    void rememberDraw(LumenWorldPhase phase, DrawPass pass, Draw draw) {
        this.drawsByPhaseAndPass[drawIndex(phase, pass)] = draw;
    }

    private static int drawIndex(LumenWorldPhase phase, DrawPass pass) {
        return phase.ordinal() * DRAW_PASS_COUNT + pass.ordinal();
    }

    public interface Holder {
        LumenVanillaShader chaoslumen$vanillaShader();

        void chaoslumen$setVanillaShader(LumenVanillaShader shader);
    }

    enum DrawPass {
        GBUFFERS,
        GBUFFERS_AFTER_DEFERRED,
        SHADOW
    }

    record Draw(LumenProgramKind kind, LumenProgram program, LumenAlphaTest alphaTest, boolean writesShadowDepth) {
        static final Draw KEEP_VANILLA = new Draw(null, null, null, false);

        boolean keepsVanilla() {
            return this.program == null;
        }
    }
}
