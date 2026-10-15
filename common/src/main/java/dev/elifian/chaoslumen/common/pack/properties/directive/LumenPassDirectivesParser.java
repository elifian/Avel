package dev.elifian.chaoslumen.common.pack.properties.directive;

import dev.elifian.chaoslumen.common.pack.properties.LumenPackProperties;
import dev.elifian.chaoslumen.common.pack.properties.directive.LumenPassDirectives.Blend;
import dev.elifian.chaoslumen.common.pack.properties.directive.LumenPassDirectives.BufferObject;
import dev.elifian.chaoslumen.common.pack.properties.directive.LumenPassDirectives.Factor;
import dev.elifian.chaoslumen.common.pack.properties.directive.LumenPassDirectives.IndirectDispatch;
import dev.elifian.chaoslumen.common.pack.properties.directive.LumenPassDirectives.Scale;
import dev.elifian.chaoslumen.common.pack.properties.macro.LumenLiterals;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

final class LumenPassDirectivesParser {
    private static final String BLEND_PREFIX = "blend.";
    private static final String FLIP_PREFIX = "flip.";
    private static final String SCALE_PREFIX = "scale.";
    private static final String BUFFER_OBJECT_PREFIX = "bufferObject.";
    private static final String INDIRECT_PREFIX = "indirect.";
    private static final String WORD_SEPARATOR = "\\s+";
    private static final char TARGET_SEPARATOR = '.';
    private static final String BLEND_OFF = "off";
    private static final int BLEND_FACTOR_COUNT = 4;
    private static final int SCALE_WORD = 0;
    private static final int OFFSET_X_WORD = 1;
    private static final int OFFSET_Y_WORD = 2;
    private static final int SCALE_WITH_OFFSET_WORDS = 3;
    private static final float NO_OFFSET = 0.0f;
    private static final int MIN_BUFFER_OBJECT_INDEX = 0;
    private static final long MIN_BUFFER_OBJECT_SIZE = 1L;
    private static final int SIZE_WORD = 0;
    private static final int RELATIVE_FLAG_WORD = 1;
    private static final int SCALE_X_WORD = 2;
    private static final int SCALE_Y_WORD = 3;
    private static final int FIXED_SIZE_MAX_WORDS = 2;
    private static final int RELATIVE_SIZE_WORDS = 4;
    private static final float NO_RELATIVE_SCALE = 0.0f;
    private static final int INDIRECT_WORDS = 2;

    private final List<String> problems;
    private final Map<String, Blend> blends = new LinkedHashMap<>();
    private final Map<String, Map<Integer, Blend>> bufferBlends = new LinkedHashMap<>();
    private final Map<String, Map<Integer, Boolean>> flips = new LinkedHashMap<>();
    private final Map<String, Scale> scales = new LinkedHashMap<>();
    private final Map<Integer, BufferObject> bufferObjects = new TreeMap<>();
    private final Map<String, IndirectDispatch> indirectDispatches = new LinkedHashMap<>();

    private LumenPassDirectivesParser(List<String> problems) {
        this.problems = problems;
    }

    static LumenPassDirectives parse(LumenPackProperties properties, List<String> problems) {
        LumenPassDirectivesParser parser = new LumenPassDirectivesParser(problems);
        parser.parseRenderTargetDirectives(properties.renderTargets());
        parser.parseBufferObjectDirectives(properties.flags());
        parser.parseIndirectDirectives(properties.renderTargets());
        parser.parseIndirectDirectives(properties.flags());
        return parser.build();
    }

    private void parseRenderTargetDirectives(Map<String, String> renderTargets) {
        for (Map.Entry<String, String> entry : renderTargets.entrySet()) {
            String key = entry.getKey();
            String value = entry.getValue().trim();
            if (key.startsWith(BLEND_PREFIX)) {
                parseBlendDirective(key, value);
            } else if (key.startsWith(FLIP_PREFIX)) {
                parseFlipDirective(key, value);
            } else if (key.startsWith(SCALE_PREFIX)) {
                parseScaleDirective(key, value);
            }
        }
    }

