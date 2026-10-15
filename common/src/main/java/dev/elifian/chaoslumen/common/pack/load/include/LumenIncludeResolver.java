package dev.elifian.chaoslumen.common.pack.load.include;

import dev.elifian.chaoslumen.common.pack.load.LumenOptionAppliedFiles;
import dev.elifian.chaoslumen.common.pack.load.preprocess.LumenStagePreprocessor;
import dev.elifian.chaoslumen.common.pack.option.LumenOptionSet.LumenOption;
import dev.elifian.chaoslumen.common.pack.source.LumenPackSource;
import java.io.IOException;
import java.util.List;
import java.util.Map;

public final class LumenIncludeResolver {
    private final LumenOptionAppliedFiles files;
    private final LumenLineFileIndex lineFileIndex = new LumenLineFileIndex();

    public LumenIncludeResolver(LumenPackSource source, Map<String, LumenOption> options, Map<String, String> values) {
        this.files = new LumenOptionAppliedFiles(source, options, values);
    }

    public String resolve(String stagePath, Map<String, String> macros, List<String> problems) throws IOException {
        return new LumenStagePreprocessor(this.files, this.lineFileIndex, problems).preprocess(stagePath, macros);
    }
}
