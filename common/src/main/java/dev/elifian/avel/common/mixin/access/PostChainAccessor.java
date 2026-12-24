//#file-if MC >= 1.21.1 && MC < 26.3
package dev.elifian.avel.common.mixin.access;

import com.mojang.blaze3d.pipeline.RenderTarget;
import java.util.List;
import net.minecraft.client.renderer.PostChain;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(PostChain.class)
public interface PostChainAccessor {
    @Accessor("fullSizedTargets")
    List<RenderTarget> avel$fullSizedTargets();
}
