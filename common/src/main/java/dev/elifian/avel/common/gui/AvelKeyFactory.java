package dev.elifian.avel.common.gui;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;

public interface AvelKeyFactory {
//#if MC >= 26.3
    //$$ KeyMapping createAltCombo(String name, int key, KeyMapping.Category category);
//#else
    KeyMapping createAltCombo(String name, int key, String category);
//#endif

    final class Vanilla implements AvelKeyFactory {
        @Override
//#if MC >= 26.3
        //$$ public KeyMapping createAltCombo(String name, int key, KeyMapping.Category category) {
//#else
        public KeyMapping createAltCombo(String name, int key, String category) {
//#endif
            return new KeyMapping(name, InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), category);
        }
    }
}
