//#file-if MC < 26.3
package dev.elifian.avel.common.mixin.render.client.geometry;

import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.avel.common.runtime.material.AvelMaterialRegistryImpl;
import dev.elifian.avel.common.world.AvelWorld;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ItemBlockRenderTypes.class)
abstract class ItemBlockRenderTypesMixin {
    @Inject(method = "getRenderLayer", at = @At("HEAD"), cancellable = true)
    private static void avel$drawFluidInReferenceLayer(FluidState fluidState, CallbackInfoReturnable<RenderType> cir) {
        AvelMaterialRegistryImpl materials = AvelRuntimeManager.get().materials();
        if (!materials.hasFluidReferences() || !AvelWorld.isActive()) {
            return;
        }
        Fluid fluid = fluidState.getType();
        Fluid reference = materials.fluidFamily(fluid);
        if (reference != fluid) {
            cir.setReturnValue(ItemBlockRenderTypes.getRenderLayer(reference.defaultFluidState()));
        }
    }
}
