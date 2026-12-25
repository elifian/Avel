package dev.elifian.avel.common.gui;

import dev.elifian.avel.common.config.AvelConfig;
import dev.elifian.avel.common.gui.screen.AvelPipelineScreen;
import dev.elifian.avel.common.gui.screen.AvelSettingsScreen;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import java.util.List;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

public final class AvelKeyActions {
    private AvelKeyActions() {
    }

    public static void handlePresses(Minecraft minecraft) {
        if (consumePresses(AvelKeys.OPEN_PACKS)) minecraft.setScreen(new AvelSettingsScreen(minecraft.screen));
        if (consumePresses(AvelKeys.PIPELINE)) minecraft.setScreen(new AvelPipelineScreen(minecraft.screen));
        if (consumePresses(AvelKeys.TOGGLE_PROFILER)) {
            AvelRuntimeManager manager = AvelRuntimeManager.get();
            manager.setSetting(AvelConfig.PROFILER_OVERLAY, !manager.setting(AvelConfig.PROFILER_OVERLAY));
        }
        if (consumePresses(AvelKeys.RECORD_PROFILE)) AvelRuntimeManager.get().profiler().toggleRecordingToFile();
        if (!AvelRuntimeManager.get().canRunPacks()) {
            if (consumePresses(AvelKeys.TOGGLE_SHADERS) | consumePresses(AvelKeys.RELOAD_PACK)
                    | consumePresses(AvelKeys.NEXT_PACK) | consumePresses(AvelKeys.PREVIOUS_PACK)) {
                announce(Component.translatable("avel.packs.unsupported_backend"));
            }
            return;
        }
        if (consumePresses(AvelKeys.TOGGLE_SHADERS)) toggleShaders();
        if (consumePresses(AvelKeys.RELOAD_PACK)) reloadPack();
        if (consumePresses(AvelKeys.NEXT_PACK)) switchPack(1);
        if (consumePresses(AvelKeys.PREVIOUS_PACK)) switchPack(-1);
    }

    private static void toggleShaders() {
        AvelRuntimeManager manager = AvelRuntimeManager.get();
        if (manager.setting(AvelConfig.SHADERS_ENABLED)) {
            manager.selectPack(null);
            announce(Component.translatable("avel.key.toggle.off"));
            return;
        }
        String pack = manager.configuredPackName();
        if (pack == null) {
            List<String> packs = manager.availablePacks();
            if (packs.isEmpty()) {
                announce(Component.translatable("avel.key.no_packs"));
                return;
            }
            pack = packs.get(0);
        }
        manager.selectPack(pack);
        announce(Component.translatable("avel.key.toggle.on", pack));
    }

    private static void reloadPack() {
        AvelRuntimeManager manager = AvelRuntimeManager.get();
        String pack = manager.selectedPackName();
        if (pack == null) {
            announce(Component.translatable("avel.key.toggle.off"));
            return;
        }
        manager.reload();
        announce(Component.translatable("avel.key.reload.done", pack));
    }

    private static void switchPack(int direction) {
        AvelRuntimeManager manager = AvelRuntimeManager.get();
        List<String> packs = manager.availablePacks();
        if (packs.isEmpty()) {
            announce(Component.translatable("avel.key.no_packs"));
            return;
        }
        int current = packs.indexOf(manager.selectedPackName());
        int next = current < 0 ? (direction > 0 ? 0 : packs.size() - 1) : Math.floorMod(current + direction, packs.size());
        String pack = packs.get(next);
        manager.selectPack(pack);
        announce(Component.translatable("avel.key.switched", pack, next + 1, packs.size()));
    }

    private static void announce(Component message) {
        Minecraft.getInstance().gui.setOverlayMessage(message, false);
    }

    private static boolean consumePresses(KeyMapping key) {
        boolean wasPressed = false;
        while (key.consumeClick()) wasPressed = true;
        return wasPressed;
    }
}
