//#if MC < 1.21.1
//$$ package dev.elifian.avel.common.mixin.compat.embeddium;
//$$
//$$ import dev.elifian.avel.common.Avel;
//$$ import me.jellysquid.mods.sodium.client.util.Dim2i;
//$$ import net.minecraft.resources.ResourceLocation;
//$$ import org.spongepowered.asm.mixin.Final;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.Mutable;
//$$ import org.spongepowered.asm.mixin.Pseudo;
//$$ import org.spongepowered.asm.mixin.Shadow;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//$$
//$$ @Pseudo
//$$ @Mixin(targets = "org.embeddedt.embeddium.gui.frame.tab.TabHeaderWidget", remap = false)
//$$ abstract class TabHeaderWidgetMixin {
    //$$ private static final ResourceLocation AVEL_TAB_ICON = Avel.id("icon/18.png");
//$$
    //$$ @Shadow
    //$$ @Final
    //$$ @Mutable
    //$$ private ResourceLocation logoTexture;
//$$
    //$$ @Inject(method = "<init>", at = @At("TAIL"), require = 0, remap = false)
    //$$ private void avel$useTabSizedIcon(Dim2i dim, String modId, CallbackInfo ci) {
        //$$ if (Avel.MOD_ID.equals(modId)) {
            //$$ this.logoTexture = AVEL_TAB_ICON;
        //$$ }
    //$$ }
//$$ }
//#endif
