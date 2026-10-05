package dev.elifian.chaoslumen.forge;

import dev.elifian.chaoslumen.common.ChaosLumen;
import dev.elifian.chaoslumen.common.init.ChaosLumenBootstrap;
import dev.elifian.chaoslumen.forge.compat.embeddium.LumenEmbeddiumOptions;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLEnvironment;

@Mod(ChaosLumen.MOD_ID)
public final class ChaosLumenForge {
    private static final String EMBEDDIUM_MOD_ID = "embeddium";

    public ChaosLumenForge() {
        if (FMLEnvironment.dist == Dist.CLIENT) {
            ChaosLumenBootstrap.initClient();
            if (ModList.get().isLoaded(EMBEDDIUM_MOD_ID)) {
                LumenEmbeddiumOptions.register();
            }
        }
    }
}
