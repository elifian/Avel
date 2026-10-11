package dev.elifian.chaoslumen.common.api.example;

import dev.elifian.chaoslumen.common.api.material.LumenMaterialRegistry;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.world.level.block.state.BlockState;

public final class LumenExampleBlockIds {
    private static final String NEVER = "false";

    private LumenExampleBlockIds() {
    }

    public static String glslCondition(LumenMaterialRegistry materials, Stream<BlockState> states) {
        String condition = states.mapToInt(materials::blockStateId)
                .filter(packId -> packId >= 0)
                .distinct()
                .sorted()
                .mapToObj(packId -> "lumen_entity.x == " + packId)
                .collect(Collectors.joining(" || "));
        return condition.isEmpty() ? NEVER : "(" + condition + ")";
    }
}
