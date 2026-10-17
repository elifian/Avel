package dev.elifian.avel.common.api.example;

import dev.elifian.avel.common.api.material.AvelMaterialRegistry;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.world.level.block.state.BlockState;

public final class AvelExampleBlockIds {
    private static final String NEVER = "false";

    private AvelExampleBlockIds() {
    }

    public static String glslCondition(AvelMaterialRegistry materials, Stream<BlockState> states) {
        String condition = states.mapToInt(materials::blockStateId)
                .filter(packId -> packId >= 0)
                .distinct()
                .sorted()
                .mapToObj(packId -> "avel_entity.x == " + packId)
                .collect(Collectors.joining(" || "));
        return condition.isEmpty() ? NEVER : "(" + condition + ")";
    }
}
