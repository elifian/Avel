package dev.elifian.chaoslumen.common.mixin.compat.sodium;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.elifian.chaoslumen.common.compat.sodium.shadow.LumenSodiumShadow;
//#if MC >= 1.21.1
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.caffeinemc.mods.sodium.client.gl.device.MultiDrawBatch;
import net.caffeinemc.mods.sodium.client.render.chunk.DefaultChunkRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.TerrainRenderPass;
//#else
//$$ import me.jellysquid.mods.sodium.client.render.chunk.DefaultChunkRenderer;
//#endif
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = DefaultChunkRenderer.class, remap = false)
abstract class DefaultChunkRendererMixin {
    @ModifyExpressionValue(method = "render", at = @At(value = "FIELD",
//#if MC >= 1.21.1
            target = "Lnet/caffeinemc/mods/sodium/client/gui/SodiumOptions$PerformanceSettings;useBlockFaceCulling:Z"),
//#else
            //$$ target = "Lme/jellysquid/mods/sodium/client/gui/SodiumGameOptions$PerformanceSettings;useBlockFaceCulling:Z"),
//#endif
            remap = false)
    private boolean chaosLumen$skipFaceCullingWhileDrawingShadow(boolean useBlockFaceCulling) {
        return LumenSodiumShadow.shouldCullBlockFaces(useBlockFaceCulling);
    }

//#if MC >= 1.21.1
    @WrapOperation(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/region/RenderRegion;getCachedBatch(Lnet/caffeinemc/mods/sodium/client/render/chunk/terrain/TerrainRenderPass;)Lnet/caffeinemc/mods/sodium/client/gl/device/MultiDrawBatch;"),
            require = 0, remap = false)
    private MultiDrawBatch chaosLumen$keepCameraBatchCacheOutOfShadowDraw(RenderRegion region, TerrainRenderPass pass,
            Operation<MultiDrawBatch> getCachedBatch) {
        if (!LumenSodiumShadow.isDrawingShadow()) {
            return getCachedBatch.call(region, pass);
        }
        return LumenSodiumShadow.clearedShadowCommandBatch();
    }
//#endif
}
