package dev.elifian.avel.common.baseline;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.fail;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

/**
 * Loads every baseline pack again and transforms its programs, then compares with the files recorded by
 * AvelIrisBaselineRecordTest. Runs only with -Davel.irisBaseline=run/iris-baseline; -Davel.irisBaseline.only=text limits it to
 * packs whose folder name contains the text.
 */
@EnabledIfSystemProperty(named = "avel.irisBaseline", matches = ".+")
class AvelIrisBaselineTest {
    private static final Pattern PROGRAM_LINE = Pattern.compile("^(program|chain) .*");
    private static final Pattern VARIANT_LINE = Pattern.compile("^ {2}variant .*");
    private static final Pattern STAGE_HASH = Pattern.compile("(\\w+)=([0-9a-f]{24})");
    /** Pack components added after the baseline was recorded: one derived from the recorded ones, one empty for Iris packs. */
    private static final Pattern NEW_COMPONENTS = Pattern.compile("(?m)^ {4}(contents: AvelPackContents\\(.*|texts: \\{})\n");
    private static final String PATH_KEY = "path=";
    private static final String SHA_KEY = "sha256=";

    @Test
    void matchesBaseline() throws IOException {
        Path baseline = Path.of(System.getProperty("avel.irisBaseline"));
        String only = System.getProperty("avel.irisBaseline.only", "");
        assertEquals(readIndex(baseline), AvelBaselineFiles.index(baseline), "the baseline files no longer match their index; record again");
        List<String> differences = new ArrayList<>();
        for (Path folder : packFolders(baseline, only)) {
            String difference = compare(folder);
            if (difference != null) differences.add(difference);
        }
        if (!differences.isEmpty()) fail(String.join("\n\n", differences));
    }

    private static String readIndex(Path baseline) throws IOException {
        return Files.readString(baseline.resolve(AvelBaselineFiles.INDEX), StandardCharsets.UTF_8);
    }

    private static List<Path> packFolders(Path baseline, String only) throws IOException {
        try (Stream<Path> children = Files.list(baseline)) {
            return children.filter(Files::isDirectory).filter(folder -> folder.getFileName().toString().contains(only)).sorted().toList();
        }
    }

    /** First difference of one pack, or null when it matches. */
    private static String compare(Path folder) throws IOException {
        String pack = folder.getFileName().toString();
        Map<String, String> source = keyValues(Files.readString(folder.resolve(AvelBaselineFiles.SOURCE), StandardCharsets.UTF_8));
        Path packPath = Path.of(source.get(PATH_KEY));
        if (!Files.isRegularFile(packPath)) return pack + ": the pack file " + packPath + " is gone";
        if (!AvelBaselineFiles.fileHash(packPath).equals(source.get(SHA_KEY))) return pack + ": the pack file " + packPath + " changed since the baseline was recorded";
        Path glslFolder = folder.resolve(AvelBaselineFiles.GLSL_FOLDER);
        Map<String, String> unseen = new ConcurrentHashMap<>();
        Map<String, String> files = AvelBaselineCapture.capture(packPath, (hash, text) -> {
            if (!Files.exists(glslFolder.resolve(hash + AvelBaselineFiles.GLSL_EXTENSION))) unseen.put(hash, text);
        });
        for (Map.Entry<String, String> file : files.entrySet()) {
            Path recorded = folder.resolve(file.getKey());
            if (!Files.isRegularFile(recorded)) return pack + ": " + file.getKey() + " is not in the baseline";
            String difference = firstDifference(Files.readString(recorded, StandardCharsets.UTF_8), NEW_COMPONENTS.matcher(file.getValue()).replaceAll(""), glslFolder, unseen);
            if (difference != null) return pack + " " + file.getKey() + ": " + difference;
        }
        return missingFile(folder, files);
    }

