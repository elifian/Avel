//#file-if MC >= 26.3
package dev.elifian.avel.common.mixin.render.client.terrain;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.avel.common.runtime.draw.AvelVanillaBlockVertex;
import dev.elifian.avel.common.runtime.host.AvelWorld;
import dev.elifian.avel.common.runtime.material.AvelMaterialRegistryImpl;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.client.renderer.block.FluidRenderer;
import net.minecraft.client.renderer.block.FluidStateModelSet;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FluidRenderer.class)
abstract class FluidRendererMixin {
    @Shadow
    @Final
    private FluidStateModelSet fluidModels;

    @Inject(method = "tesselate", at = @At("HEAD"))
    private void avel$beginFluidContext(BlockAndTintGetter level, BlockPos pos, FluidRenderer.Output output, BlockState state, FluidState fluid, CallbackInfo ci) {
        AvelVanillaBlockVertex.beginFluidContext(state, fluid, pos);
    }

    @WrapOperation(method = "tesselate", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/block/FluidModel;layer()Lnet/minecraft/client/renderer/chunk/ChunkSectionLayer;"))
    private ChunkSectionLayer avel$drawFluidInReferenceLayer(FluidModel model, Operation<ChunkSectionLayer> original, @Local(argsOnly = true) FluidState fluidState) {
        AvelMaterialRegistryImpl materials = AvelRuntimeManager.get().materials();
        if (!materials.hasFluidReferences() || !AvelWorld.isActive()) return original.call(model);
        Fluid fluid = fluidState.getType();
        Fluid reference = materials.fluidFamily(fluid);
        return reference == fluid ? original.call(model) : this.fluidModels.get(reference.defaultFluidState()).layer();
    }
}
