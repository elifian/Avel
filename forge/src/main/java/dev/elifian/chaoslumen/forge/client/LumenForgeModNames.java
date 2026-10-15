package dev.elifian.chaoslumen.forge.client;

import dev.elifian.chaoslumen.common.gui.LumenModNames;
import net.minecraftforge.fml.ModList;

public final class LumenForgeModNames implements LumenModNames {
    @Override
    public String modName(String modId) {
        return ModList.get().getModContainerById(modId)
                .map(container -> container.getModInfo().getDisplayName())
                .orElse(modId);
    }
}
