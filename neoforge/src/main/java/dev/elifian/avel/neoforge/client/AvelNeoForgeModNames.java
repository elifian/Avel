package dev.elifian.avel.neoforge.client;

import dev.elifian.avel.common.gui.AvelModNames;
import net.neoforged.fml.ModList;

public final class AvelNeoForgeModNames implements AvelModNames {
    @Override
    public String modName(String modId) {
        return ModList.get().getModContainerById(modId)
                .map(container -> container.getModInfo().getDisplayName())
                .orElse(modId);
    }
}
