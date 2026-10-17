package dev.elifian.avel.common.mixin.render.client.pipeline;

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
    void avel$renderSectionLayer(RenderType renderType, double camX, double camY, double camZ, Matrix4f modelView,
            Matrix4f projection);
//#else
    //$$ @Invoker("renderChunkLayer")
    //$$ void avel$renderChunkLayer(RenderType renderType, PoseStack poseStack, double camX, double camY,
            //$$ double camZ,
            //$$ Matrix4f projection);
//#endif

    @Accessor("viewArea")
    ViewArea avel$viewArea();

//#if MC >= 1.21.1
    @Accessor("visibleSections")
    ObjectArrayList<SectionRenderDispatcher.RenderSection> avel$visibleSections();
//#else
    //$$ @Accessor("renderChunksInFrustum")
    //$$ ObjectArrayList<Object> avel$renderChunksInFrustum();
//#endif

    @Accessor("xTransparentOld")
    double avel$xTransparentOld();

    @Accessor("yTransparentOld")
    double avel$yTransparentOld();

    @Accessor("zTransparentOld")
    double avel$zTransparentOld();

    @Accessor("xTransparentOld")
    void avel$setXTransparentOld(double x);

    @Accessor("yTransparentOld")
    void avel$setYTransparentOld(double y);

    @Accessor("zTransparentOld")
    void avel$setZTransparentOld(double z);

    @Invoker("renderEntity")
    void avel$renderEntity(Entity entity, double camX, double camY, double camZ, float partialTick,
            PoseStack poseStack, MultiBufferSource bufferSource);
}
