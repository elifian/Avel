//#file-if MC >= 1.21.1 && MC < 26.3
package dev.elifian.avel.common.mixin.compat.flywheel;

import dev.elifian.avel.common.compat.flywheel.AvelFlywheelBackend;
import dev.elifian.avel.common.compat.flywheel.AvelFlywheelShadowCull;
import dev.elifian.avel.common.compat.flywheel.AvelFlywheelShadowGroup;
import dev.elifian.avel.common.compat.flywheel.AvelFlywheelShadowSource;
import dev.engine_room.flywheel.api.instance.InstanceType;
import dev.engine_room.flywheel.backend.compile.IndirectPrograms;
import dev.engine_room.flywheel.backend.engine.LightStorage;
import dev.engine_room.flywheel.backend.engine.MaterialRenderState;
import dev.engine_room.flywheel.backend.engine.TextureBinder;
import dev.engine_room.flywheel.backend.engine.embed.EnvironmentStorage;
import dev.engine_room.flywheel.backend.engine.indirect.IndirectCullingGroup;
import dev.engine_room.flywheel.backend.engine.indirect.IndirectDrawManager;
import dev.engine_room.flywheel.backend.engine.indirect.LightBuffers;
import dev.engine_room.flywheel.backend.engine.indirect.MatrixBuffer;
import dev.engine_room.flywheel.backend.engine.uniform.Uniforms;
import dev.engine_room.flywheel.backend.gl.GlStateTracker;
import dev.engine_room.flywheel.backend.gl.array.GlVertexArray;
import java.util.Map;
import org.joml.Matrix4fc;
import org.lwjgl.opengl.GL42;
import org.lwjgl.opengl.GL43;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = IndirectDrawManager.class, remap = false)
abstract class IndirectDrawManagerMixin implements AvelFlywheelShadowSource {
    @Shadow
    @Final
    private IndirectPrograms programs;

    @Shadow
    @Final
    private GlVertexArray vertexArray;

    @Shadow
    @Final
    private Map<InstanceType<?>, IndirectCullingGroup<?>> cullingGroups;

    @Shadow
    @Final
    private LightBuffers lightBuffers;

    @Shadow
    @Final
    private MatrixBuffer matrixBuffer;

    @Override
    public void avel$drawShadowCasters(Matrix4fc cullViewProjection) {
        if (this.cullingGroups.isEmpty()) return;
        try (GlStateTracker.State state = GlStateTracker.getRestoreState()) {
            Uniforms.bindAll();
            AvelFlywheelShadowCull.prepareFrame(cullViewProjection);
            this.matrixBuffer.bind();
            for (IndirectCullingGroup<?> group : this.cullingGroups.values()) ((AvelFlywheelShadowGroup) group).avel$cullShadow();
            GL42.glMemoryBarrier(GL43.GL_SHADER_STORAGE_BARRIER_BIT);
            this.programs.getApplyProgram().bind();
            for (IndirectCullingGroup<?> group : this.cullingGroups.values()) ((AvelFlywheelShadowGroup) group).avel$applyShadow();
            GL42.glMemoryBarrier(GL43.GL_SHADER_STORAGE_BARRIER_BIT | GL42.GL_COMMAND_BARRIER_BIT);
            TextureBinder.bindLightAndOverlay();
            this.vertexArray.bindForDraw();
            this.lightBuffers.bind();
            this.matrixBuffer.bind();
            Uniforms.bindAll();
            for (IndirectCullingGroup<?> group : this.cullingGroups.values()) ((AvelFlywheelShadowGroup) group).avel$drawShadow();
            MaterialRenderState.reset();
            TextureBinder.resetLightAndOverlay();
        }
    }

    @Inject(method = "render", at = @At(value = "INVOKE", target = "Ldev/engine_room/flywheel/backend/engine/indirect/DepthPyramid;generate()V"), require = 0, remap = false)
    private void avel$snapshotShadowCasters(LightStorage lightStorage, EnvironmentStorage environmentStorage, CallbackInfo info) {
        if (!AvelFlywheelBackend.castsShadows(this)) return;
        AvelFlywheelShadowCull.beforeSnapshots();
        for (IndirectCullingGroup<?> group : this.cullingGroups.values()) ((AvelFlywheelShadowGroup) group).avel$snapshotShadow();
    }

    @Inject(method = "delete", at = @At("HEAD"), require = 0, remap = false)
    private void avel$forgetShadowSource(CallbackInfo info) {
        AvelFlywheelBackend.forgetShadowSource(this);
    }
}
