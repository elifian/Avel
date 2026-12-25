//#file-if MC < 26.3
package dev.elifian.avel.common.runtime.frame;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderTarget;
import dev.elifian.chaoslib.common.engine.gpu.gl.ChaosGlInterop;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import org.jetbrains.annotations.Nullable;

public final class AvelMainTargetRedirect {
    private final AvelFrameState frameState;
    private final Supplier<@Nullable ChaosGpuRenderTarget> gbuffers;

    /** @param gbuffers the target vanilla draws go into while gbuffers draw, or null when the plan has none */
    public AvelMainTargetRedirect(AvelFrameState frameState, Supplier<@Nullable ChaosGpuRenderTarget> gbuffers) {
        this.frameState = frameState;
        this.gbuffers = gbuffers;
    }

    public boolean redirectToGbuffers() {
        if (!this.frameState.isDrawingGbuffers()) return false;
        ChaosGpuRenderTarget target = this.gbuffers.get();
        if (target == null) return false;
        ChaosGlInterop.bindFramebuffer(ChaosGlInterop.id(target));
        int[] region = this.frameState.regionRect();
        if (region == null) RenderSystem.viewport(0, 0, target.width(), target.height());
        else RenderSystem.viewport(region[0], region[1], region[2], region[3]);
        return true;
    }

    public void restoreMainTarget() {
        if (!redirectToGbuffers()) Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
    }
}
