package dev.elifian.chaoslumen.forge.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.elifian.chaoslumen.common.gui.LumenKeyFactory;
import net.minecraft.client.KeyMapping;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.client.settings.KeyModifier;

public final class LumenForgeKeyFactory implements LumenKeyFactory {
    @Override
    public KeyMapping createAltCombo(String name, int key, String category) {
        return new KeyMapping(name, KeyConflictContext.IN_GAME, KeyModifier.ALT, InputConstants.Type.KEYSYM, key,
                category);
    }
}