    private void parseBlendDirective(String key, String value) {
        String target = key.substring(BLEND_PREFIX.length());
        Blend blend = parseBlend(value);
        if (blend == null || target.isEmpty()) {
            this.problems.add("Ignoring " + key + " = " + value + ": expected off or four blend factors");
            return;
        }
        int separator = target.indexOf(TARGET_SEPARATOR);
        if (separator < 0) {
            this.blends.put(target, blend);
            return;
        }
        addBufferBlend(key, target, separator, blend);
    }

    private static Blend parseBlend(String value) {
        if (value.equalsIgnoreCase(BLEND_OFF)) {
            return Blend.OFF;
        }
        String[] words = value.split(WORD_SEPARATOR);
        if (words.length != BLEND_FACTOR_COUNT) {
            return null;
        }
        Factor[] factors = new Factor[BLEND_FACTOR_COUNT];
        for (int i = 0; i < BLEND_FACTOR_COUNT; i++) {
            factors[i] = LumenLiterals.parseGlConstant(Factor.class, words[i]);
            if (factors[i] == null) {
                return null;
            }
        }
        return new Blend(factors[0], factors[1], factors[2], factors[3]);
    }

    private void addBufferBlend(String key, String target, int separator, Blend blend) {
        String bufferName = target.substring(separator + 1);
        int buffer = LumenBufferNames.passDirectiveBufferIndex(bufferName);
        boolean hasProgram = separator > 0;
        if (buffer == LumenBufferNames.UNKNOWN_BUFFER || !hasProgram) {
            this.problems.add("Ignoring " + key + ": unknown buffer " + bufferName);
            return;
        }
        String program = target.substring(0, separator);
        this.bufferBlends.computeIfAbsent(program, newProgram -> new TreeMap<>()).put(buffer, blend);
    }

    private void parseFlipDirective(String key, String value) {
        String target = key.substring(FLIP_PREFIX.length());
        int separator = target.lastIndexOf(TARGET_SEPARATOR);
        boolean hasPass = separator > 0;
        int buffer = hasPass ? LumenBufferNames.passDirectiveBufferIndex(target.substring(separator + 1))
                : LumenBufferNames.UNKNOWN_BUFFER;
        if (buffer == LumenBufferNames.UNKNOWN_BUFFER) {
            this.problems.add("Ignoring " + key + ": expected flip.<pass>.<buffer>");
            return;
        }
        if (!LumenLiterals.isBoolean(value)) {
            this.problems.add("Ignoring " + key + " = " + value + ": expected true or false");
            return;
        }
        String pass = target.substring(0, separator);
        this.flips.computeIfAbsent(pass, newPass -> new TreeMap<>()).put(buffer, Boolean.parseBoolean(value));
    }

    private void parseScaleDirective(String key, String value) {
        String program = key.substring(SCALE_PREFIX.length());
        Scale scale = parseScale(value.split(WORD_SEPARATOR));
        if (scale == null) {
            this.problems.add("Ignoring " + key + " = " + value + ": expected <scale> [<x> <y>]");
            return;
        }
        this.scales.put(program, scale);
    }

