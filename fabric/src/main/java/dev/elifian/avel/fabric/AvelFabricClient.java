package dev.elifian.avel.fabric;

import dev.elifian.avel.common.init.AvelBootstrap;
import net.fabricmc.api.ClientModInitializer;

public final class AvelFabricClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        AvelBootstrap.initClient();
    }
}
