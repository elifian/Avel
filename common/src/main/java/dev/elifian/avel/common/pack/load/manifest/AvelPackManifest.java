package dev.elifian.avel.common.pack.load.manifest;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.stream.JsonReader;
import dev.elifian.avel.common.pack.AvelPackException;
import dev.elifian.avel.common.pack.load.AvelPackLoading;
import dev.elifian.avel.common.pack.source.AvelPackSource;
import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** {@code shaders/avel.json5}, which marks an AvelSL pack and names the module it starts from. */
public final class AvelPackManifest {
    static final String FILE = "avel.json5";
    private static final String PATH = "shaders/" + FILE;
    private static final String FORMAT = "2";
    private static final Set<String> KEYS = Set.of("format", "source");

    private AvelPackManifest() {
    }

    public static boolean isIn(AvelPackSource source) {
        return source.exists(PATH);
    }

    /** The AvelSL file the pack starts from, relative to {@code shaders/}. */
    public static String root(AvelPackSource source) throws IOException, AvelPackException {
        JsonObject manifest = parse(source);
        List<String> problems = new ArrayList<>();
        JsonElement format = manifest.get("format");
        if (format == null || !format.isJsonPrimitive() || !format.getAsString().equals(FORMAT)) problems.add(FILE + ": format must be " + FORMAT + ", got " + format);
        AvelPackLoading.throwIfAnyProblem(source.name(), problems);
        for (String key : manifest.keySet()) {
            if (!KEYS.contains(key)) problems.add(FILE + ": " + key + " belongs in the AvelSL source");
        }
        JsonElement file = manifest.get("source");
        boolean namesFile = file != null && file.isJsonPrimitive() && file.getAsJsonPrimitive().isString();
        if (!namesFile) problems.add(FILE + ": source must name the AvelSL file, like \"pack.avsl\"");
        AvelPackLoading.throwIfAnyProblem(source.name(), problems);
        return file.getAsString();
    }

    private static JsonObject parse(AvelPackSource source) throws IOException, AvelPackException {
        try (JsonReader reader = new JsonReader(new StringReader(withoutTrailingCommas(source.read(PATH))))) {
            reader.setLenient(true);
            JsonElement element = JsonParser.parseReader(reader);
            if (!element.isJsonObject()) throw invalid(source, "the top level must be an object");
            return element.getAsJsonObject();
        } catch (JsonParseException exception) {
            Throwable cause = exception.getCause() == null ? exception : exception.getCause();
            throw invalid(source, cause.getMessage());
        }
    }

    private static AvelPackException invalid(AvelPackSource source, String reason) {
        String message = "Shader pack " + source.name() + ": " + FILE + " is not valid JSON5: " + reason;
        return new AvelPackException(message, List.of(message));
    }

    private static String withoutTrailingCommas(String text) {
        StringBuilder result = new StringBuilder(text.length());
        int pendingComma = -1;
        for (int i = 0; i < text.length(); i++) {
            char character = text.charAt(i);
            if (character == '"' || character == '\'') {
                int end = stringEnd(text, i);
                result.append(text, i, end);
                pendingComma = -1;
                i = end - 1;
            } else if (text.startsWith("//", i) || text.startsWith("/*", i)) {
                int end = text.startsWith("//", i) ? lineEnd(text, i) : commentEnd(text, i);
                result.append(text, i, end);
                i = end - 1;
            } else if (character == ',') {
                pendingComma = result.length();
                result.append(character);
            } else if ((character == ']' || character == '}') && pendingComma >= 0) {
                result.setCharAt(pendingComma, ' ');
                pendingComma = -1;
                result.append(character);
            } else {
                if (!Character.isWhitespace(character)) pendingComma = -1;
                result.append(character);
            }
        }
        return result.toString();
    }

    private static int stringEnd(String text, int quote) {
        char delimiter = text.charAt(quote);
        for (int i = quote + 1; i < text.length(); i++) {
            if (text.charAt(i) == '\\') i++;
            else if (text.charAt(i) == delimiter) return i + 1;
        }
        return text.length();
    }

    private static int lineEnd(String text, int from) {
        int newline = text.indexOf('\n', from);
        return newline < 0 ? text.length() : newline;
    }

    private static int commentEnd(String text, int from) {
        int end = text.indexOf("*/", from + 2);
        return end < 0 ? text.length() : end + 2;
    }
}
