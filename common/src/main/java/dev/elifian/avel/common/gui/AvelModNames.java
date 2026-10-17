package dev.elifian.avel.common.gui;

public interface AvelModNames {
    String modName(String modId);

    final class Ids implements AvelModNames {
        @Override
        public String modName(String modId) {
            return modId;
        }
    }
}
