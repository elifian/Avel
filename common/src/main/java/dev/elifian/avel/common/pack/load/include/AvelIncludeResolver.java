package dev.elifian.avel.common.pack.load.include;

import dev.elifian.avel.common.pack.load.AvelOptionAppliedFiles;
import dev.elifian.avel.common.pack.load.preprocess.AvelStagePreprocessor;
import dev.elifian.avel.common.pack.option.AvelOptionSet.AvelOption;
import dev.elifian.avel.common.pack.source.AvelPackSource;
import java.io.IOException;
import java.util.List;
import java.util.Map;

public final class AvelIncludeResolver {
    private final AvelOptionAppliedFiles files;
    private final AvelLineFileIndex lineFileIndex = new AvelLineFileIndex();

    public AvelIncludeResolver(AvelPackSource source, Map<String, AvelOption> options, Map<String, String> values) {
        this.files = new AvelOptionAppliedFiles(source, options, values);
    }

    public String resolve(String stagePath, Map<String, String> macros, List<String> problems) throws IOException {
        return new AvelStagePreprocessor(this.files, this.lineFileIndex, problems).preprocess(stagePath, macros);
    }
}
