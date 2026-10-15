package dev.elifian.chaoslumen.neoforge.client;

import dev.elifian.chaoslumen.common.gui.LumenModNames;
import net.neoforged.fml.ModList;

public final class LumenNeoForgeModNames implements LumenModNames {
    @Override
    public String modName(String modId) {
        return ModList.get().getModContainerById(modId)
                .map(container -> container.getModInfo().getDisplayName())
                .orElse(modId);
    }
}
