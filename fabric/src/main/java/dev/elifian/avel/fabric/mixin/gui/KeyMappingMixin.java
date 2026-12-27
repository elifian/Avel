//#file-if MC < 26.3
package dev.elifian.avel.fabric.mixin.gui;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.mojang.blaze3d.platform.InputConstants;
import dev.elifian.avel.common.gui.AvelKeyFactory;
import java.util.Map;
import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(KeyMapping.class)
abstract class KeyMappingMixin {
    @Shadow
    @Final
    private static Map<InputConstants.Key, KeyMapping> MAP;

    @WrapWithCondition(method = "<init>(Ljava/lang/String;Lcom/mojang/blaze3d/platform/InputConstants$Type;ILjava/lang/String;)V", at = @At(value = "INVOKE", target = "Ljava/util/Map;put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"))
    private boolean avel$keepScreenKeyOutOfGameKeysOnCreate(Map<Object, Object> map, Object key, Object mapping) {
        return isGameMapping(map, mapping);
    }

    @WrapWithCondition(method = "resetMapping", at = @At(value = "INVOKE", target = "Ljava/util/Map;put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"))
    private static boolean avel$keepScreenKeyOutOfGameKeysOnReset(Map<Object, Object> map, Object key, Object mapping) {
        return isGameMapping(map, mapping);
    }

    private static boolean isGameMapping(Map<Object, Object> map, Object mapping) {
        return map != (Object) MAP || !(mapping instanceof AvelKeyFactory.ScreenKey);
    }
}
