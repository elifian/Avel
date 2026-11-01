package dev.elifian.avel.common.avsl.convert;

import dev.elifian.avel.common.avsl.parse.AvslTokens;
import dev.elifian.avel.common.pack.properties.AvelPackProperties;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class AvslClassicProperties {
    static final List<String> LEGACY_BUFFERS = List.of("gcolor", "gdepth", "gnormal", "composite", "gaux1", "gaux2", "gaux3", "gaux4");
    private static final Pattern BUFFER_NAME = Pattern.compile("colortex(\\d+)|(gcolor|gdepth|gnormal|composite|gaux1|gaux2|gaux3|gaux4)");
    private static final String SIZE_BUFFER = "size.buffer.";
    private static final List<String> UNCONVERTED_PROPERTIES = List.of("scale.", "flip.", "image.", "bufferObject.", "alphaTest.", "indirect.");

    record TargetScale(String width, String height, String when) {
    }

    private record Block(String condition, String earlierTests, String test) {
        static Block opening(String test) {
            return new Block(test, null, test);
        }

        Block nextBranch(String test, boolean isElif) {
            String earlier = (this.earlierTests == null ? "" : this.earlierTests + " || ") + "(" + this.test + ")";
            return new Block("!(" + earlier + ")" + (isElif ? " && (" + test + ")" : ""), earlier, test);
        }
    }

    private final AvelPackProperties properties;
    private final AvslClassicOptions options;
    private final List<String> notes;
    private final Map<String, String> enabledConditions = new HashMap<>();
    private final Map<Integer, List<TargetScale>> targetScales = new HashMap<>();
    private final Map<Integer, List<String>> targetSizes = new HashMap<>();

    AvslClassicProperties(AvelPackProperties properties, AvslClassicOptions options, List<String> notes) {
        this.properties = properties;
        this.options = options;
        this.notes = notes;
    }

    static int bufferIndex(String buffer) {
        Matcher name = BUFFER_NAME.matcher(buffer);
        if (!name.matches()) return -1;
        return name.group(1) != null ? Integer.parseInt(name.group(1)) : LEGACY_BUFFERS.indexOf(name.group(2));
    }

    void readConditions(String propertiesText) {
        List<Block> blocks = new ArrayList<>();
        for (String line : propertiesText.split("\\R")) {
            String stripped = line.strip();
            if (stripped.startsWith("#")) readDirective(stripped.substring(1).strip(), blocks);
            else readProperty(line, blocks);
        }
    }

    private static void readDirective(String directive, List<Block> blocks) {
        String keyword = directive.split("\\s+", 2)[0];
        String argument = directive.substring(keyword.length()).strip();
        switch (keyword) {
            case "if" -> blocks.add(Block.opening(argument));
            case "ifdef" -> blocks.add(Block.opening("defined(" + argument + ")"));
            case "ifndef" -> blocks.add(Block.opening("!defined(" + argument + ")"));
            case "elif", "else" -> {
                if (!blocks.isEmpty()) {
                    blocks.add(blocks.remove(blocks.size() - 1).nextBranch(argument, keyword.equals("elif")));
                }
            }
            case "endif" -> {
                if (!blocks.isEmpty()) blocks.remove(blocks.size() - 1);
            }
            default -> {
            }
        }
    }

    private void readProperty(String line, List<Block> blocks) {
        int equals = line.indexOf('=');
        if (equals <= 0) return;
        String key = line.substring(0, equals).strip();
        String value = line.substring(equals + 1).strip();
        List<String> guards = new ArrayList<>();
        for (Block block : blocks) guards.add("(" + block.condition() + ")");
        String guard = guards.isEmpty() ? null : String.join(" && ", guards);
        if (key.startsWith(SIZE_BUFFER)) readTargetScale(key, value, guard);
        else if (key.startsWith("program.") && key.endsWith(".enabled")) readEnabled(key, value, guard);
    }

    private void readEnabled(String key, String value, String guard) {
        String previous = this.enabledConditions.getOrDefault(key, "true");
        this.enabledConditions.put(key, guard == null ? value : "(" + guard + " && (" + value + ")) || (!(" + guard + ") && (" + previous + "))");
    }

    private void readTargetScale(String key, String value, String guard) {
        int index = bufferIndex(key.substring(SIZE_BUFFER.length()));
        String[] size = value.split("\\s+");
        if (index < 0 || size.length != 2) {
            this.notes.add("shaders.properties: " + key + " = " + value + " is not converted; it needs a buffer and two numbers");
            return;
        }
        if (!size[0].contains(".") && !size[1].contains(".")) {
            readTargetSize(key, value, guard, index, size);
            return;
        }
        String when = guard == null ? null : optionCondition(guard, key + " = " + value, "the size is left out");
        if (guard != null && when == null) return;
        if (guard != null && this.targetSizes.containsKey(index)) {
            this.notes.add("shaders.properties: " + key + " = " + value + " is not converted; the buffer has a fixed size and AVSL can't combine it with a scale");
            return;
        }
        this.targetSizes.remove(index);
        List<TargetScale> scales = this.targetScales.computeIfAbsent(index, buffer -> new ArrayList<>());
        if (when == null) scales.clear();
        scales.add(0, new TargetScale(size[0], size[1], when));
    }

    private void readTargetSize(String key, String value, String guard, int index, String[] size) {
        if (guard != null) {
            this.notes.add("shaders.properties: " + key + " = " + value + " is not converted; a fixed target size can't depend on options");
            return;
        }
        this.targetScales.remove(index);
        this.targetSizes.put(index, List.of(size[0], size[1]));
    }

    void applyTemporalSwitches(Map<String, String> temporalOptions) {
        for (Map.Entry<String, String> temporal : temporalOptions.entrySet()) {
            if (!temporal.getKey().startsWith("program.")) continue;
            String program = temporal.getKey().substring(temporal.getKey().lastIndexOf('/') + 1).replaceFirst("^program\\.", "");
            this.enabledConditions.put("program." + program + ".enabled", temporal.getValue());
        }
    }

    List<TargetScale> targetScales(int buffer) {
        return this.targetScales.getOrDefault(buffer, List.of());
    }

    List<String> targetSize(int buffer) {
        return this.targetSizes.getOrDefault(buffer, List.of());
    }

    boolean isConditional(String program) {
        return this.enabledConditions.containsKey("program." + program + ".enabled");
    }

    String when(String program) {
        String condition = this.enabledConditions.get("program." + program + ".enabled");
        return condition == null ? null : optionCondition(condition, "program." + program + ".enabled = " + condition, "the pass always runs");
    }

    private String optionCondition(String condition, String property, String outcome) {
        String expression = condition.replaceAll("\\bdefined\\b", "").strip();
        for (AvslTokens.Token token : AvslTokens.tokenize(expression)) {
            if (token.isIdentifier() && !this.options.contains(token.text()) && !token.text().equals("true") && !token.text().equals("false")) {
                this.notes.add("shaders.properties: " + property + " names " + token.text() + ", which is not an option; " + outcome);
                return null;
            }
        }
        return expression;
    }

    String blend(String program, String targetPrefix) {
        List<String> parts = new ArrayList<>();
        String whole = this.properties.raw().get("blend." + program);
        if (whole != null) parts.add(whole.strip());
        String prefix = "blend." + program + ".";
        for (Map.Entry<String, String> property : this.properties.raw().entrySet()) {
            if (!property.getKey().startsWith(prefix)) continue;
            int index = bufferIndex(property.getKey().substring(prefix.length()));
            if (index < 0) {
                this.notes.add("shaders.properties: " + property.getKey() + " names no color buffer; dropped");
                continue;
            }
            parts.add(targetPrefix + index + ": " + property.getValue().strip());
        }
        return parts.isEmpty() ? null : String.join(", ", parts);
    }

    void noteUnconverted() {
        for (String key : this.properties.raw().keySet()) {
            for (String prefix : UNCONVERTED_PROPERTIES) {
                if (key.startsWith(prefix)) this.notes.add("shaders.properties: " + key + " is not converted");
            }
            if (key.startsWith("program.") && key.contains("/")) {
                this.notes.add("shaders.properties: " + key + " is not converted; AvelSL passes are the same in every dimension");
            }
        }
    }
}
