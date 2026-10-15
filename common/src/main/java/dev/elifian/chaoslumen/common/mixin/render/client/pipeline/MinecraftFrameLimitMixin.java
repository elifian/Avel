package dev.elifian.chaoslumen.common.mixin.render.client.pipeline;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.elifian.chaoslumen.common.runtime.LumenRuntimeManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
//#if MC >= 1.21.1
import net.minecraft.client.DeltaTracker;
//#endif

@Mixin(Minecraft.class)
abstract class MinecraftFrameLimitMixin {
//#if MC >= 1.21.1
    private static final String GAME_RENDERER_RENDER =
            "Lnet/minecraft/client/renderer/GameRenderer;render(Lnet/minecraft/client/DeltaTracker;Z)V";
//#else
    //$$ private static final String GAME_RENDERER_RENDER = "Lnet/minecraft/client/renderer/GameRenderer;render(FJZ)V";
//#endif

    @ModifyReturnValue(method = "getFramerateLimit", at = @At("RETURN"))
    private int chaoslumen$paceFrames(int vanillaLimit) {
        return LumenRuntimeManager.get().framePacer().limitFramerate((Minecraft) (Object) this, vanillaLimit);
    }

    @WrapOperation(method = "runTick", at = @At(value = "INVOKE", target = GAME_RENDERER_RENDER))
//#if MC >= 1.21.1
    private void chaoslumen$skipWorldWhileMinimized(GameRenderer renderer, DeltaTracker deltaTracker,
            boolean renderLevel, Operation<Void> render) {
        render.call(renderer, deltaTracker, renderLevel && this.chaoslumen$shouldRenderWorld());
    }
//#else
    //$$ private void chaoslumen$skipWorldWhileMinimized(GameRenderer renderer, float partialTick, long nanoTime,
            //$$ boolean renderLevel, Operation<Void> render) {
        //$$ render.call(renderer, partialTick, nanoTime, renderLevel && this.chaoslumen$shouldRenderWorld());
    //$$ }
//#endif

    @Unique
    private boolean chaoslumen$shouldRenderWorld() {
        return LumenRuntimeManager.get().framePacer().shouldRenderWorld((Minecraft) (Object) this);
    }
}
