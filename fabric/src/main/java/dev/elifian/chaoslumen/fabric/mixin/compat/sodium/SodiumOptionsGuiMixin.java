//#if MC < 1.21.1
//$$ package dev.elifian.chaoslumen.fabric.mixin.compat.sodium;
//$$
//$$ import dev.elifian.chaoslumen.common.compat.sodium.config.LumenSodiumOptionPages;
//$$ import java.util.List;
//$$ import me.jellysquid.mods.sodium.client.gui.SodiumOptionsGUI;
//$$ import me.jellysquid.mods.sodium.client.gui.options.OptionPage;
//$$ import net.minecraft.client.gui.screens.Screen;
//$$ import org.spongepowered.asm.mixin.Final;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.Shadow;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//$$
//$$ @Mixin(value = SodiumOptionsGUI.class, remap = false)
//$$ abstract class SodiumOptionsGuiMixin {
    //$$ @Shadow
    //$$ @Final
    //$$ private List<OptionPage> pages;
//$$
    //$$ @Inject(method = "<init>", at = @At("RETURN"), remap = false)
    //$$ private void chaosLumen$appendLumenPagesAfterSodiumPages(Screen previousScreen, CallbackInfo ci) {
        //$$ for (LumenSodiumOptionPages.Page page : LumenSodiumOptionPages.createPages()) {
            //$$ this.pages.add(new OptionPage(page.title(), page.groups()));
        //$$ }
    //$$ }
//$$ }
//#endif
