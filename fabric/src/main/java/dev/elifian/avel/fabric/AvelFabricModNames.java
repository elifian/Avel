package dev.elifian.avel.fabric;

import dev.elifian.avel.common.gui.AvelModNames;
import net.fabricmc.loader.api.FabricLoader;

public final class AvelFabricModNames implements AvelModNames {
    @Override
    public String modName(String modId) {
        return FabricLoader.getInstance().getModContainer(modId)
                .map(container -> container.getMetadata().getName())
                .orElse(modId);
    }
}
