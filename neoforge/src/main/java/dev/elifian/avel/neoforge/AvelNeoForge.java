package dev.elifian.avel.neoforge;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.init.AvelBootstrap;
import dev.elifian.avel.neoforge.client.AvelNeoForgeStageProfiling;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;

@Mod(Avel.MOD_ID)
public final class AvelNeoForge {
    public AvelNeoForge(IEventBus modEventBus) {
        if (FMLEnvironment.dist == Dist.CLIENT) {
            AvelBootstrap.initClient();
            AvelNeoForgeStageProfiling.register();
        }
    }
}
