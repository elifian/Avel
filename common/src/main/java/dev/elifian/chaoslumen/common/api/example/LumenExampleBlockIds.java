package dev.elifian.chaoslumen.common.api.example;

import dev.elifian.chaoslumen.common.api.material.LumenMaterialRegistry;
import dev.elifian.chaoslumen.common.api.shader.LumenShaderHook;
import dev.elifian.chaoslumen.common.api.shader.LumenShaderInjection;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Turns a set of block states into a GLSL condition on the pack material id a terrain vertex carries, for injections
 * that treat some blocks specially without editing the pack's {@code block.properties}.
 */
public final class LumenExampleBlockIds {
    private static final String NEVER = "false";

    private LumenExampleBlockIds() {
    }

    /**
     * GLSL condition, true in {@link LumenShaderHook#VERTEX_BEFORE} for vertices of the given states, for example
     * {@code (lumen_entity.x == 10320 || lumen_entity.x == 10324)}; {@code false} when the active pack gives none of
     * them an id. States without an id are skipped, since every block the pack does not list shares that {@code -1}.
     * Use the result as the value of a {@link LumenShaderInjection.Builder#define(String, String) define} and build
     * the injection again when the result changes (another pack, other ids).
     */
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
