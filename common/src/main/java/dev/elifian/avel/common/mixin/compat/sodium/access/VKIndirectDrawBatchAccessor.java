//#file-if MC >= 26.3
package dev.elifian.avel.common.mixin.compat.sodium.access;

import net.caffeinemc.mods.sodium.client.gpu.device.batch.VKIndirectDrawBatch;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = VKIndirectDrawBatch.class, remap = false)
public interface VKIndirectDrawBatchAccessor {
    @Accessor(value = "pCommands", remap = false)
    long avel$getPCommands();
}
