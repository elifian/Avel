//#file-if MC >= 26.3
package dev.elifian.avel.common.mixin.compat.sodium.render;

import net.caffeinemc.mods.sodium.client.gpu.device.batch.VKMultiDrawBatch;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = VKMultiDrawBatch.class, remap = false)
public interface VKMultiDrawBatchAccessor {
    @Accessor(value = "pCommands", remap = false)
    long avel$getPCommands();
}
