//#if MC < 1.21.1
//$$ package dev.elifian.avel.common.compat.sodium.config;
//$$
//$$ import dev.elifian.avel.common.gui.option.AvelVideoSettings;
//$$ import java.util.Collection;
//$$ import java.util.function.Function;
//$$ import me.jellysquid.mods.sodium.client.gui.options.Option;
//$$ import me.jellysquid.mods.sodium.client.gui.options.OptionFlag;
//$$ import me.jellysquid.mods.sodium.client.gui.options.OptionImpact;
//$$ import me.jellysquid.mods.sodium.client.gui.options.OptionImpl;
//$$ import me.jellysquid.mods.sodium.client.gui.options.control.Control;
//$$ import me.jellysquid.mods.sodium.client.gui.options.storage.OptionStorage;
//$$ import net.minecraft.network.chat.Component;
//$$
//$$ final class AvelCheckedSliderOption implements Option<Integer> {
    //$$ private final OptionImpl<AvelVideoSettings, Integer> slider;
    //$$ private final AvelRowCheckbox.Toggle toggle;
    //$$ private final Control<Integer> control;
//$$
    //$$ AvelCheckedSliderOption(OptionImpl.Builder<AvelVideoSettings, Integer> slider, AvelRowCheckbox.Toggle toggle, Function<Option<Integer>, Control<Integer>> control) {
        //$$ this.slider = slider.setControl(control::apply).build();
        //$$ this.toggle = toggle;
        //$$ this.control = control.apply(this);
    //$$ }
//$$
    //$$ AvelRowCheckbox.Toggle toggle() {
        //$$ return this.toggle;
    //$$ }
//$$
    //$$ @Override
    //$$ public Component getName() {
        //$$ return this.slider.getName();
    //$$ }
//$$
    //$$ @Override
    //$$ public Component getTooltip() {
        //$$ return this.slider.getTooltip();
    //$$ }
//$$
    //$$ @Override
    //$$ public OptionImpact getImpact() {
        //$$ return this.slider.getImpact();
    //$$ }
//$$
    //$$ @Override
    //$$ public Control<Integer> getControl() {
        //$$ return this.control;
    //$$ }
//$$
    //$$ @Override
    //$$ public Integer getValue() {
        //$$ return this.slider.getValue();
    //$$ }
//$$
    //$$ @Override
    //$$ public void setValue(Integer value) {
        //$$ this.slider.setValue(value);
    //$$ }
//$$
    //$$ @Override
    //$$ public void reset() {
        //$$ this.slider.reset();
        //$$ this.toggle.discardPending();
    //$$ }
//$$
    //$$ @Override
    //$$ public OptionStorage<?> getStorage() {
        //$$ return this.slider.getStorage();
    //$$ }
//$$
    //$$ @Override
    //$$ public boolean isAvailable() {
        //$$ return this.toggle.isChecked();
    //$$ }
//$$
    //$$ @Override
    //$$ public boolean hasChanged() {
        //$$ return this.slider.hasChanged() || this.toggle.hasPending();
    //$$ }
//$$
    //$$ @Override
    //$$ public void applyChanges() {
        //$$ if (this.slider.hasChanged()) this.slider.applyChanges();
        //$$ this.toggle.applyPending();
    //$$ }
//$$
    //$$ @Override
    //$$ public Collection<OptionFlag> getFlags() {
        //$$ return this.slider.getFlags();
    //$$ }
//$$ }
//#endif
