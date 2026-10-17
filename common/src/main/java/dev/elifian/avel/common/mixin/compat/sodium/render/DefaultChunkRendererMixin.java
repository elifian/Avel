package dev.elifian.avel.common.mixin.compat.sodium.render;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.elifian.avel.common.compat.sodium.AvelSodiumSectionDraws;
import dev.elifian.avel.common.compat.sodium.shadow.AvelSodiumShadow;
//#if MC >= 1.21.1
import net.caffeinemc.mods.sodium.client.gl.device.CommandList;
import net.caffeinemc.mods.sodium.client.gl.device.MultiDrawBatch;
import net.caffeinemc.mods.sodium.client.gl.tessellation.GlTessellation;
import net.caffeinemc.mods.sodium.client.render.chunk.DefaultChunkRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.LocalSectionIndex;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.TerrainRenderPass;
//#else
//$$ import me.jellysquid.mods.sodium.client.gl.device.CommandList;
//$$ import me.jellysquid.mods.sodium.client.gl.device.MultiDrawBatch;
//$$ import me.jellysquid.mods.sodium.client.gl.tessellation.GlTessellation;
//$$ import me.jellysquid.mods.sodium.client.render.chunk.DefaultChunkRenderer;
//$$ import me.jellysquid.mods.sodium.client.render.chunk.LocalSectionIndex;
//$$ import me.jellysquid.mods.sodium.client.render.chunk.region.RenderRegion;
//#endif
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.system.Pointer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = DefaultChunkRenderer.class, remap = false)
abstract class DefaultChunkRendererMixin {
    @Unique
    private static final int AVEL$INT_BYTES = Integer.BYTES;

    @Unique
    private MultiDrawBatch avel$sectionRunBatch;

    @Unique
    private int avel$sectionRunCapacity;

    @ModifyExpressionValue(method = "render", at = @At(value = "FIELD",
//#if MC >= 1.21.1
            target = "Lnet/caffeinemc/mods/sodium/client/gui/SodiumOptions$PerformanceSettings;useBlockFaceCulling:Z"),
//#else
            //$$ target = "Lme/jellysquid/mods/sodium/client/gui/SodiumGameOptions$PerformanceSettings;"
                    //$$ + "useBlockFaceCulling:Z"),
//#endif
            remap = false)
    private boolean avel$skipFaceCullingWhileDrawingShadow(boolean useBlockFaceCulling) {
        return AvelSodiumShadow.shouldCullBlockFaces(useBlockFaceCulling);
    }

//#if MC >= 1.21.1
    @WrapOperation(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/region/RenderRegion;"
            + "getCachedBatch(Lnet/caffeinemc/mods/sodium/client/render/chunk/terrain/TerrainRenderPass;"
            + ")Lnet/caffeinemc/mods/sodium/client/gl/device/MultiDrawBatch;"),
            require = 0, remap = false)
    private MultiDrawBatch avel$keepCameraBatchCacheOutOfShadowDraw(RenderRegion region, TerrainRenderPass pass,
            Operation<MultiDrawBatch> getCachedBatch) {
        if (!AvelSodiumShadow.isDrawingShadow()) {
            return getCachedBatch.call(region, pass);
        }
        return AvelSodiumShadow.clearedShadowCommandBatch();
    }
//#endif

    @Inject(method = "fillCommandBuffer", at = @At("HEAD"), require = 0, remap = false)
    private static void avel$forgetSectionStarts(CallbackInfo ci,
            @Local(argsOnly = true) MultiDrawBatch batch) {
        AvelSodiumSectionDraws.beginFill(batch);
    }

    @ModifyExpressionValue(method = "fillCommandBuffer", at = @At(value = "INVOKE",
//#if MC >= 1.21.1
            target = "Lnet/caffeinemc/mods/sodium/client/util/iterator/ByteIterator;nextByteAsInt()I"),
//#else
            //$$ target = "Lme/jellysquid/mods/sodium/client/util/iterator/ByteIterator;nextByteAsInt()I"),
//#endif
            require = 0, remap = false)
    private static int avel$recordSectionStart(int sectionIndex, @Local(argsOnly = true) MultiDrawBatch batch,
            @Local(argsOnly = true) RenderRegion region) {
        AvelSodiumSectionDraws.sectionStarts(batch, batch.size,
                region.getChunkX() + LocalSectionIndex.unpackX(sectionIndex),
                region.getChunkY() + LocalSectionIndex.unpackY(sectionIndex),
                region.getChunkZ() + LocalSectionIndex.unpackZ(sectionIndex));
        return sectionIndex;
    }

    @WrapOperation(method = "render", at = @At(value = "INVOKE",
//#if MC >= 1.21.1
            target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/DefaultChunkRenderer;executeDrawBatch("
            + "Lnet/caffeinemc/mods/sodium/client/gl/device/CommandList;"
            + "Lnet/caffeinemc/mods/sodium/client/gl/tessellation/GlTessellation;"
            + "Lnet/caffeinemc/mods/sodium/client/gl/device/MultiDrawBatch;)V"),
//#else
            //$$ target = "Lme/jellysquid/mods/sodium/client/render/chunk/DefaultChunkRenderer;executeDrawBatch("
            //$$ + "Lme/jellysquid/mods/sodium/client/gl/device/CommandList;"
            //$$ + "Lme/jellysquid/mods/sodium/client/gl/tessellation/GlTessellation;"
            //$$ + "Lme/jellysquid/mods/sodium/client/gl/device/MultiDrawBatch;)V"),
//#endif
            require = 0, remap = false)
    private void avel$drawTransformedSectionsSeparately(CommandList commandList, GlTessellation tessellation,
            MultiDrawBatch batch, Operation<Void> executeDrawBatch) {
        boolean isDrawn = AvelSodiumSectionDraws.drawTransformed(batch, batch.size, (first, count) -> {
            MultiDrawBatch run = this.avel$sectionRunBatch(batch.size);
            MemoryUtil.memCopy(batch.pElementCount + (long) first * AVEL$INT_BYTES, run.pElementCount,
                    (long) count * AVEL$INT_BYTES);
            MemoryUtil.memCopy(batch.pBaseVertex + (long) first * AVEL$INT_BYTES, run.pBaseVertex,
                    (long) count * AVEL$INT_BYTES);
            MemoryUtil.memCopy(batch.pElementPointer + ((long) first << Pointer.POINTER_SHIFT), run.pElementPointer,
                    (long) count << Pointer.POINTER_SHIFT);
            run.size = count;
            executeDrawBatch.call(commandList, tessellation, run);
        });
        if (!isDrawn) {
            executeDrawBatch.call(commandList, tessellation, batch);
        }
    }

    @Unique
    private MultiDrawBatch avel$sectionRunBatch(int capacity) {
        if (this.avel$sectionRunBatch == null || this.avel$sectionRunCapacity < capacity) {
            if (this.avel$sectionRunBatch != null) {
                this.avel$sectionRunBatch.delete();
            }
            this.avel$sectionRunBatch = new MultiDrawBatch(capacity);
            this.avel$sectionRunCapacity = capacity;
        }
        return this.avel$sectionRunBatch;
    }
}
