//#file-if MC >= 26.3
package dev.elifian.avel.common.mixin.render.client.terrain;

import com.mojang.blaze3d.vertex.QuadInstance;
import dev.elifian.avel.common.runtime.draw.AvelVanillaBlockVertex;
import dev.elifian.avel.common.runtime.host.AvelWorld;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.BlockQuadOutput;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ModelBlockRenderer.class)
abstract class ModelBlockRendererMixin {
    @Shadow
    @Final
    private boolean cull;
    @Shadow
    @Final
    private QuadInstance quadInstance;

    @Inject(method = "tesselateBlock", at = @At("HEAD"))
    private void avel$beginBlockContext(BlockQuadOutput output, float x, float y, float z, BlockAndTintGetter level, BlockPos pos, BlockState state, BlockStateModel model, long seed, CallbackInfo ci) {
        AvelVanillaBlockVertex.beginBlockContext(state, pos);
    }

    @Inject(method = "putQuadWithTint", at = @At("HEAD"))
    private void avel$keepBrightnessInAlpha(CallbackInfo ci) {
        if (this.cull && AvelWorld.hasSeparateAo()) AvelVanillaBlockVertex.moveBrightnessIntoAlpha(this.quadInstance);
    }
}
