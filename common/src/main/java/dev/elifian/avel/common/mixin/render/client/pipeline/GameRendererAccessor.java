package dev.elifian.avel.common.mixin.render.client.pipeline;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;
//#if MC >= 26.3
//$$ import net.minecraft.client.renderer.state.level.CameraRenderState;
//#else
import java.util.Map;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.ShaderInstance;
import org.spongepowered.asm.mixin.gen.Accessor;
//#endif

@Mixin(GameRenderer.class)
public interface GameRendererAccessor {
//#if MC >= 26.3
    //$$ @Invoker("bobHurt")
    //$$ void avel$bobHurt(CameraRenderState cameraState, PoseStack poseStack);
//$$
    //$$ @Invoker("bobView")
    //$$ void avel$bobView(CameraRenderState cameraState, PoseStack poseStack);
//#else
    @Accessor("renderHand")
    boolean avel$renderHand();

    @Accessor("shaders")
    Map<String, ShaderInstance> avel$shaders();

    @Invoker("getFov")
    double avel$getFov(Camera camera, float partialTick, boolean useFovSetting);

    @Invoker("bobHurt")
    void avel$bobHurt(PoseStack poseStack, float partialTick);

    @Invoker("bobView")
    void avel$bobView(PoseStack poseStack, float partialTick);
//#endif

    @Invoker("shouldRenderBlockOutline")
    boolean avel$shouldRenderBlockOutline();
}
