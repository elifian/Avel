//#file-if MC >= 26.3
package dev.elifian.avel.common.mixin.compat.distanthorizons;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.seibel.distanthorizons.api.enums.rendering.EDhApiTerrainVertexFormat;
import dev.elifian.avel.common.compat.distanthorizons.AvelDhIntegration;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "com.seibel.distanthorizons.common.render.blaze.BlazeDhRenderApiDefinition", remap = false)
abstract class BlazeDhRenderApiDefinitionMixin {
    /** The OpenGL definition of Distant Horizons makes the same choice under a pack. */
    @ModifyReturnValue(method = "getTerrainVertexFormat", at = @At("RETURN"), remap = false)
    private EDhApiTerrainVertexFormat avel$buildVerticesUnderPack(EDhApiTerrainVertexFormat original) {
        return AvelDhIntegration.isPackRendering() ? EDhApiTerrainVertexFormat.POS_META_COLOR_MATERIAL_NORMAL_TEXTURE : original;
    }
}
