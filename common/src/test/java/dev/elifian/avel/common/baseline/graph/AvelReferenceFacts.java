package dev.elifian.avel.common.baseline.graph;

import dev.elifian.avel.common.glsl.program.AvelProgramSource;
import dev.elifian.avel.common.graph.AvelGraphAccess;
import dev.elifian.avel.common.graph.AvelGraphUsage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * What the old runtime answered about one pack, profile and dimension, recorded once from its targets, shadow targets,
 * sampler resolution and {@code AvelTransformCompiler} before they were moved onto the production facts; the reference frame reads only this, so the graph side never grades itself.
 *
 * <p>A query the recording lacks fails: the old classes are gone, so a new window size or program can't be recorded.
 */
final class AvelReferenceFacts {
    static final int COLOR_BUFFERS = 32;
    static final int SHADOW_COLOR_BUFFERS = 8;
    static final int SHADOW_DEPTH_BUFFERS = 2;

    record Color(boolean clears, boolean hasExplicitClearColor, float[] clearColor) {
    }

    record Shadow(int resolution, boolean[] colorClears, float[][] colorClearColors, boolean[] colorMipmaps, boolean[] depthMipmaps) {
    }

    private final Path file;
    private final Map<String, String> clearedImages = new LinkedHashMap<>();
    private final Color[] colors = new Color[COLOR_BUFFERS];
    private final Map<String, int[]> pixels = new TreeMap<>();
    private final Map<String, int[]> drawBuffers = new TreeMap<>();
    private final Map<String, List<AvelGraphAccess>> reads = new TreeMap<>();
    private Shadow shadow;

    private AvelReferenceFacts(Path file) {
        this.file = file;
    }

    static AvelReferenceFacts load(Path file) {
        AvelReferenceFacts facts = new AvelReferenceFacts(file);
        try {
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) facts.parse(line.split(" ", -1));
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
        return facts;
    }

    /** Image id and clear value of every image cleared each frame, in declaration order. */
    Map<String, String> clearedImages() {
        return this.clearedImages;
    }

    Color colorSpec(int index) {
        return this.colors[index];
    }

    Shadow shadowSpec() {
        return this.shadow;
    }

    int shadowResolution() {
        return this.shadow.resolution();
    }

    int[] colorPixels(int index, int width, int height) {
        String key = index + " " + width + " " + height;
        return require(this.pixels.get(key), "pixels " + key);
    }

    int[] drawBuffers(AvelProgramSource program) {
        String key = key(program);
        return require(this.drawBuffers.get(key), "draw " + key);
    }

    List<AvelGraphAccess> reads(AvelProgramSource program, int writtenColorBuffers) {
        String key = key(program) + " " + writtenColorBuffers;
        return require(this.reads.get(key), "reads " + key);
    }

    private <T> T require(T value, String query) {
        if (value == null) throw new IllegalStateException(this.file + " has no recorded answer for " + query);
        return value;
    }

    private void parse(String[] fields) {
        switch (fields[0]) {
            case "shadow" -> this.shadow = new Shadow(Integer.parseInt(fields[1]), new boolean[SHADOW_COLOR_BUFFERS], new float[SHADOW_COLOR_BUFFERS][], new boolean[SHADOW_COLOR_BUFFERS], parseFlags(fields[2]));
            case "shadow-color" -> {
                int index = Integer.parseInt(fields[1]);
                this.shadow.colorClears()[index] = Boolean.parseBoolean(fields[2]);
                this.shadow.colorMipmaps()[index] = Boolean.parseBoolean(fields[3]);
                this.shadow.colorClearColors()[index] = parseFloats(fields[4]);
            }
            case "color" -> this.colors[Integer.parseInt(fields[1])] = new Color(Boolean.parseBoolean(fields[2]), Boolean.parseBoolean(fields[3]), parseFloats(fields[4]));
            case "image" -> this.clearedImages.put(fields[1], fields[2]);
            case "pixels" -> this.pixels.put(fields[1] + " " + fields[2] + " " + fields[3], new int[] {Integer.parseInt(fields[4]), Integer.parseInt(fields[5])});
            case "draw" -> this.drawBuffers.put(fields[1], parseInts(fields[2]));
            case "reads" -> this.reads.put(fields[1] + " " + fields[2], parseAccesses(fields[3]));
            default -> throw new IllegalStateException(this.file + ": unknown line " + String.join(" ", fields));
        }
    }

    /** Programs of one dimension can share a name across pack folders, and a compute program with a fullscreen one. */
    private static String key(AvelProgramSource program) {
        String folder = program.dimension().folder();
        return (folder.isEmpty() ? "" : folder + "/") + program.name() + (program.isCompute() ? ".csh" : "");
    }

    private static boolean[] parseFlags(String text) {
        String[] parts = text.split(",");
        boolean[] values = new boolean[parts.length];
        for (int i = 0; i < parts.length; i++) values[i] = Boolean.parseBoolean(parts[i]);
        return values;
    }

    private static float[] parseFloats(String text) {
        String[] parts = text.split(",");
        float[] values = new float[parts.length];
        for (int i = 0; i < parts.length; i++) values[i] = Float.parseFloat(parts[i]);
        return values;
    }

    private static int[] parseInts(String text) {
        return text.equals("-") ? new int[0] : Arrays.stream(text.split(",")).mapToInt(Integer::parseInt).toArray();
    }

    private static List<AvelGraphAccess> parseAccesses(String text) {
        if (text.equals("-")) return List.of();
        List<AvelGraphAccess> accesses = new ArrayList<>();
        for (String part : text.split(",")) {
            String[] fields = part.split("\\|");
            accesses.add(new AvelGraphAccess(fields[0], AvelGraphUsage.valueOf(fields[1]), Integer.parseInt(fields[2])));
        }
        return List.copyOf(accesses);
    }
}
