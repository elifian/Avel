package dev.elifian.avel.neoforge;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.init.AvelBootstrap;
import dev.elifian.avel.neoforge.client.AvelNeoForgeStageProfiling;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;

@Mod(value = Avel.MOD_ID, dist = Dist.CLIENT)
public final class AvelNeoForge {
    public AvelNeoForge(IEventBus modEventBus) {
        AvelBootstrap.initClient();
        AvelNeoForgeStageProfiling.register();
    }
}
