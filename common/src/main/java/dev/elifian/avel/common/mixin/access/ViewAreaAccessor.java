package dev.elifian.avel.common.mixin.access;

import net.minecraft.client.renderer.ViewArea;
import org.spongepowered.asm.mixin.Mixin;
//#if MC >= 26.3
//$$ import net.minecraft.client.RotatingSectionStorage;
//$$ import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
//$$ import org.spongepowered.asm.mixin.gen.Accessor;
//#elseif MC >= 1.21.1
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.gen.Invoker;
//#else
//$$ import net.minecraft.client.renderer.chunk.ChunkRenderDispatcher;
//$$ import net.minecraft.core.BlockPos;
//$$ import org.spongepowered.asm.mixin.gen.Invoker;
//#endif

@Mixin(ViewArea.class)
public interface ViewAreaAccessor {
//#if MC >= 26.3
    //$$ @Accessor("sections")
    //$$ RotatingSectionStorage<SectionRenderDispatcher.RenderSection> avel$sections();
//#elseif MC >= 1.21.1
    @Invoker("getRenderSectionAt")
    SectionRenderDispatcher.RenderSection avel$getRenderSectionAt(BlockPos pos);
//#else
    //$$ @Invoker("getRenderChunkAt")
    //$$ ChunkRenderDispatcher.RenderChunk avel$getRenderChunkAt(BlockPos pos);
//#endif
}