    private static Scale parseScale(String[] words) {
        boolean hasOffset = words.length > 1;
        if (hasOffset && words.length < SCALE_WITH_OFFSET_WORDS) {
            return null;
        }
        try {
            float scale = Float.parseFloat(words[SCALE_WORD]);
            if (!hasOffset) {
                return new Scale(scale, NO_OFFSET, NO_OFFSET);
            }
            return new Scale(scale, Float.parseFloat(words[OFFSET_X_WORD]), Float.parseFloat(words[OFFSET_Y_WORD]));
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private void parseBufferObjectDirectives(Map<String, String> flags) {
        for (Map.Entry<String, String> entry : flags.entrySet()) {
            if (entry.getKey().startsWith(BUFFER_OBJECT_PREFIX)) {
                parseBufferObjectDirective(entry.getKey(), entry.getValue().trim());
            }
        }
    }

    private void parseBufferObjectDirective(String key, String value) {
        String[] words = value.split(WORD_SEPARATOR);
        int index;
        long size;
        try {
            index = Integer.parseInt(key.substring(BUFFER_OBJECT_PREFIX.length()));
            size = Long.parseLong(words[SIZE_WORD]);
        } catch (NumberFormatException exception) {
            reportMalformedBufferObject(key, value);
            return;
        }
        addBufferObject(key, value, index, size, words);
    }

    private void addBufferObject(String key, String value, int index, long size, String[] words) {
        if (index < MIN_BUFFER_OBJECT_INDEX || index > LumenPassDirectives.MAX_BUFFER_OBJECT) {
            this.problems.add("Ignoring " + key + ": buffer objects use indexes " + MIN_BUFFER_OBJECT_INDEX + " to "
                    + LumenPassDirectives.MAX_BUFFER_OBJECT);
            return;
        }
        if (size < MIN_BUFFER_OBJECT_SIZE) {
            return;
        }
        BufferObject bufferObject = words.length <= FIXED_SIZE_MAX_WORDS
                ? new BufferObject(index, size, false, NO_RELATIVE_SCALE, NO_RELATIVE_SCALE)
                : parseRelativeBufferObject(index, size, words);
        if (bufferObject == null) {
            reportMalformedBufferObject(key, value);
            return;
        }
        this.bufferObjects.put(index, bufferObject);
    }

    private static BufferObject parseRelativeBufferObject(int index, long bytesPerPixel, String[] words) {
        if (words.length < RELATIVE_SIZE_WORDS) {
            return null;
        }
        try {
            boolean isRelative = Boolean.parseBoolean(words[RELATIVE_FLAG_WORD]);
            float scaleX = Float.parseFloat(words[SCALE_X_WORD]);
            float scaleY = Float.parseFloat(words[SCALE_Y_WORD]);
            return new BufferObject(index, bytesPerPixel, isRelative, scaleX, scaleY);
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private void reportMalformedBufferObject(String key, String value) {
        this.problems.add("Ignoring " + key + " = " + value + ": expected <size> [<relative> <scaleX> <scaleY>]");
    }

    private void parseIndirectDirectives(Map<String, String> directives) {
        for (Map.Entry<String, String> entry : directives.entrySet()) {
            String key = entry.getKey();
            if (key.startsWith(INDIRECT_PREFIX) && key.length() > INDIRECT_PREFIX.length()) {
                parseIndirectDirective(key, entry.getValue().trim());
            }
        }
    }

    private void parseIndirectDirective(String key, String value) {
        IndirectDispatch dispatch = parseIndirectDispatch(value.split(WORD_SEPARATOR));
        if (dispatch == null) {
            this.problems.add("Ignoring " + key + " = " + value + ": expected <bufferObject index> <byte offset>");
            return;
        }
        if (!this.bufferObjects.containsKey(dispatch.buffer())) {
            this.problems.add("Ignoring " + key + ": bufferObject." + dispatch.buffer() + " is not declared");
            return;
        }
        this.indirectDispatches.put(key.substring(INDIRECT_PREFIX.length()), dispatch);
    }

    private static IndirectDispatch parseIndirectDispatch(String[] words) {
        if (words.length != INDIRECT_WORDS) {
            return null;
        }
        try {
            int buffer = Integer.parseInt(words[0]);
            long offset = Long.parseLong(words[1]);
            boolean isValid = buffer >= MIN_BUFFER_OBJECT_INDEX && buffer <= LumenPassDirectives.MAX_BUFFER_OBJECT
                    && offset >= 0;
            return isValid ? new IndirectDispatch(buffer, offset) : null;
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private LumenPassDirectives build() {
        if (hasNoDirectives()) {
            return LumenPassDirectives.NONE;
        }
        this.bufferBlends.replaceAll((program, blendsByBuffer) -> Collections.unmodifiableMap(blendsByBuffer));
        this.flips.replaceAll((pass, flipsByBuffer) -> Collections.unmodifiableMap(flipsByBuffer));
        return new LumenPassDirectives(Collections.unmodifiableMap(this.blends),
                Collections.unmodifiableMap(this.bufferBlends), Collections.unmodifiableMap(this.flips),
                Collections.unmodifiableMap(this.scales), Collections.unmodifiableMap(this.bufferObjects),
                Collections.unmodifiableMap(this.indirectDispatches));
    }

    private boolean hasNoDirectives() {
        return this.blends.isEmpty() && this.bufferBlends.isEmpty() && this.flips.isEmpty() && this.scales.isEmpty()
                && this.bufferObjects.isEmpty() && this.indirectDispatches.isEmpty();
    }
}
