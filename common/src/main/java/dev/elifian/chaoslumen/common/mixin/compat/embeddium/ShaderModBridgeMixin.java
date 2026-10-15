//#if MC < 1.21.1
//$$ package dev.elifian.chaoslumen.common.mixin.compat.embeddium;
//$$
//$$ import dev.elifian.chaoslumen.common.world.LumenWorld;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.Pseudo;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//$$
//$$ @Pseudo
//$$ @Mixin(targets = "org.embeddedt.embeddium.render.ShaderModBridge", remap = false)
//$$ abstract class ShaderModBridgeMixin {
    //$$ @Inject(method = "emulateLegacyColorBrightnessFormat", at = @At("HEAD"), cancellable = true, require = 0,
            //$$ remap = false)
    //$$ private static void chaosLumen$keepAmbientOcclusionInAlphaWhenSeparate(CallbackInfoReturnable<Boolean> cir) {
        //$$ if (LumenWorld.hasSeparateAo()) {
            //$$ cir.setReturnValue(true);
        //$$ }
    //$$ }
//$$ }
//#endif
