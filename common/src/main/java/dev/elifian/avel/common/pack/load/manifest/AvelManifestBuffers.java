package dev.elifian.avel.common.pack.load.manifest;

import dev.elifian.avel.common.pack.properties.directive.AvelPassDirectives;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

final class AvelManifestBuffers {
    private static final Set<String> BUFFER_KEYS = Set.of("size", "scale");
    private static final int MAX_BUFFERS = AvelPassDirectives.MAX_BUFFER_OBJECT + 1;
    private static final int SCALE_COMPONENTS = 2;

    private AvelManifestBuffers() {
    }

    static Map<String, Integer> read(AvelManifestObject section, Predicate<String> isUsableName,
            Map<String, String> entries) {
        Map<String, Integer> buffers = new LinkedHashMap<>();
        for (String name : section.keys()) {
            if (!isUsableName.test(name)) {
                section.problem(name, "is not a usable buffer name; it is taken by another resource or a built-in "
                        + "sampler");
                continue;
            }
            if (buffers.size() == MAX_BUFFERS) {
                section.problem(name, "is over the limit of " + MAX_BUFFERS + " buffers");
                return buffers;
            }
            AvelManifestObject definition = section.object(name);
            definition.rejectKeysOtherThan(BUFFER_KEYS);
            String declaration = declaration(definition);
            if (declaration != null) {
                entries.put("bufferObject." + buffers.size(), declaration);
                buffers.put(name, buffers.size());
            }
        }
        return buffers;
    }

    private static String declaration(AvelManifestObject definition) {
        String size = definition.literal("size", null);
        if (size == null || !size.matches("[1-9][0-9]*")) {
            definition.problem("size", "must be a whole number of bytes above zero");
            return null;
        }
        if (!definition.has("scale")) {
            return size;
        }
        List<String> scale = definition.literals("scale");
        if (scale.size() != SCALE_COMPONENTS || !scale.stream().allMatch(AvelManifestImages::isPositiveNumber)) {
            definition.problem("scale", "must be two positive numbers, a fraction of the render size");
            return null;
        }
        return size + " true " + String.join(" ", scale);
    }
}
