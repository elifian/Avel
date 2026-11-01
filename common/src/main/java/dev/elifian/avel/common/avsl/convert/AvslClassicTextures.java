package dev.elifian.avel.common.avsl.convert;

import dev.elifian.avel.common.pack.properties.AvelPackProperties;
import dev.elifian.avel.common.runtime.texture.target.AvelTargets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class AvslClassicTextures {
    private static final Map<String, Integer> RAW_TEXTURE_SIZES = Map.of("TEXTURE_2D", 2, "TEXTURE_RECTANGLE", 2, "TEXTURE_3D", 3);
    private static final String COLOR_TEXTURE_PREFIX = "colortex";

    private record Binding(String stage, String sampler, String texture) {
    }

    final List<String> declarations = new ArrayList<>();
    final Set<String> volumeTextures = new HashSet<>();
    private final Map<String, Map<String, String>> texturesByStage = new HashMap<>();
    private final List<String> notes;

    AvslClassicTextures(List<String> notes) {
        this.notes = notes;
    }

    void collect(AvelPackProperties properties) {
        for (Map.Entry<String, String> property : properties.textures().entrySet()) {
            String key = property.getKey();
            String value = property.getValue().strip();
            Binding binding = binding(key);
            if (binding == null) {
                this.notes.add("shaders.properties: " + key + " is not converted");
                continue;
            }
            String declaration = declaration(binding.texture(), value);
            if (declaration == null) {
                this.notes.add("shaders.properties: " + key + " = " + value + " is not converted; declare it as an AvelSL texture");
                continue;
            }
            this.declarations.add(declaration);
            String[] words = value.split("\\s+");
            if (words.length > 1 && words[1].equals("TEXTURE_3D")) this.volumeTextures.add(binding.texture());
            this.texturesByStage.computeIfAbsent(binding.stage(), ignored -> new HashMap<>()).put(binding.sampler(), binding.texture());
        }
    }

    Map<String, String> samplers(String stage, Set<Integer> writtenColorBuffers) {
        Map<String, String> samplers = new HashMap<>(this.texturesByStage.getOrDefault("", Map.of()));
        samplers.putAll(this.texturesByStage.getOrDefault(stage, Map.of()));
        samplers.keySet().removeIf(sampler -> writtenColorBuffers.contains(colorBufferIndex(sampler)));
        return samplers;
    }

    private static int colorBufferIndex(String sampler) {
        if (sampler.startsWith(COLOR_TEXTURE_PREFIX)) {
            return AvelTargets.parseBufferIndex(sampler.substring(COLOR_TEXTURE_PREFIX.length()));
        }
        return AvelTargets.legacyColorBufferIndex(sampler);
    }

    private static Binding binding(String key) {
        String[] parts = key.split("\\.");
        if (key.equals("texture.noise")) return new Binding("", "noisetex", "noisetex_pack");
        if (parts[0].equals("texture") && (parts.length == 3 || parts.length == 4 && parts[3].matches("\\d+"))) {
            return new Binding(parts[1], parts[2], parts[1] + "_" + parts[2]);
        }
        if (parts.length == 2 && parts[0].equals("customTexture")) return new Binding("", parts[1], parts[1]);
        return null;
    }

    private static String declaration(String name, String value) {
        String[] words = value.split("\\s+");
        String path = words[0].startsWith("/") ? words[0].substring(1) : words[0];
        if (path.contains(":")) return null;
        String declaration = "texture " + name + " = \"" + path + "\"";
        if (words.length == 1) return declaration + ";";
        Integer dimensions = RAW_TEXTURE_SIZES.get(words[1]);
        if (dimensions == null || words.length != 5 + dimensions) return null;
        List<String> size = Arrays.asList(words).subList(3, 3 + dimensions);
        return declaration + " format(" + words[2] + ") size(" + String.join(", ", size) + ") pixel(" + words[3 + dimensions] + ", " + words[4 + dimensions] + ");";
    }
}
