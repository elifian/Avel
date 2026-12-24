package dev.elifian.avel.common.shader.check;

import dev.elifian.avel.common.shader.ir.AvelShaderIr.Stage;
import dev.elifian.avel.common.shader.type.AvelShaderType;
import dev.elifian.avel.common.shader.type.AvelShaderType.Numeric;
import dev.elifian.avel.common.shader.type.AvelShaderType.Scalar;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * The stage built-in values of AvelSL, emitted as {@code BuiltinRef}s under these names. Each stage of each kind of block
 * has its own table; {@code hover.<OPTION>} is added for every option in menu layers by the checker.
 */
public final class AvelShaderStageBuiltins {
    /** A built-in value; {@code isWritable} built-ins are outputs, or, for {@code fragment.depth}, both. */
    public record Builtin(String name, AvelShaderType type, boolean isWritable) {
    }

    /** The kind of block an entry belongs to: a frame pass, a menu layer or a core shader block. */
    public enum Block { PASS, LAYER, SHADER }

    /** Namespaces whose members are stage built-ins; a name of this list followed by {@code .member} is a built-in. */
    public static final Set<String> NAMESPACES = Set.of("vertex", "fragment", "screen", "compute", "tess", "geometry", "menu", "position");

    /** Whether the draw discards by alpha; false in a pass without geometry. */
    public static final String ALPHA_TESTED = "fragment.alphaTested";

    private static final AvelShaderType VEC2 = Numeric.vector(Scalar.FLOAT, 2);
    private static final AvelShaderType VEC3 = Numeric.vector(Scalar.FLOAT, 3);
    private static final AvelShaderType VEC4 = Numeric.vector(Scalar.FLOAT, 4);
    private static final AvelShaderType UVEC3 = Numeric.vector(Scalar.UINT, 3);
    private static final AvelShaderType POSITIONS = new AvelShaderType.Array(VEC4, 0);
    private static final Map<String, Builtin> ANY = new LinkedHashMap<>();

    static {
        for (Stage stage : Stage.values()) {
            for (Block block : Block.values()) {
                for (Builtin builtin : table(stage, block, true).values()) ANY.putIfAbsent(builtin.name(), new Builtin(builtin.name(), builtin.type(), false));
                for (Builtin builtin : table(stage, block, false).values()) ANY.putIfAbsent(builtin.name(), new Builtin(builtin.name(), builtin.type(), false));
            }
        }
        ANY.put("position", new Builtin("position", VEC4, true));
        ANY.put("color", new Builtin("color", VEC4, true));
        ANY.put("emission", new Builtin("emission", AvelShaderType.FLOAT, true));
        ANY.put("fragment.depth", new Builtin("fragment.depth", AvelShaderType.FLOAT, true));
        ANY.put("screen.color", new Builtin("screen.color", VEC4, true));
        ANY.put("tess.outer", new Builtin("tess.outer", new AvelShaderType.Array(AvelShaderType.FLOAT, 4), true));
        ANY.put("tess.inner", new Builtin("tess.inner", new AvelShaderType.Array(AvelShaderType.FLOAT, 2), true));
    }

    private AvelShaderStageBuiltins() {
    }

    /**
     * Returns the type a built-in has in a function, which may be called from any stage; whether the calling stage has it
     * is checked at the entry. Null when no stage has {@code name}.
     */
    public static Builtin anywhere(String name) {
        return ANY.get(name);
    }

