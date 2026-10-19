//#if MC < 1.21.1
//$$ package dev.elifian.avel.common.mixin.compat.sodium.gui;
//$$
//$$ import com.mojang.blaze3d.platform.InputConstants;
//$$ import dev.elifian.avel.common.compat.sodium.config.AvelRowCheckbox;
//$$ import me.jellysquid.mods.sodium.client.gui.options.Option;
//$$ import me.jellysquid.mods.sodium.client.gui.options.control.ControlElement;
//$$ import me.jellysquid.mods.sodium.client.gui.options.control.ControlValueFormatter;
//$$ import me.jellysquid.mods.sodium.client.util.Dim2i;
//$$ import net.minecraft.client.gui.GuiGraphics;
//$$ import net.minecraft.client.renderer.Rect2i;
//$$ import org.spongepowered.asm.mixin.Final;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.Shadow;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//$$
//$$ @Mixin(targets = "me.jellysquid.mods.sodium.client.gui.options.control.SliderControl$Button", remap = false)
//$$ abstract class SliderControlButtonMixin extends ControlElement<Integer> {
    //$$ @Shadow
    //$$ @Final
    //$$ private Rect2i sliderBounds;
//$$
    //$$ SliderControlButtonMixin(Option<Integer> option, Dim2i dim) {
        //$$ super(option, dim);
    //$$ }
//$$
    //$$ @Inject(method = "<init>", at = @At("TAIL"), remap = false)
    //$$ private void avel$makeRoomForCheckbox(Option<Integer> option, Dim2i dim, int min, int max, int interval, ControlValueFormatter formatter, CallbackInfo ci) {
        //$$ if (AvelRowCheckbox.sliderToggle(option) != null) {
            //$$ this.sliderBounds.setX(this.sliderBounds.getX() - AvelRowCheckbox.SPACE);
        //$$ }
    //$$ }
//$$
    //$$ @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true, remap = true)
    //$$ private void avel$flipRowCheckbox(double mouseX, double mouseY, int button, CallbackInfoReturnable<Boolean> cir) {
        //$$ AvelRowCheckbox.Toggle toggle = AvelRowCheckbox.sliderToggle(this.option);
        //$$ if (toggle != null && button == InputConstants.MOUSE_BUTTON_LEFT && AvelRowCheckbox.isOver(this.dim, mouseX, mouseY)) {
            //$$ toggle.flip();
            //$$ this.playClickSound();
            //$$ cir.setReturnValue(true);
        //$$ }
    //$$ }
//$$
    //$$ @Inject(method = "render", at = @At("RETURN"), remap = true)
    //$$ private void avel$drawRowCheckbox(GuiGraphics graphics, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        //$$ AvelRowCheckbox.Toggle toggle = AvelRowCheckbox.sliderToggle(this.option);
        //$$ if (toggle != null) {
            //$$ AvelRowCheckbox.draw(graphics, this.dim, toggle.isChecked(), true, AvelRowCheckbox.ACCENT_COLOR);
        //$$ }
    //$$ }
//$$ }
//#endif
