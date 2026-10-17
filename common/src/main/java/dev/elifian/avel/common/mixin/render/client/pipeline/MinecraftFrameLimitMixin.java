package dev.elifian.avel.common.mixin.render.client.pipeline;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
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
    private static final String GAME_RENDERER_RENDER = "Lnet/minecraft/client/renderer/GameRenderer;render(Lnet/minecraft/client/DeltaTracker;Z)V";
    private static final String TIMER_ADVANCE_TIME = "Lnet/minecraft/client/DeltaTracker$Timer;advanceTime(JZ)I";
//#else
    //$$ private static final String GAME_RENDERER_RENDER = "Lnet/minecraft/client/renderer/GameRenderer;render(FJZ)V";
    //$$ private static final String TIMER_ADVANCE_TIME = "Lnet/minecraft/client/Timer;advanceTime(J)I";
//#endif

    @ModifyReturnValue(method = "getFramerateLimit", at = @At("RETURN"))
    private int avel$paceFrames(int vanillaLimit) {
        return AvelRuntimeManager.get().framePacer().limitFramerate((Minecraft) (Object) this, vanillaLimit);
    }

    @ModifyExpressionValue(method = "runTick", at = @At(value = "INVOKE", target = TIMER_ADVANCE_TIME))
    private int avel$recordClientTicks(int ticks) {
        AvelRuntimeManager.get().framePacer().recordClientTicks(ticks);
        return ticks;
    }

    @WrapOperation(method = "runTick", at = @At(value = "INVOKE", target = GAME_RENDERER_RENDER))
//#if MC >= 1.21.1
    private void avel$skipWorldWhileMinimized(GameRenderer renderer, DeltaTracker deltaTracker, boolean renderLevel, Operation<Void> render) {
        render.call(renderer, deltaTracker, renderLevel && this.avel$shouldRenderWorld());
    }
//#else
    //$$ private void avel$skipWorldWhileMinimized(GameRenderer renderer, float partialTick, long nanoTime, boolean renderLevel, Operation<Void> render) {
        //$$ render.call(renderer, partialTick, nanoTime, renderLevel && this.avel$shouldRenderWorld());
    //$$ }
//#endif

    @Unique
    private boolean avel$shouldRenderWorld() {
        return AvelRuntimeManager.get().framePacer().shouldRenderWorld((Minecraft) (Object) this);
    }
}
