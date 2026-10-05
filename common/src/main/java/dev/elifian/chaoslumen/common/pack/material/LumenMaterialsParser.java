package dev.elifian.chaoslumen.common.pack.material;

import dev.elifian.chaoslumen.common.pack.properties.LumenPropertiesParser;
import dev.elifian.chaoslumen.common.pack.properties.LumenPropertiesPreprocessor;
import dev.elifian.chaoslumen.common.pack.source.LumenPackSource;
import java.io.IOException;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class LumenMaterialsParser {
    private static final String SHADERS_FOLDER = "shaders/";
    private static final String BLOCK_FILE = "block.properties";
    private static final String ITEM_FILE = "item.properties";
    private static final String ENTITY_FILE = "entity.properties";
    private static final String LAYER_PREFIX = "layer.";

    private LumenMaterialsParser() {
    }

    public static LumenMaterials parse(LumenPackSource source, Map<String, String> macros, List<String> problems)
            throws IOException {
        Map<String, String> blockEntries = readEntries(source, BLOCK_FILE, macros, problems);
        Map<String, String> itemEntries = readEntries(source, ITEM_FILE, macros, problems);
        Map<String, String> entityEntries = readEntries(source, ENTITY_FILE, macros, problems);
        return new LumenMaterials(matchersById(blockEntries, "block."), matchersById(itemEntries, "item."),
                matchersById(entityEntries, "entity."), renderLayerOverrides(blockEntries));
    }

    private static Map<String, String> readEntries(LumenPackSource source, String fileName, Map<String, String> macros,
            List<String> problems) throws IOException {
        String text = source.read(SHADERS_FOLDER + fileName);
        if (text == null) {
            return Map.of();
        }
        String preprocessed = LumenPropertiesPreprocessor.preprocess(text, macros, fileName, problems);
        return LumenPropertiesParser.readEntries(preprocessed);
    }

    private static Map<String, List<String>> renderLayerOverrides(Map<String, String> blockEntries) {
        Map<String, List<String>> matchersByLayer = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : blockEntries.entrySet()) {
            if (entry.getKey().startsWith(LAYER_PREFIX)) {
                String layer = entry.getKey().substring(LAYER_PREFIX.length());
                matchersByLayer.put(layer, List.copyOf(LumenPropertiesParser.splitWords(entry.getValue())));
            }
        }
        return Collections.unmodifiableMap(matchersByLayer);
    }

    private static Map<Integer, List<String>> matchersById(Map<String, String> entries, String keyPrefix) {
        Map<Integer, List<String>> matchersById = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : entries.entrySet()) {
            Integer id = materialId(entry.getKey(), keyPrefix);
            if (id != null) {
                matchersById.put(id, List.copyOf(LumenPropertiesParser.splitWords(entry.getValue())));
            }
        }
        return Collections.unmodifiableMap(matchersById);
    }

    private static Integer materialId(String key, String keyPrefix) {
        if (!key.startsWith(keyPrefix)) {
            return null;
        }
        try {
            return Integer.parseInt(key.substring(keyPrefix.length()));
        } catch (NumberFormatException exception) {
            return null;
        }
    }
}
