package dev.elifian.chaoslumen.common.gui;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;

public interface LumenKeyFactory {
    KeyMapping createAltCombo(String name, int key, String category);

    final class Vanilla implements LumenKeyFactory {
        @Override
        public KeyMapping createAltCombo(String name, int key, String category) {
            return new KeyMapping(name, InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), category);
        }
    }
}
