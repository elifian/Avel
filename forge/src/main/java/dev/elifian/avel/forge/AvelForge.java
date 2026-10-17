package dev.elifian.avel.forge;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.init.AvelBootstrap;
import dev.elifian.avel.forge.compat.embeddium.AvelEmbeddiumOptions;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLEnvironment;

@Mod(Avel.MOD_ID)
public final class AvelForge {
    private static final String EMBEDDIUM_MOD_ID = "embeddium";

    public AvelForge() {
        if (FMLEnvironment.dist == Dist.CLIENT) {
            AvelBootstrap.initClient();
            if (ModList.get().isLoaded(EMBEDDIUM_MOD_ID)) {
                AvelEmbeddiumOptions.register();
            }
        }
    }
}
