package dev.elifian.chaoslumen.common.gui;

public interface LumenModNames {
    String modName(String modId);

    final class Ids implements LumenModNames {
        @Override
        public String modName(String modId) {
            return modId;
        }
    }
}
