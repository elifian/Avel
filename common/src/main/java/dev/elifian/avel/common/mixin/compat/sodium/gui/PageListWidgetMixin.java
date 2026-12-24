//#file-if MC >= 1.21.1
package dev.elifian.avel.common.mixin.compat.sodium.gui;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.ref.LocalIntRef;
import dev.elifian.avel.common.gui.sodium.AvelSodiumConfigEntryPoint;
import dev.elifian.avel.common.mixin.compat.sodium.access.CenteredFlatWidgetAccessor;
import it.unimi.dsi.fastutil.objects.Reference2ReferenceMap;
import java.util.Iterator;
import net.caffeinemc.mods.sodium.client.config.structure.Page;
import net.caffeinemc.mods.sodium.client.gui.Colors;
import net.caffeinemc.mods.sodium.client.gui.Dimensioned;
import net.caffeinemc.mods.sodium.client.gui.Layout;
import net.caffeinemc.mods.sodium.client.gui.widgets.PageListWidget;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = PageListWidget.class, remap = false)
abstract class PageListWidgetMixin {
    @Unique
    private static final int avel$DIVIDER_HEIGHT = 16;
    @Unique
    private static final int avel$LINE_GAP = 4;

    @Shadow
    @Final
    private Reference2ReferenceMap<Page, ?> pageToWidget;

    @Unique
    private Page avel$firstIntegration;

    @Inject(method = "rebuild", at = @At("HEAD"))
    private void avel$forgetIntegrationDivider(CallbackInfo ci) {
        this.avel$firstIntegration = null;
    }

    @WrapOperation(method = "rebuild", at = @At(value = "INVOKE", target = "Ljava/util/Iterator;next()Ljava/lang/Object;", ordinal = 1))
    private Object avel$leaveRoomForIntegrationDivider(Iterator<?> pages, Operation<Object> next, @Local(name = "listHeight") LocalIntRef listHeight) {
        Object page = next.call(pages);
        if (this.avel$firstIntegration == null && page instanceof Page sodiumPage && AvelSodiumConfigEntryPoint.isIntegrationPage(sodiumPage.name())) {
            this.avel$firstIntegration = sodiumPage;
            listHeight.set(listHeight.get() + avel$DIVIDER_HEIGHT);
        }
        return page;
    }

//#if MC >= 26.3
    //$$ @Inject(method = "extractRenderState", remap = true, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;disableScissor()V"))
//#else
    @Inject(method = "render", remap = true, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;disableScissor()V"))
//#endif
    private void avel$drawIntegrationDivider(GuiGraphics graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        if (this.avel$firstIntegration == null || !(this.pageToWidget.get(this.avel$firstIntegration) instanceof Dimensioned entry)) {
            return;
        }
        int color = entry instanceof CenteredFlatWidgetAccessor widget ? widget.avel$theme().themeDarker : Colors.FOREGROUND_DISABLED;
        Font font = Minecraft.getInstance().font;
        int top = entry.getY() - avel$DIVIDER_HEIGHT;
        int textX = entry.getX() + Layout.TEXT_LEFT_PADDING;
        int textY = top + (avel$DIVIDER_HEIGHT - font.lineHeight) / 2 + 1;
        graphics.drawString(font, AvelSodiumConfigEntryPoint.INTEGRATIONS_TITLE, textX, textY, color);
        int lineLeft = textX + font.width(AvelSodiumConfigEntryPoint.INTEGRATIONS_TITLE) + avel$LINE_GAP;
        int lineY = top + avel$DIVIDER_HEIGHT / 2;
        graphics.fill(lineLeft, lineY, entry.getLimitX() - Layout.TEXT_LEFT_PADDING, lineY + 1, color);
    }
}
