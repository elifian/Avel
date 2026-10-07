package dev.elifian.chaoslumen.common.mixin.render.client;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.elifian.chaoslumen.common.runtime.LumenRuntimeManager;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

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

    @ModifyArg(method = "runTick", at = @At(value = "INVOKE", target = GAME_RENDERER_RENDER))
    private boolean chaoslumen$skipWorldWhileMinimized(boolean renderLevel) {
        return renderLevel && LumenRuntimeManager.get().framePacer().shouldRenderWorld((Minecraft) (Object) this);
    }
}
