//#file-if MC >= 1.21.1 && MC < 26.3
package dev.elifian.avel.common.mixin.compat.flywheel;

import dev.elifian.avel.common.compat.flywheel.AvelFlywheelBackend;
import dev.elifian.avel.common.compat.flywheel.AvelFlywheelShadowSource;
import dev.engine_room.flywheel.backend.engine.MaterialRenderState;
import dev.engine_room.flywheel.backend.engine.TextureBinder;
import dev.engine_room.flywheel.backend.engine.instancing.InstancedDraw;
import dev.engine_room.flywheel.backend.engine.instancing.InstancedDrawManager;
import dev.engine_room.flywheel.backend.engine.instancing.InstancedLight;
import dev.engine_room.flywheel.backend.engine.uniform.Uniforms;
import dev.engine_room.flywheel.backend.gl.GlStateTracker;
import dev.engine_room.flywheel.backend.gl.array.GlVertexArray;
import java.util.List;
import org.joml.Matrix4fc;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = InstancedDrawManager.class, remap = false)
abstract class InstancedDrawManagerMixin implements AvelFlywheelShadowSource {
    @Shadow
    @Final
    private List<InstancedDraw> draws;

    @Shadow
    @Final
    private GlVertexArray vao;

    @Shadow
    @Final
    private InstancedLight light;

    @Shadow
    private void submitDraws() {
        throw new AssertionError();
    }

    @Override
    public void avel$drawShadowCasters(Matrix4fc cullViewProjection) {
        if (this.draws.isEmpty()) return;
        try (GlStateTracker.State state = GlStateTracker.getRestoreState()) {
            Uniforms.bindAll();
            this.vao.bindForDraw();
            TextureBinder.bindLightAndOverlay();
            this.light.bind();
            submitDraws();
            MaterialRenderState.reset();
            TextureBinder.resetLightAndOverlay();
        }
    }

    @Inject(method = "delete", at = @At("HEAD"), require = 0, remap = false)
    private void avel$forgetShadowSource(CallbackInfo info) {
        AvelFlywheelBackend.forgetShadowSource(this);
    }
}
