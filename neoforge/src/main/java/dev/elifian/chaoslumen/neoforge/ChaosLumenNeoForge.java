package dev.elifian.chaoslumen.neoforge;

import dev.elifian.chaoslumen.common.ChaosLumen;
import dev.elifian.chaoslumen.common.init.ChaosLumenBootstrap;
import dev.elifian.chaoslumen.neoforge.client.LumenNeoForgeStageProfiling;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;

@Mod(ChaosLumen.MOD_ID)
public final class ChaosLumenNeoForge {
    public ChaosLumenNeoForge(IEventBus modEventBus) {
        if (FMLEnvironment.dist == Dist.CLIENT) {
            ChaosLumenBootstrap.initClient();
            LumenNeoForgeStageProfiling.register();
        }
    }
}
