package dev.elifian.avel.common.pack.load.include;

import dev.elifian.avel.common.pack.load.AvelOptionAppliedFiles;
import dev.elifian.avel.common.pack.load.preprocess.AvelStagePreprocessor;
import dev.elifian.avel.common.pack.load.reuse.AvelPackLoadReuse;
import dev.elifian.avel.common.pack.load.reuse.AvelStageReuseCheck;
import dev.elifian.avel.common.pack.option.AvelOptionSet.AvelOption;
import dev.elifian.avel.common.pack.properties.macro.AvelMacroEvaluationCache;
import dev.elifian.avel.common.pack.source.AvelPackSource;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class AvelIncludeResolver {
    private final AvelOptionAppliedFiles files;
    private final AvelPackLoadReuse reuse;
    private final AvelStageReuseCheck reuseCheck;
    private final AvelLineFileIndex lineFileIndex = new AvelLineFileIndex();
    private final AvelMacroEvaluationCache evaluations = new AvelMacroEvaluationCache();

    public AvelIncludeResolver(AvelPackSource source, Map<String, AvelOption> options, Map<String, String> values, AvelPackLoadReuse reuse) {
        this.files = new AvelOptionAppliedFiles(source, options, values, reuse);
        this.reuse = reuse;
        this.reuseCheck = new AvelStageReuseCheck(this.files, reuse);
    }

    public String resolve(String stagePath, Map<String, String> macros, List<String> problems) throws IOException {
        AvelPackLoadReuse.Stage previous = this.reuse.stage(stagePath);
        if (previous != null && previous.macros().equals(macros) && this.reuseCheck.allowsReuseOf(previous)) {
            return previous.text();
        }
        int problemCount = problems.size();
        AvelStagePreprocessor preprocessor = new AvelStagePreprocessor(this.files, this.lineFileIndex, this.evaluations, problems);
        String text = preprocessor.preprocess(stagePath, macros);
        if (this.reuse.isRecording() && problems.size() == problemCount) {
            this.reuse.record(stagePath, new AvelPackLoadReuse.Stage(macros, text, linesOf(preprocessor.includedPaths())));
        }
        return text;
    }

    private Map<String, List<String>> linesOf(Set<String> paths) throws IOException {
        Map<String, List<String>> linesByPath = new LinkedHashMap<>();
        for (String path : paths) linesByPath.put(path, this.files.linesOf(path));
        return linesByPath;
    }
}
