package dev.elifian.avel.common.baseline;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Renders loaded pack data as indented text without naming its types: records and Avel classes by their fields, maps by sorted
 * key, so the output depends on the data and not on map hash order.
 */
final class AvelBaselineDump {
    private static final int INLINE_LIMIT = 160;
    private static final int UNLIMITED = Integer.MAX_VALUE;
    private static final String INDENT = "  ";

    private AvelBaselineDump() {
    }

    static String text(Object value, String... skippedFields) {
        StringBuilder out = new StringBuilder();
        append(out, "", value, Set.of(skippedFields));
        return out.toString();
    }

    static String line(Object value) {
        String inline = inline(value, UNLIMITED);
        return inline == null ? text(value) : inline;
    }

    private static void append(StringBuilder out, String indent, Object value, Set<String> skipped) {
        String inline = skipped.isEmpty() ? inline(value, INLINE_LIMIT) : null;
        if (inline != null) {
            out.append(indent).append(inline).append('\n');
            return;
        }
        if (value instanceof Map<?, ?> map) {
            for (Map.Entry<?, ?> entry : sortedEntries(map)) appendMember(out, indent, String.valueOf(entry.getKey()), entry.getValue(), Set.of());
        } else if (value instanceof Collection<?> collection) {
            for (Object element : sorted(collection)) append(out, indent, element, Set.of());
        } else if (value != null && value.getClass().isArray()) {
            for (int i = 0; i < Array.getLength(value); i++) append(out, indent, Array.get(value, i), Set.of());
        } else {
            out.append(indent).append(value.getClass().getSimpleName()).append('\n');
            appendFields(out, indent + INDENT, value, skipped);
        }
    }

    private static void appendMember(StringBuilder out, String indent, String name, Object value, Set<String> skipped) {
        String inline = skipped.isEmpty() ? inline(value, INLINE_LIMIT) : null;
        if (inline != null) {
            out.append(indent).append(name).append(": ").append(inline).append('\n');
            return;
        }
        out.append(indent).append(name).append(":\n");
        append(out, indent + INDENT, value, skipped);
    }

    private static void appendFields(StringBuilder out, String indent, Object value, Set<String> skipped) {
        if (value.getClass().isRecord()) {
            for (RecordComponent component : value.getClass().getRecordComponents()) {
                if (!skipped.contains(component.getName())) appendMember(out, indent, component.getName(), read(component, value), Set.of());
            }
            return;
        }
        for (Field field : value.getClass().getDeclaredFields()) {
            boolean isInstanceField = !Modifier.isStatic(field.getModifiers()) && !field.isSynthetic();
            if (isInstanceField && !skipped.contains(field.getName())) appendMember(out, indent, field.getName(), read(field, value), Set.of());
        }
    }

    private static Object read(RecordComponent component, Object record) {
        try {
            component.getAccessor().setAccessible(true);
            return component.getAccessor().invoke(record);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static Object read(Field field, Object owner) {
        try {
            field.setAccessible(true);
            return field.get(owner);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException(exception);
        }
    }

    /** One-line form, or null when the value needs nested lines. */
    private static String inline(Object value, int limit) {
        if (value == null) return "null";
        if (value instanceof CharSequence text) return quote(text.toString());
        if (value instanceof Pattern pattern) return "/" + pattern.pattern() + "/";
        if (value instanceof Number || value instanceof Boolean || value instanceof Character || value instanceof Enum<?>) return value.toString();
        if (value instanceof Map<?, ?> map) return inlineMap(map, limit);
        if (value instanceof Collection<?> collection) return inlineAll(sorted(collection), limit);
        if (value.getClass().isArray()) return inlineAll(arrayElements(value), limit);
        if (value.getClass().isRecord()) return inlineRecord(value, limit);
        if (isAvelObject(value)) return null;
        return quote(String.valueOf(value));
    }

    private static String inlineMap(Map<?, ?> map, int limit) {
        if (map.isEmpty()) return "{}";
        if (limit == UNLIMITED) {
            StringBuilder joined = new StringBuilder("{");
            for (Map.Entry<?, ?> entry : sortedEntries(map)) {
                if (joined.length() > 1) joined.append(", ");
                joined.append(entry.getKey()).append(": ").append(line(entry.getValue()));
            }
            return joined.append('}').toString();
        }
        return null;
    }

    private static String inlineAll(List<?> elements, int limit) {
        StringBuilder joined = new StringBuilder("[");
        for (Object element : elements) {
            String inline = inline(element, limit);
            if (inline == null) return null;
            if (joined.length() > 1) joined.append(", ");
            joined.append(inline);
            if (joined.length() > limit) return null;
        }
        return joined.append(']').toString();
    }

    private static String inlineRecord(Object record, int limit) {
        RecordComponent[] components = record.getClass().getRecordComponents();
        StringBuilder joined = new StringBuilder(record.getClass().getSimpleName()).append('(');
        for (int i = 0; i < components.length; i++) {
            String inline = inline(read(components[i], record), limit);
            if (inline == null) return null;
            if (i > 0) joined.append(", ");
            joined.append(components[i].getName()).append('=').append(inline);
            if (joined.length() > limit) return null;
        }
        return joined.append(')').toString();
    }

    private static boolean isAvelObject(Object value) {
        return value.getClass().getName().startsWith("dev.elifian.");
    }

    private static List<Object> arrayElements(Object array) {
        List<Object> elements = new ArrayList<>(Array.getLength(array));
        for (int i = 0; i < Array.getLength(array); i++) elements.add(Array.get(array, i));
        return elements;
    }

    private static List<?> sorted(Collection<?> collection) {
        List<Object> elements = new ArrayList<>(collection);
        if (!(collection instanceof Set<?>)) return elements;
        elements.sort(Comparator.comparing(String::valueOf));
        return elements;
    }

    private static List<? extends Map.Entry<?, ?>> sortedEntries(Map<?, ?> map) {
        List<Map.Entry<?, ?>> entries = new ArrayList<>(map.entrySet());
        entries.sort(AvelBaselineDump::compareKeys);
        return entries;
    }

    private static int compareKeys(Map.Entry<?, ?> first, Map.Entry<?, ?> second) {
        if (first.getKey() instanceof Integer firstIndex && second.getKey() instanceof Integer secondIndex) return firstIndex.compareTo(secondIndex);
        return String.valueOf(first.getKey()).compareTo(String.valueOf(second.getKey()));
    }

    private static String quote(String text) {
        return '"' + text.replace("\\", "\\\\").replace("\n", "\\n").replace("\r", "\\r").replace("\t", "\\t") + '"';
    }
}
