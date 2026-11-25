package dev.elifian.avel.common.config;

import java.util.List;
import java.util.Map;

/** One object of the client file. */
record AvelSettingGroup(String id, String comment, List<AvelSetting<?>> settings) {
    AvelSettingGroup(String id, String comment, AvelSetting<?>... settings) {
        this(id, comment, List.of(settings));
    }

    String path(AvelSetting<?> setting) {
        return this.id + "." + setting.key();
    }

    boolean knows(String fileKey) {
        for (AvelSetting<?> setting : this.settings) {
            if (setting.knows(fileKey)) return true;
        }
        return false;
    }

    Map<?, ?> section(Map<String, Object> root) {
        return root.get(this.id) instanceof Map<?, ?> section ? section : Map.of();
    }
}
