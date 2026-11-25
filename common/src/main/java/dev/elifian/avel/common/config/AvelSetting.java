package dev.elifian.avel.common.config;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

/** One declared value of the client file: key, default, English comment and the file round trip. The value lives in the {@link AvelConfigFile} snapshot. */
public final class AvelSetting<T> {
    private final String key;
    private final String comment;
    private final T defaultValue;
    private final String expected;
    private final String accepted;
    private final Function<Object, T> parser;
    private final Function<T, String> literal;
    private final UnaryOperator<T> limiter;
    private final UnaryOperator<T> normalizer;
    private @Nullable String formerKey;

    private AvelSetting(String key, String comment, T defaultValue, String expected, String accepted, Function<Object, T> parser, Function<T, String> literal, UnaryOperator<T> limiter, UnaryOperator<T> normalizer) {
        this.key = key;
        this.comment = comment;
        this.defaultValue = defaultValue;
        this.expected = expected;
        this.accepted = accepted;
        this.parser = parser;
        this.literal = literal;
        this.limiter = limiter;
        this.normalizer = normalizer;
    }

    public static AvelSetting<Boolean> flag(String key, boolean defaultValue, String comment) {
        return new AvelSetting<>(key, comment, defaultValue, "true or false", "true or false", raw -> raw instanceof Boolean flag ? flag : null, String::valueOf, UnaryOperator.identity(), UnaryOperator.identity());
    }

    public static AvelSetting<Integer> integer(String key, int defaultValue, String comment) {
        return new AvelSetting<>(key, comment, defaultValue, "a whole number", "any whole number", AvelSetting::wholeNumber, String::valueOf, UnaryOperator.identity(), UnaryOperator.identity());
    }

    public static AvelSetting<Integer> integer(String key, int defaultValue, int min, int max, String comment) {
        return integer(key, defaultValue, comment).limitedBy(value -> Mth.clamp(value, min, max), min + " to " + max, "a whole number from " + min + " to " + max);
    }

    public static AvelSetting<Float> decimal(String key, float defaultValue, String comment) {
        return new AvelSetting<>(key, comment, defaultValue, "a number", "any number", AvelSetting::decimalNumber, AvelJson5Writer::number, UnaryOperator.identity(), UnaryOperator.identity());
    }

    public static AvelSetting<Float> decimal(String key, float defaultValue, float min, float max, String comment) {
        String range = AvelJson5Writer.number(min) + " to " + AvelJson5Writer.number(max);
        return decimal(key, defaultValue, comment).limitedBy(value -> Mth.clamp(value, min, max), range, "a number from " + range);
    }

    public static AvelSetting<String> name(String key, String comment) {
        return new AvelSetting<>(key, comment, null, "text", "text or null", raw -> raw instanceof String text ? text : null, text -> text == null ? "null" : AvelJson5Writer.string(text), UnaryOperator.identity(), UnaryOperator.identity());
    }

    public static AvelSetting<Set<String>> names(String key, String comment) {
        return new AvelSetting<>(key, comment, Set.of(), "a list of texts", "a list of texts", AvelSetting::nameList, AvelSetting::namesLiteral, UnaryOperator.identity(), AvelSetting::sortedNames);
    }

    public static AvelSetting<Map<String, Set<String>>> namesByOwner(String key, String comment) {
        return new AvelSetting<>(key, comment, Map.of(), "an object of lists of texts", "an object of lists of texts", AvelSetting::nameListsByOwner, AvelSetting::namesByOwnerLiteral, UnaryOperator.identity(), AvelSetting::sortedNamesByOwner);
    }

    /** Values the limiter changes are out of range: the file load reports them and takes the limited value. */
    public AvelSetting<T> limitedBy(UnaryOperator<T> limiter, String accepted, String expected) {
        UnaryOperator<T> combined = value -> limiter.apply(this.limiter.apply(value));
        return new AvelSetting<>(this.key, this.comment, this.defaultValue, expected, accepted, this.parser, this.literal, combined, this.normalizer);
    }

    /** Canonical form of every accepted value, applied silently. */
    public AvelSetting<T> normalizedBy(UnaryOperator<T> normalizer) {
        UnaryOperator<T> combined = value -> normalizer.apply(this.normalizer.apply(value));
        return new AvelSetting<>(this.key, this.comment, this.defaultValue, this.expected, this.accepted, this.parser, this.literal, this.limiter, combined);
    }

