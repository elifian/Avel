package dev.elifian.avel.common.mixin.render.client.pipeline;

import dev.elifian.avel.common.api.view.AvelViewCamera;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import net.minecraft.client.Camera;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
abstract class CameraViewMixin {
    @Shadow
    private boolean detached;

    @Shadow
    protected abstract void setRotation(float yRot, float xRot);

    @Shadow
    protected abstract void setPosition(Vec3 position);

    @Inject(method = "setup", at = @At("TAIL"))
    private void avel$placeExtraViewCamera(CallbackInfo ci) {
        AvelViewCamera viewCamera = AvelRuntimeManager.get().views().renderingCamera();
        if (viewCamera == null) {
            return;
        }
        setRotation(viewCamera.yRot(), viewCamera.xRot());
        setPosition(viewCamera.position());
        this.detached = true;
    }
}
