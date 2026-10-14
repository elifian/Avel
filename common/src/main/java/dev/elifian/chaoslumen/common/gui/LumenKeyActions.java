package dev.elifian.chaoslumen.common.gui;

import dev.elifian.chaoslumen.common.config.LumenConfig;
import dev.elifian.chaoslumen.common.gui.screen.LumenPackScreen;
import dev.elifian.chaoslumen.common.runtime.LumenRuntimeManager;
import java.util.List;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

public final class LumenKeyActions {
    private LumenKeyActions() {
    }

    public static void handlePresses(Minecraft minecraft) {
        if (consumePresses(LumenKeys.OPEN_PACKS)) {
            minecraft.setScreen(new LumenPackScreen(minecraft.screen));
        }
        if (consumePresses(LumenKeys.TOGGLE_PROFILER)) {
            LumenRuntimeManager manager = LumenRuntimeManager.get();
            manager.setSetting(LumenConfig.PROFILER_OVERLAY, !manager.setting(LumenConfig.PROFILER_OVERLAY));
        }
        if (consumePresses(LumenKeys.RECORD_PROFILE)) {
            LumenRuntimeManager.get().profiler().toggleRecordingToFile();
        }
        if (consumePresses(LumenKeys.TOGGLE_SHADERS)) {
            toggleShaders();
        }
        if (consumePresses(LumenKeys.RELOAD_PACK)) {
            reloadPack();
        }
        if (consumePresses(LumenKeys.NEXT_PACK)) {
            switchPack(1);
        }
        if (consumePresses(LumenKeys.PREVIOUS_PACK)) {
            switchPack(-1);
        }
    }

    private static void toggleShaders() {
        LumenRuntimeManager manager = LumenRuntimeManager.get();
        if (manager.setting(LumenConfig.SHADERS_ENABLED)) {
            manager.selectPack(null);
            announce(Component.translatable("chaoslumen.key.toggle.off"));
            return;
        }
        String pack = manager.configuredPackName();
        if (pack == null) {
            List<String> packs = manager.availablePacks();
            if (packs.isEmpty()) {
                announce(Component.translatable("chaoslumen.key.no_packs"));
                return;
            }
            pack = packs.get(0);
        }
        manager.selectPack(pack);
        announce(Component.translatable("chaoslumen.key.toggle.on", pack));
    }

    private static void reloadPack() {
        LumenRuntimeManager manager = LumenRuntimeManager.get();
        String pack = manager.selectedPackName();
        if (pack == null) {
            announce(Component.translatable("chaoslumen.key.toggle.off"));
            return;
        }
        manager.reload();
        announce(Component.translatable("chaoslumen.key.reload.done", pack));
    }

    private static void switchPack(int direction) {
        LumenRuntimeManager manager = LumenRuntimeManager.get();
        List<String> packs = manager.availablePacks();
        if (packs.isEmpty()) {
            announce(Component.translatable("chaoslumen.key.no_packs"));
            return;
        }
        int current = packs.indexOf(manager.selectedPackName());
        int next = current < 0 ? (direction > 0 ? 0 : packs.size() - 1)
                : Math.floorMod(current + direction, packs.size());
        String pack = packs.get(next);
        manager.selectPack(pack);
        announce(Component.translatable("chaoslumen.key.switched", pack, next + 1, packs.size()));
    }

    private static void announce(Component message) {
        Minecraft.getInstance().gui.setOverlayMessage(message, false);
    }

    private static boolean consumePresses(KeyMapping key) {
        boolean wasPressed = false;
        while (key.consumeClick()) {
            wasPressed = true;
        }
        return wasPressed;
    }
}
