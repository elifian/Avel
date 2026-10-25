package dev.elifian.avel.forge.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.elifian.avel.common.gui.AvelKeyFactory;
import net.minecraft.client.KeyMapping;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.client.settings.KeyModifier;

public final class AvelForgeKeyFactory implements AvelKeyFactory {
    @Override
    public KeyMapping createAltCombo(String name, int key, String category) {
        return new KeyMapping(name, KeyConflictContext.IN_GAME, KeyModifier.ALT, InputConstants.Type.KEYSYM, key, category);
    }

    @Override
    public KeyMapping createScreenKey(String name, int key, String category) {
        return new KeyMapping(name, KeyConflictContext.GUI, InputConstants.Type.KEYSYM, key, category);
    }
}
