//#file-if MC >= 1.21.1 && MC < 26.3
package dev.elifian.avel.common.mixin.compat.sodium.chunk;

import dev.elifian.avel.common.compat.sodium.AvelFarLeaves;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.BlockRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = BlockRenderer.class, remap = false)
abstract class BlockRendererFarLeavesMixin {
    @Unique
    private final AvelFarLeaves.Section avel$section = new AvelFarLeaves.Section();
    @Unique
    private BlockState avel$state;
    @Unique
    private BlockPos avel$pos;

    @Inject(method = "renderModel", at = @At("HEAD"), require = 0, remap = false)
    private void avel$rememberBlock(BakedModel model, BlockState state, BlockPos pos, BlockPos origin, CallbackInfo ci) {
        this.avel$state = state;
        this.avel$pos = pos;
    }

    @ModifyArg(method = "processQuad", at = @At(value = "INVOKE", target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/terrain/material/DefaultMaterials;forRenderLayer(Lnet/minecraft/client/renderer/RenderType;)Lnet/caffeinemc/mods/sodium/client/render/chunk/terrain/material/Material;"), require = 0, remap = false)
    private RenderType avel$solidFarLeaves(RenderType type) {
        return AvelFarLeaves.renderType(this.avel$section, this.avel$state, this.avel$pos, type);
    }
}
