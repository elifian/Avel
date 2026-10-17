package dev.elifian.avel.common.pack.program;

import dev.elifian.avel.common.pack.properties.directive.AvelDirectiveParser;
import dev.elifian.avel.common.pack.properties.directive.AvelProgramDirectives;
import java.util.Map;

public record AvelProgramSource(AvelDimension dimension, AvelProgramId id, String name,
        Map<AvelShaderStage, String> stages,
        AvelProgramDirectives directives) {

    public static AvelProgramSource synthetic(AvelDimension dimension, AvelProgramKind kind,
            Map<AvelShaderStage, String> stages) {
        Map<AvelShaderStage, String> stagesCopy = Map.copyOf(stages);
        return new AvelProgramSource(dimension, AvelProgramId.of(kind), kind.fileName(), stagesCopy,
                AvelDirectiveParser.parse(stagesCopy));
    }

    public boolean isCompute() {
        return this.stages.containsKey(AvelShaderStage.COMPUTE);
    }

    public String stage(AvelShaderStage stage) {
        return this.stages.get(stage);
    }
}
