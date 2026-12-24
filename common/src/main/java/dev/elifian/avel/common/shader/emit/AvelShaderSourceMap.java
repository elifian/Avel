package dev.elifian.avel.common.shader.emit;

import dev.elifian.avel.common.shader.syntax.AvelShaderLocation;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Maps lines of emitted GLSL back to AvelSL source lines. {@code lines.get(i)} is the source of emitted line {@code i + 1},
 * or null for lines the backend generates without a source, such as the version line and declarations of built-ins.
 */
public record AvelShaderSourceMap(List<AvelShaderLocation> lines) {
    /* Line references of the common driver log formats for source string 0: Mesa "0:12(5):", glslang and AMD "0:12:", NVIDIA "0(12) :". */
    private static final Pattern DRIVER_LINE = Pattern.compile("\\b0(?::(\\d+)(?=[:(])|\\((\\d+)\\)(?=\\s*:))");

    public AvelShaderSourceMap {
        lines = Collections.unmodifiableList(new ArrayList<>(lines));
    }

    /** Returns the source of 1-based emitted {@code line}, or null when the line has none or lies outside the text. */
    public AvelShaderLocation locate(int line) {
        if (line < 1 || line > this.lines.size()) return null;
        return this.lines.get(line - 1);
    }

    /** Returns a driver compile log with the AvelSL source appended to each line that names an emitted line with a source. */
    public String annotate(String log) {
        StringBuilder annotated = new StringBuilder(log.length() + 64);
        for (String line : log.split("\n", -1)) {
            if (annotated.length() > 0) annotated.append('\n');
            annotated.append(line);
            Matcher matcher = DRIVER_LINE.matcher(line);
            if (!matcher.find()) continue;
            String number = matcher.group(1) != null ? matcher.group(1) : matcher.group(2);
            AvelShaderLocation location = this.locate(Integer.parseInt(number));
            if (location != null) annotated.append(" (at ").append(location).append(')');
        }
        return annotated.toString();
    }
}