    /** A file that still holds the value under {@code key} gives it. */
    public AvelSetting<T> formerly(String key) {
        this.formerKey = key;
        return this;
    }

    public String key() {
        return this.key;
    }

    public String comment() {
        return this.comment;
    }

    public T defaultValue() {
        return this.defaultValue;
    }

    T normalize(T value) {
        return this.normalizer.apply(this.limiter.apply(value));
    }

    boolean knows(String fileKey) {
        return fileKey.equals(this.key) || fileKey.equals(this.formerKey);
    }

    String fileComment() {
        return this.comment + " Accepts " + this.accepted + ", default " + this.literal.apply(this.defaultValue) + ".";
    }

    String written(T value) {
        return this.literal.apply(value);
    }

    /** Takes the value from its file section into {@code values} and returns the problem to report, or null. A missing key gives the default. */
    @Nullable String load(Map<?, ?> section, Map<AvelSetting<?>, Object> values) {
        Object raw = section.get(this.key);
        if (raw == null && this.formerKey != null) raw = section.get(this.formerKey);
        if (raw == null) {
            values.remove(this);
            return null;
        }
        T parsed = this.parser.apply(raw);
        if (parsed == null) return "must be " + this.expected + ", keeping " + this.literal.apply(current(values));
        T limited = this.limiter.apply(parsed);
        values.put(this, this.normalizer.apply(limited));
        return limited.equals(parsed) ? null : "is outside " + this.accepted + ", using " + this.literal.apply(limited);
    }

    @SuppressWarnings("unchecked")
    T current(Map<AvelSetting<?>, Object> values) {
        // a value is only ever stored under its own setting
        return values.containsKey(this) ? (T) values.get(this) : this.defaultValue;
    }

    private static @Nullable Integer wholeNumber(Object raw) {
        if (!(raw instanceof Number number)) return null;
        double whole = number.doubleValue();
        if (whole != Math.rint(whole)) return null;
        return (int) Mth.clamp(whole, Integer.MIN_VALUE, Integer.MAX_VALUE);
    }

    private static @Nullable Float decimalNumber(Object raw) {
        if (!(raw instanceof Number number) || Double.isNaN(number.doubleValue())) return null;
        return number.floatValue();
    }

    private static @Nullable Set<String> nameList(Object raw) {
        if (!(raw instanceof List<?> list)) return null;
        Set<String> names = new TreeSet<>();
        for (Object element : list) {
            if (!(element instanceof String name)) return null;
            names.add(name);
        }
        return names;
    }

    private static @Nullable Map<String, Set<String>> nameListsByOwner(Object raw) {
        if (!(raw instanceof Map<?, ?> object)) return null;
        Map<String, Set<String>> namesByOwner = new TreeMap<>();
        for (Map.Entry<?, ?> owner : object.entrySet()) {
            Set<String> names = nameList(owner.getValue());
            if (names == null) return null;
            namesByOwner.put(owner.getKey().toString(), names);
        }
        return namesByOwner;
    }

    private static String namesLiteral(Set<String> names) {
        List<String> literals = new ArrayList<>();
        for (String name : names) literals.add(AvelJson5Writer.string(name));
        return "[" + String.join(", ", literals) + "]";
    }

    private static String namesByOwnerLiteral(Map<String, Set<String>> namesByOwner) {
        List<String> entries = new ArrayList<>();
        namesByOwner.forEach((owner, names) -> entries.add(AvelJson5Writer.string(owner) + ": " + namesLiteral(names)));
        return "{" + String.join(", ", entries) + "}";
    }

    private static Set<String> sortedNames(Set<String> names) {
        return Collections.unmodifiableSet(new TreeSet<>(names));
    }

    private static Map<String, Set<String>> sortedNamesByOwner(Map<String, Set<String>> namesByOwner) {
        Map<String, Set<String>> sorted = new TreeMap<>();
        namesByOwner.forEach((owner, names) -> {
            if (!names.isEmpty()) sorted.put(owner, sortedNames(names));
        });
        return Collections.unmodifiableMap(sorted);
    }
}
