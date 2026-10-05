package dev.elifian.chaoslumen.fabric;

import dev.elifian.chaoslumen.common.init.ChaosLumenBootstrap;
import net.fabricmc.api.ClientModInitializer;

public final class ChaosLumenFabricClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ChaosLumenBootstrap.initClient();
    }
}
