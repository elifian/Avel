package dev.elifian.avel.common.pack.load.reuse;

import dev.elifian.avel.common.pack.load.AvelOptionAppliedFiles;
import dev.elifian.avel.common.pack.option.AvelOptionScanner;
import java.io.IOException;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

public final class AvelStageReuseCheck {
    private static final FileChange UNSUPPORTED = new FileChange(false, Map.of());

    private final AvelOptionAppliedFiles files;
    private final AvelPackLoadReuse reuse;
    private final Map<List<String>, Map<List<String>, FileChange>> changesByPreviousLines = new IdentityHashMap<>();

    private record FileChange(boolean isSupported, Map<String, Integer> changedLinesByOption) {
    }

    public AvelStageReuseCheck(AvelOptionAppliedFiles files, AvelPackLoadReuse reuse) {
        this.files = files;
        this.reuse = reuse;
    }

    public boolean allowsReuseOf(AvelPackLoadReuse.Stage stage) throws IOException {
        Map<String, Integer> changedLinesByOption = new HashMap<>();
        for (Map.Entry<String, List<String>> file : stage.linesByPath().entrySet()) {
            List<String> current = this.files.linesOf(file.getKey());
            if (current == null) return false;
            if (current == file.getValue()) continue;
            FileChange change = changeOf(file.getValue(), current);
            if (!change.isSupported()) return false;
            for (Map.Entry<String, Integer> changed : change.changedLinesByOption().entrySet()) {
                changedLinesByOption.merge(changed.getKey(), changed.getValue(), Integer::sum);
            }
        }
        return changedLinesByOption.isEmpty() || mentionsOnlyDeclarations(stage, changedLinesByOption);
    }

    private boolean mentionsOnlyDeclarations(AvelPackLoadReuse.Stage stage, Map<String, Integer> changedLinesByOption) {
        Map<String, Integer> mentionedLinesByOption = new HashMap<>();
        for (List<String> lines : stage.linesByPath().values()) {
            AvelIdentifierIndex identifiers = this.reuse.identifiers(lines);
            if (identifiers.pastesTokens()) return false;
            for (String option : changedLinesByOption.keySet()) {
                mentionedLinesByOption.merge(option, identifiers.lineCount(option), Integer::sum);
            }
        }
        return mentionedLinesByOption.equals(changedLinesByOption);
    }

    private FileChange changeOf(List<String> previous, List<String> current) {
        Map<List<String>, FileChange> changesByCurrentLines = this.changesByPreviousLines.computeIfAbsent(previous, lines -> new IdentityHashMap<>());
        FileChange change = changesByCurrentLines.get(current);
        if (change == null) {
            change = compare(previous, current);
            changesByCurrentLines.put(current, change);
        }
        return change;
    }

    private static FileChange compare(List<String> previous, List<String> current) {
        if (previous.size() != current.size()) return UNSUPPORTED;
        Map<String, Integer> changedLinesByOption = new HashMap<>();
        for (int i = 0; i < previous.size(); i++) {
            String before = previous.get(i);
            String after = current.get(i);
            if (before.equals(after)) continue;
            String option = AvelOptionScanner.changedMacroOption(before, after);
            if (option == null) return UNSUPPORTED;
            changedLinesByOption.merge(option, 1, Integer::sum);
        }
        return new FileChange(true, changedLinesByOption);
    }
}
