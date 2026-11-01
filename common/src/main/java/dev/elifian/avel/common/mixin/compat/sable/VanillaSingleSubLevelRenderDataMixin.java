//#file-if MC < 26.3
package dev.elifian.avel.common.mixin.compat.sable;


import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
//#if MC >= 1.21.1
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.elifian.avel.common.compat.sable.AvelSableSingleBlocks;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//#endif

@Pseudo
@Mixin(targets = "dev.ryanhcode.sable.sublevel.render.vanilla.VanillaSingleSubLevelRenderData", remap = false)
abstract class VanillaSingleSubLevelRenderDataMixin {
//#if MC >= 1.21.1
    @Shadow(remap = false)
    private BlockPos singleBlockPos;

    @Shadow(remap = false)
    public abstract void renderSingleBlock(RenderType layer, VertexConsumer consumer, Matrix4f modelView, double camX, double camY, double camZ);

    @Inject(method = "renderSingleBlock", at = @At("HEAD"), cancellable = true, remap = false)
    private void avel$drawWithMotion(RenderType layer, VertexConsumer consumer, Matrix4f modelView, double camX, double camY, double camZ, CallbackInfo info) {
        boolean isDrawn = AvelSableSingleBlocks.drawSeparately(this, this.singleBlockPos, layer,
                target -> renderSingleBlock(layer, target, modelView, camX, camY, camZ));
        if (isDrawn) info.cancel();
    }
//#endif
}