    private static String missingFile(Path folder, Map<String, String> files) throws IOException {
        try (Stream<Path> walk = Files.walk(folder)) {
            for (Path recorded : walk.filter(Files::isRegularFile).sorted().toList()) {
                String name = folder.relativize(recorded).toString().replace('\\', '/');
                if (!name.startsWith(AvelBaselineFiles.GLSL_FOLDER + "/") && !name.startsWith(AvelBaselineFiles.FRAME_FOLDER + "/") && !files.containsKey(name)) return folder.getFileName() + ": " + name + " is in the baseline but the pack no longer produces it";
            }
        }
        return null;
    }

    private static String firstDifference(String baseline, String current, Path glslFolder, Map<String, String> unseen) throws IOException {
        if (baseline.equals(current)) return null;
        String[] baselineLines = baseline.split("\n", -1);
        String[] currentLines = current.split("\n", -1);
        int line = 0;
        while (line < baselineLines.length && line < currentLines.length && baselineLines[line].equals(currentLines[line])) line++;
        String baselineLine = line < baselineLines.length ? baselineLines[line] : "(end of file)";
        String currentLine = line < currentLines.length ? currentLines[line] : "(end of file)";
        StringBuilder message = new StringBuilder("line " + (line + 1) + differingProgram(currentLines, line) + "\n  baseline: " + baselineLine + "\n  current:  " + currentLine);
        message.append(differingStage(baselineLine, currentLine, glslFolder, unseen));
        return message.toString();
    }

    private static String differingProgram(String[] lines, int line) {
        String program = null;
        String variant = null;
        for (int i = Math.min(line, lines.length - 1); i >= 0 && program == null; i--) {
            if (variant == null && VARIANT_LINE.matcher(lines[i]).matches()) variant = lines[i].trim();
            if (PROGRAM_LINE.matcher(lines[i]).matches()) program = lines[i];
        }
        if (program == null) return "";
        return ", in [" + program + "]" + (variant == null ? "" : " [" + variant + "]");
    }

    private static String differingStage(String baselineLine, String currentLine, Path glslFolder, Map<String, String> unseen) throws IOException {
        Map<String, String> baselineStages = stageHashes(baselineLine);
        Map<String, String> currentStages = stageHashes(currentLine);
        for (Map.Entry<String, String> stage : currentStages.entrySet()) {
            String baselineHash = baselineStages.get(stage.getKey());
            if (baselineHash == null || baselineHash.equals(stage.getValue())) continue;
            Path baselineFile = glslFolder.resolve(baselineHash + AvelBaselineFiles.GLSL_EXTENSION);
            String currentText = unseen.get(stage.getValue());
            if (!Files.isRegularFile(baselineFile) || currentText == null) return "";
            String[] baselineText = Files.readString(baselineFile, StandardCharsets.UTF_8).split("\n", -1);
            String[] currentGlsl = currentText.split("\n", -1);
            int line = 0;
            while (line < baselineText.length && line < currentGlsl.length && baselineText[line].equals(currentGlsl[line])) line++;
            return "\n  first differing " + stage.getKey() + " line " + (line + 1) + " of the final GLSL:\n    baseline: " + (line < baselineText.length ? baselineText[line] : "(end)") + "\n    current:  " + (line < currentGlsl.length ? currentGlsl[line] : "(end)");
        }
        return "";
    }

    private static Map<String, String> stageHashes(String line) {
        Map<String, String> hashes = new TreeMap<>();
        Matcher matcher = STAGE_HASH.matcher(line);
        while (matcher.find()) hashes.put(matcher.group(1), matcher.group(2));
        return hashes;
    }

    private static Map<String, String> keyValues(String text) {
        Map<String, String> values = new TreeMap<>();
        for (String line : text.split("\n")) {
            if (line.startsWith(PATH_KEY)) values.put(PATH_KEY, line.substring(PATH_KEY.length()));
            if (line.startsWith(SHA_KEY)) values.put(SHA_KEY, line.substring(SHA_KEY.length()));
        }
        return values;
    }
}
