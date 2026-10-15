package dev.elifian.chaoslumen.neoforge.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.elifian.chaoslumen.common.gui.LumenKeyFactory;
import net.minecraft.client.KeyMapping;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyModifier;

public final class LumenNeoForgeKeyFactory implements LumenKeyFactory {
    @Override
    public KeyMapping createAltCombo(String name, int key, String category) {
        return new KeyMapping(name, KeyConflictContext.IN_GAME, KeyModifier.ALT, InputConstants.Type.KEYSYM, key,
                category);
    }
}
