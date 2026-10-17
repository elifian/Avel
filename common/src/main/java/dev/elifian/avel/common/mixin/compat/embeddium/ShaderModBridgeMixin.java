//#if MC < 1.21.1
//$$ package dev.elifian.avel.common.mixin.compat.embeddium;
//$$
//$$ import dev.elifian.avel.common.world.AvelWorld;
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
    //$$ private static void avel$keepAmbientOcclusionInAlphaWhenSeparate(CallbackInfoReturnable<Boolean> cir) {
        //$$ if (AvelWorld.hasSeparateAo()) {
            //$$ cir.setReturnValue(true);
        //$$ }
    //$$ }
//$$ }
//#endif
