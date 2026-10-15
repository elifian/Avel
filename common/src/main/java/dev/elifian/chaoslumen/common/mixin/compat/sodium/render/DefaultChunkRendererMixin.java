package dev.elifian.chaoslumen.common.mixin.compat.sodium.render;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.elifian.chaoslumen.common.compat.sodium.LumenSodiumSectionDraws;
import dev.elifian.chaoslumen.common.compat.sodium.shadow.LumenSodiumShadow;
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
    private static final int CHAOS_LUMEN$INT_BYTES = Integer.BYTES;

    @Unique
    private MultiDrawBatch chaosLumen$sectionRunBatch;

    @Unique
    private int chaosLumen$sectionRunCapacity;

    @ModifyExpressionValue(method = "render", at = @At(value = "FIELD",
//#if MC >= 1.21.1
            target = "Lnet/caffeinemc/mods/sodium/client/gui/SodiumOptions$PerformanceSettings;useBlockFaceCulling:Z"),
//#else
            //$$ target = "Lme/jellysquid/mods/sodium/client/gui/SodiumGameOptions$PerformanceSettings;"
                    //$$ + "useBlockFaceCulling:Z"),
//#endif
            remap = false)
    private boolean chaosLumen$skipFaceCullingWhileDrawingShadow(boolean useBlockFaceCulling) {
        return LumenSodiumShadow.shouldCullBlockFaces(useBlockFaceCulling);
    }

//#if MC >= 1.21.1
    @WrapOperation(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/region/RenderRegion;"
            + "getCachedBatch(Lnet/caffeinemc/mods/sodium/client/render/chunk/terrain/TerrainRenderPass;"
            + ")Lnet/caffeinemc/mods/sodium/client/gl/device/MultiDrawBatch;"),
            require = 0, remap = false)
    private MultiDrawBatch chaosLumen$keepCameraBatchCacheOutOfShadowDraw(RenderRegion region, TerrainRenderPass pass,
            Operation<MultiDrawBatch> getCachedBatch) {
        if (!LumenSodiumShadow.isDrawingShadow()) {
            return getCachedBatch.call(region, pass);
        }
        return LumenSodiumShadow.clearedShadowCommandBatch();
    }
//#endif

    @Inject(method = "fillCommandBuffer", at = @At("HEAD"), require = 0, remap = false)
    private static void chaosLumen$forgetSectionStarts(CallbackInfo ci,
            @Local(argsOnly = true) MultiDrawBatch batch) {
        LumenSodiumSectionDraws.beginFill(batch);
    }

    @ModifyExpressionValue(method = "fillCommandBuffer", at = @At(value = "INVOKE",
//#if MC >= 1.21.1
            target = "Lnet/caffeinemc/mods/sodium/client/util/iterator/ByteIterator;nextByteAsInt()I"),
//#else
            //$$ target = "Lme/jellysquid/mods/sodium/client/util/iterator/ByteIterator;nextByteAsInt()I"),
//#endif
            require = 0, remap = false)
    private static int chaosLumen$recordSectionStart(int sectionIndex, @Local(argsOnly = true) MultiDrawBatch batch,
            @Local(argsOnly = true) RenderRegion region) {
        LumenSodiumSectionDraws.sectionStarts(batch, batch.size,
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
    private void chaosLumen$drawTransformedSectionsSeparately(CommandList commandList, GlTessellation tessellation,
            MultiDrawBatch batch, Operation<Void> executeDrawBatch) {
        boolean isDrawn = LumenSodiumSectionDraws.drawTransformed(batch, batch.size, (first, count) -> {
            MultiDrawBatch run = this.chaosLumen$sectionRunBatch(batch.size);
            MemoryUtil.memCopy(batch.pElementCount + (long) first * CHAOS_LUMEN$INT_BYTES, run.pElementCount,
                    (long) count * CHAOS_LUMEN$INT_BYTES);
            MemoryUtil.memCopy(batch.pBaseVertex + (long) first * CHAOS_LUMEN$INT_BYTES, run.pBaseVertex,
                    (long) count * CHAOS_LUMEN$INT_BYTES);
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
    private MultiDrawBatch chaosLumen$sectionRunBatch(int capacity) {
        if (this.chaosLumen$sectionRunBatch == null || this.chaosLumen$sectionRunCapacity < capacity) {
            if (this.chaosLumen$sectionRunBatch != null) {
                this.chaosLumen$sectionRunBatch.delete();
            }
            this.chaosLumen$sectionRunBatch = new MultiDrawBatch(capacity);
            this.chaosLumen$sectionRunCapacity = capacity;
        }
        return this.chaosLumen$sectionRunBatch;
    }
}
