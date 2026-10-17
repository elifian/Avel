package dev.elifian.avel.forge.client;

import dev.elifian.avel.common.gui.AvelModNames;
import net.minecraftforge.fml.ModList;

public final class AvelForgeModNames implements AvelModNames {
    @Override
    public String modName(String modId) {
        return ModList.get().getModContainerById(modId)
                .map(container -> container.getModInfo().getDisplayName())
                .orElse(modId);
    }
}