    /** Returns the built-ins of {@code stage} in a {@code block}; {@code isFullscreen} marks a pass without a vertex stage. */
    public static Map<String, Builtin> table(Stage stage, Block block, boolean isFullscreen) {
        Map<String, Builtin> table = new LinkedHashMap<>();
        if (block == Block.SHADER) {
            if (stage == Stage.VERTEX) {
                read(table, "vertex.position", VEC4);
                read(table, "vertex.color", VEC4);
                read(table, "vertex.uv0", VEC2);
                read(table, "vertex.uv2", VEC2);
                read(table, "vertex.normal", VEC3);
                read(table, "vertex.id", AvelShaderType.INT);
                write(table, "position", VEC4);
            } else if (stage == Stage.FRAGMENT) {
                write(table, "color", VEC4);
                write(table, "emission", AvelShaderType.FLOAT);
                read(table, "fragment.coord", VEC4);
                read(table, "fragment.front", AvelShaderType.BOOL);
            }
            return table;
        }
        if (block == Block.LAYER) {
            if (stage != Stage.FRAGMENT) return table;
            screen(table);
            read(table, "fragment.coord", VEC4);
            read(table, "menu.time", AvelShaderType.FLOAT);
            read(table, "menu.resolution", VEC2);
            read(table, "menu.mouse", VEC2);
            read(table, "menu.accent", VEC4);
            return table;
        }
        switch (stage) {
            case VERTEX -> {
                read(table, "vertex.position", VEC4);
                read(table, "vertex.color", VEC4);
                read(table, "vertex.uv0", VEC2);
                read(table, "vertex.uv2", VEC2);
                read(table, "vertex.normal", VEC3);
                read(table, "vertex.tangent", VEC4);
                read(table, "vertex.entity", Numeric.vector(Scalar.INT, 2));
                read(table, "vertex.midTex", VEC2);
                read(table, "vertex.midBlock", VEC4);
                read(table, "vertex.id", AvelShaderType.INT);
                read(table, "vertex.instance", AvelShaderType.INT);
                read(table, "vertex.dhMaterial", AvelShaderType.INT);
                write(table, "position", VEC4);
            }
            case TESS_CONTROL -> {
                tess(table);
                write(table, "tess.outer", new AvelShaderType.Array(AvelShaderType.FLOAT, 4));
                write(table, "tess.inner", new AvelShaderType.Array(AvelShaderType.FLOAT, 2));
                read(table, "position.in", POSITIONS);
                write(table, "position", POSITIONS);
            }
            case TESS_EVALUATION -> {
                read(table, "tess.coord", VEC3);
                tess(table);
                read(table, "tess.outer", new AvelShaderType.Array(AvelShaderType.FLOAT, 4));
                read(table, "tess.inner", new AvelShaderType.Array(AvelShaderType.FLOAT, 2));
                read(table, "position.in", POSITIONS);
                write(table, "position", VEC4);
            }
            case GEOMETRY -> {
                read(table, "geometry.primitive", AvelShaderType.INT);
                read(table, "geometry.invocation", AvelShaderType.INT);
                read(table, "position.in", POSITIONS);
                write(table, "position", VEC4);
            }
            case FRAGMENT -> {
                read(table, "fragment.coord", VEC4);
                write(table, "fragment.depth", AvelShaderType.FLOAT);
                read(table, "fragment.front", AvelShaderType.BOOL);
                read(table, ALPHA_TESTED, AvelShaderType.BOOL);
                if (isFullscreen) screen(table);
            }
            case COMPUTE -> {
                read(table, "compute.id", UVEC3);
                read(table, "compute.local", UVEC3);
                read(table, "compute.group", UVEC3);
                read(table, "compute.index", AvelShaderType.UINT);
                read(table, "compute.groups", UVEC3);
            }
        }
        return table;
    }

    private static void tess(Map<String, Builtin> table) {
        read(table, "tess.invocation", AvelShaderType.INT);
        read(table, "tess.vertices", AvelShaderType.INT);
        read(table, "tess.primitive", AvelShaderType.INT);
    }

    private static void screen(Map<String, Builtin> table) {
        read(table, "screen.uv", VEC2);
        write(table, "screen.color", VEC4);
    }

    private static void read(Map<String, Builtin> table, String name, AvelShaderType type) {
        table.put(name, new Builtin(name, type, false));
    }

    private static void write(Map<String, Builtin> table, String name, AvelShaderType type) {
        table.put(name, new Builtin(name, type, true));
    }
}
