package dev.elifian.avel.common.mixin.render.client.pipeline;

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
    boolean avel$renderHand();

    @Accessor("shaders")
    Map<String, ShaderInstance> avel$shaders();

    @Invoker("getFov")
    double avel$getFov(Camera camera, float partialTick, boolean useFovSetting);

    @Invoker("bobHurt")
    void avel$bobHurt(PoseStack poseStack, float partialTick);

    @Invoker("bobView")
    void avel$bobView(PoseStack poseStack, float partialTick);

    @Invoker("shouldRenderBlockOutline")
    boolean avel$shouldRenderBlockOutline();
}
