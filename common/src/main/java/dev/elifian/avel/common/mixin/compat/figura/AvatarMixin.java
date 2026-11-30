//#file-if MC < 26.3
package dev.elifian.avel.common.mixin.compat.figura;

import dev.elifian.avel.common.runtime.shadow.AvelShadowEntities;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "org.figuramc.figura.avatar.Avatar", remap = false)
abstract class AvatarMixin {
    @Unique
    private static final String RENDER_EVENT = "RENDER";
    @Unique
    private static final String POST_RENDER_EVENT = "POST_RENDER";

    @Inject(method = "run(Ljava/lang/Object;Lorg/figuramc/figura/avatar/Avatar$Instructions;[Ljava/lang/Object;)Lorg/luaj/vm2/Varargs;", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void avel$skipShadowRenderEvents(Object event, @Coerce Object instructions, Object[] args, CallbackInfoReturnable<Object> cir) {
        if (AvelShadowEntities.drawingBuffers() != null && (RENDER_EVENT.equals(event) || POST_RENDER_EVENT.equals(event))) {
            cir.setReturnValue(null);
        }
    }
}
