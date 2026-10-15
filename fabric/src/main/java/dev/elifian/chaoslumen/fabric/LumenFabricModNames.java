package dev.elifian.chaoslumen.fabric;

import dev.elifian.chaoslumen.common.gui.LumenModNames;
import net.fabricmc.loader.api.FabricLoader;

public final class LumenFabricModNames implements LumenModNames {
    @Override
    public String modName(String modId) {
        return FabricLoader.getInstance().getModContainer(modId)
                .map(container -> container.getMetadata().getName())
                .orElse(modId);
    }
}
