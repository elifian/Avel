package dev.elifian.chaoslumen.common.mixin.render.client;

import com.mojang.blaze3d.vertex.PoseStack;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ViewArea;
import net.minecraft.world.entity.Entity;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;
//#if MC >= 1.21.1
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
//#endif

@Mixin(LevelRenderer.class)
public interface LevelRendererInvoker {
//#if MC >= 1.21.1
    @Invoker("renderSectionLayer")
    void chaoslumen$renderSectionLayer(RenderType renderType, double camX, double camY, double camZ, Matrix4f modelView,
            Matrix4f projection);
//#else
    //$$ @Invoker("renderChunkLayer")
    //$$ void chaoslumen$renderChunkLayer(RenderType renderType, PoseStack poseStack, double camX, double camY, double camZ,
            //$$ Matrix4f projection);
//#endif

    @Accessor("viewArea")
    ViewArea chaoslumen$viewArea();

//#if MC >= 1.21.1
    @Accessor("visibleSections")
    ObjectArrayList<SectionRenderDispatcher.RenderSection> chaoslumen$visibleSections();
//#else
    //$$ // Elements are LevelRenderer.RenderChunkInfo, which is package-private.
    //$$ @Accessor("renderChunksInFrustum")
    //$$ ObjectArrayList<Object> chaoslumen$renderChunksInFrustum();
//#endif

    @Accessor("xTransparentOld")
    double chaoslumen$xTransparentOld();

    @Accessor("yTransparentOld")
    double chaoslumen$yTransparentOld();

    @Accessor("zTransparentOld")
    double chaoslumen$zTransparentOld();

    @Accessor("xTransparentOld")
    void chaoslumen$setXTransparentOld(double x);

    @Accessor("yTransparentOld")
    void chaoslumen$setYTransparentOld(double y);

    @Accessor("zTransparentOld")
    void chaoslumen$setZTransparentOld(double z);

    @Invoker("renderEntity")
    void chaoslumen$renderEntity(Entity entity, double camX, double camY, double camZ, float partialTick,
            PoseStack poseStack, MultiBufferSource bufferSource);
}
