package dev.elifian.avel.neoforge.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.elifian.avel.common.gui.AvelKeyFactory;
import net.minecraft.client.KeyMapping;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyModifier;

public final class AvelNeoForgeKeyFactory implements AvelKeyFactory {
    @Override
//#if MC >= 26.3
    //$$ public KeyMapping createAltCombo(String name, int key, KeyMapping.Category category) {
//#else
    public KeyMapping createAltCombo(String name, int key, String category) {
//#endif
        return new KeyMapping(name, KeyConflictContext.IN_GAME, KeyModifier.ALT, InputConstants.Type.KEYSYM, key, category);
    }

    @Override
//#if MC >= 26.3
    //$$ public KeyMapping createScreenKey(String name, int key, KeyMapping.Category category) {
//#else
    public KeyMapping createScreenKey(String name, int key, String category) {
//#endif
        return new KeyMapping(name, KeyConflictContext.GUI, InputConstants.Type.KEYSYM, key, category);
    }
}
