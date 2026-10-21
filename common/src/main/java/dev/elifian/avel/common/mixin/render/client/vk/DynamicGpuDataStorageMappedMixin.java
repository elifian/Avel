//#file-if MC >= 26.3
package dev.elifian.avel.common.mixin.render.client.vk;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import dev.elifian.avel.common.runtime.draw.host.AvelIndirectCommands;
import dev.elifian.avel.common.runtime.draw.host.AvelTerrainOcclusion;
import java.util.List;
import net.minecraft.client.renderer.DynamicGpuData;
import net.minecraft.client.renderer.DynamicGpuDataStorage;
import net.minecraft.client.renderer.DynamicGpuDataStorageMapped;
import net.minecraft.client.renderer.MappableRingBuffer;
import net.minecraft.util.Mth;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(DynamicGpuDataStorageMapped.class)
abstract class DynamicGpuDataStorageMappedMixin<T extends DynamicGpuDataStorage.DynamicGpuData> {
    @Shadow
    @Final
    private static Logger LOGGER;

    @Shadow
    @Final
    private int blockSize;

    @Shadow
    private MappableRingBuffer ringBuffer;

    @Shadow
    private int nextBlock;

    @Shadow
    private int capacity;

    @Shadow
    private T lastData;

    @Shadow
    @Final
    private String label;

    @Shadow
    protected abstract void resizeBuffers(int newCapacity);

    @Inject(method = "writeDataBatchedMultiple", at = @At("HEAD"), cancellable = true)
    private void avel$writeIndexedDrawsInOneCopy(List<List<T>> dataLists, CallbackInfoReturnable<GpuBufferSlice[]> cir) {
        boolean isIndexedDraws = !dataLists.isEmpty() && !dataLists.getLast().isEmpty() && dataLists.getLast().getLast() instanceof DynamicGpuData.IndexedDraw;
        if (!isIndexedDraws) return;
        int totalCount = 0;
        for (List<T> dataList : dataLists) totalCount += dataList.size();
        if (this.nextBlock + totalCount > this.capacity) {
            int newCapacity = Mth.smallestEncompassingPowerOfTwo(Math.max(this.capacity + 1, totalCount));
            LOGGER.info("Resizing {}, capacity limit of {} reached during a single frame. New capacity will be {}.", this.label, this.capacity, newCapacity);
            this.resizeBuffers(newCapacity);
        }
        GpuBuffer buffer = this.ringBuffer.currentBuffer();
        long offset = (long) this.nextBlock * this.blockSize;
        GpuBufferSlice[] slices = new GpuBufferSlice[dataLists.size()];
        AvelIndirectCommands.begin(totalCount, this.blockSize);
        long sliceOffset = offset;
        for (int i = 0; i < slices.length; i++) {
            List<T> dataList = dataLists.get(i);
            slices[i] = buffer.slice(sliceOffset, (long) dataList.size() * this.blockSize);
            for (T data : dataList) AvelIndirectCommands.add((DynamicGpuData.IndexedDraw) data);
            sliceOffset += (long) dataList.size() * this.blockSize;
        }
        try (GpuBufferSlice.MappedView view = buffer.slice(offset, (long) totalCount * this.blockSize).map(false, true)) {
            AvelIndirectCommands.copyTo(view.data());
        }
        AvelTerrainOcclusion.captureCommands(buffer, offset);
        this.nextBlock += totalCount;
        this.lastData = dataLists.getLast().getLast();
        cir.setReturnValue(slices);
    }
}
