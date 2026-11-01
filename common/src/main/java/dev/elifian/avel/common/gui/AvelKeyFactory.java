package dev.elifian.avel.common.gui;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;

public interface AvelKeyFactory {

    final class Vanilla implements AvelKeyFactory {
        @Override
//#if MC >= 26.3
        //$$ public KeyMapping createAltCombo(String name, int key, KeyMapping.Category category) {
//#else
        public KeyMapping createAltCombo(String name, int key, String category) {
//#endif
            return new KeyMapping(name, InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), category);
        }

        @Override
//#if MC >= 26.3
        //$$ public KeyMapping createScreenKey(String name, int key, KeyMapping.Category category) {
//#else
        public KeyMapping createScreenKey(String name, int key, String category) {
//#endif
            return new ScreenKey(name, key, category);
        }
    }

    final class ScreenKey extends KeyMapping {
//#if MC >= 26.3
        //$$ ScreenKey(String name, int key, KeyMapping.Category category) {
//#else
        ScreenKey(String name, int key, String category) {
//#endif
            super(name, InputConstants.Type.KEYSYM, key, category);
        }
    }

//#if MC >= 26.3
    //$$ KeyMapping createAltCombo(String name, int key, KeyMapping.Category category);
//$$
    //$$ KeyMapping createScreenKey(String name, int key, KeyMapping.Category category);
//#else
    KeyMapping createAltCombo(String name, int key, String category);

    KeyMapping createScreenKey(String name, int key, String category);
//#endif
}
