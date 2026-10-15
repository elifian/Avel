package dev.elifian.chaoslumen.common.mixin.render.client.geometry;

import dev.elifian.chaoslumen.common.runtime.LumenRuntimeManager;
import dev.elifian.chaoslumen.common.runtime.material.LumenMaterialRegistryImpl;
import dev.elifian.chaoslumen.common.world.LumenWorld;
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
    private static void chaoslumen$drawFluidInReferenceLayer(FluidState fluidState,
            CallbackInfoReturnable<RenderType> cir) {
        LumenMaterialRegistryImpl materials = LumenRuntimeManager.get().materials();
        if (!materials.hasFluidReferences() || !LumenWorld.isActive()) {
            return;
        }
        Fluid fluid = fluidState.getType();
        Fluid reference = materials.fluidFamily(fluid);
        if (reference != fluid) {
            cir.setReturnValue(ItemBlockRenderTypes.getRenderLayer(reference.defaultFluidState()));
        }
    }
}
