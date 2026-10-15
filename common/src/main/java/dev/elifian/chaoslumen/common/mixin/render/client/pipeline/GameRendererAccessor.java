package dev.elifian.chaoslumen.common.mixin.render.client.pipeline;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.Map;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(GameRenderer.class)
public interface GameRendererAccessor {
    @Accessor("renderHand")
    boolean chaoslumen$renderHand();

    @Accessor("shaders")
    Map<String, ShaderInstance> chaoslumen$shaders();

    @Invoker("getFov")
    double chaoslumen$getFov(Camera camera, float partialTick, boolean useFovSetting);

    @Invoker("bobHurt")
    void chaoslumen$bobHurt(PoseStack poseStack, float partialTick);

    @Invoker("bobView")
    void chaoslumen$bobView(PoseStack poseStack, float partialTick);

    @Invoker("shouldRenderBlockOutline")
    boolean chaoslumen$shouldRenderBlockOutline();
}
