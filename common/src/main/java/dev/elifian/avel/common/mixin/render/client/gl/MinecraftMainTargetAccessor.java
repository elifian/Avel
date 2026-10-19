//#file-if MC < 26.3
package dev.elifian.avel.common.mixin.render.client.gl;

import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Minecraft.class)
public interface MinecraftMainTargetAccessor {
    @Mutable
    @Accessor("mainRenderTarget")
    void avel$setMainRenderTarget(RenderTarget target);
}
