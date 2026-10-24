package dev.elifian.avel.common.mixin.gui.client;

import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(KeyMapping.class)
public interface KeyMappingHeldAccessor {
    @Accessor("isDown")
    boolean avel$isHeld();
}
