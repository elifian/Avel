package dev.elifian.avel.common.mixin.compat.sodium.world;


import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
//#if MC >= 1.21.1
import net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionManager;
//#else
//$$ import me.jellysquid.mods.sodium.client.render.SodiumWorldRenderer;
//$$ import me.jellysquid.mods.sodium.client.render.chunk.RenderSectionManager;
//#endif

@Mixin(value = SodiumWorldRenderer.class, remap = false)
public interface SodiumWorldRendererAccessor {
    @Accessor(value = "renderSectionManager", remap = false)
    RenderSectionManager getRenderSectionManager();
}
