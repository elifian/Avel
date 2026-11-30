//#file-if MC < 26.3
package dev.elifian.avel.common.mixin.compat.sable;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
//#if MC >= 1.21.1
import dev.elifian.avel.common.runtime.shadow.AvelSableDispatcher;
import dev.elifian.avel.common.runtime.shadow.AvelSableShadowCasters;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//#endif

//#if MC >= 1.21.1
@Pseudo
@Mixin(targets = {"dev.ryanhcode.sable.sublevel.render.dispatcher.VanillaSubLevelRenderDispatcher", "dev.ryanhcode.sable.sublevel.render.dispatcher.FancySubLevelRenderDispatcher"}, remap = false)
abstract class SubLevelRenderDispatcherMixin implements AvelSableDispatcher {
    @Shadow(remap = false)
    public abstract void renderSectionLayer(Iterable<?> subLevels, RenderType layer, ShaderInstance shader, double cameraX, double cameraY, double cameraZ, Matrix4f modelView, Matrix4f projection, float partialTick);

    @Inject(method = "renderSectionLayer", at = @At("HEAD"), cancellable = true, remap = false)
    private void avel$skipStaticShadow(Iterable<?> subLevels, RenderType layer, ShaderInstance shader, double cameraX, double cameraY, double cameraZ, Matrix4f modelView, Matrix4f projection, float partialTick, CallbackInfo info) {
        if (AvelSableShadowCasters.recordDraw(this, subLevels)) info.cancel();
    }

    @Override
    public void avel$renderSectionLayer(Iterable<?> subLevels, RenderType layer, ShaderInstance shader, double cameraX, double cameraY, double cameraZ, Matrix4f modelView, Matrix4f projection, float partialTick) {
        renderSectionLayer(subLevels, layer, shader, cameraX, cameraY, cameraZ, modelView, projection, partialTick);
    }
}
//#else
//$$ @Pseudo
//$$ @Mixin(targets = {"dev.ryanhcode.sable.sublevel.render.dispatcher.VanillaSubLevelRenderDispatcher", "dev.ryanhcode.sable.sublevel.render.dispatcher.FancySubLevelRenderDispatcher"}, remap = false)
//$$ abstract class SubLevelRenderDispatcherMixin {
//$$ }
//#endif