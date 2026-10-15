package dev.elifian.chaoslumen.common.pack.program;

import dev.elifian.chaoslumen.common.pack.properties.directive.LumenDirectiveParser;
import dev.elifian.chaoslumen.common.pack.properties.directive.LumenProgramDirectives;
import java.util.Map;

public record LumenProgramSource(LumenDimension dimension, LumenProgramId id, String name,
        Map<LumenShaderStage, String> stages,
        LumenProgramDirectives directives) {

    public static LumenProgramSource synthetic(LumenDimension dimension, LumenProgramKind kind,
            Map<LumenShaderStage, String> stages) {
        Map<LumenShaderStage, String> stagesCopy = Map.copyOf(stages);
        return new LumenProgramSource(dimension, LumenProgramId.of(kind), kind.fileName(), stagesCopy,
                LumenDirectiveParser.parse(stagesCopy));
    }

    public boolean isCompute() {
        return this.stages.containsKey(LumenShaderStage.COMPUTE);
    }

    public String stage(LumenShaderStage stage) {
        return this.stages.get(stage);
    }
}
