package dev.elifian.avel.common.gui.screen;

import net.minecraft.network.chat.Component;

record AvelOptionPage(String screenKey, int depth, Component title, Component breadcrumb) {
}
