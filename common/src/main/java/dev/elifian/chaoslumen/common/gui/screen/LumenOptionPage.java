package dev.elifian.chaoslumen.common.gui.screen;

import net.minecraft.network.chat.Component;

record LumenOptionPage(String screenKey, int depth, Component title, Component breadcrumb) {
}
