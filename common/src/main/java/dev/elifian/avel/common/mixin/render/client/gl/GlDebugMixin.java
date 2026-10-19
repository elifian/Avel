//#file-if MC < 26.3
package dev.elifian.avel.common.mixin.render.client.gl;

import com.llamalad7.mixinextras.injector.WrapWithCondition;
import com.mojang.blaze3d.platform.GlDebug;
import dev.elifian.avel.common.debug.AvelGlDebug;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(GlDebug.class)
public abstract class GlDebugMixin {
    @WrapWithCondition(method = "printDebugLog", at = @At(value = "INVOKE",
            target = "Lorg/slf4j/Logger;info(Ljava/lang/String;Ljava/lang/Object;)V", remap = false))
    private static boolean avel$deduplicate(Logger logger, String format, Object entry) {
        return AvelGlDebug.shouldLog(entry);
    }
}
