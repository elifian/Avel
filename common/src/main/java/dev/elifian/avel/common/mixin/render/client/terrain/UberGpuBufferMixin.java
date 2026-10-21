//#file-if MC >= 26.3
package dev.elifian.avel.common.mixin.render.client.terrain;

import com.mojang.blaze3d.vertex.TlsfAllocator;
import com.mojang.blaze3d.vertex.UberGpuBuffer;
import dev.elifian.avel.common.world.terrain.AvelSectionAllocations;
import java.util.Map;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(UberGpuBuffer.class)
abstract class UberGpuBufferMixin<T> {
    private static final int EXPECTED_ALLOCATIONS = 256;

    @Shadow
    @Final
    @Mutable
    private Map<T, TlsfAllocator.Allocation> allocationMap;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void avel$useSectionAllocationMap(CallbackInfo ci) {
        this.allocationMap = new AvelSectionAllocations<>(EXPECTED_ALLOCATIONS);
    }
}
