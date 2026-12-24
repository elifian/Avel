package dev.elifian.avel.common.shader.check;

import dev.elifian.avel.common.shader.type.AvelShaderType;
import dev.elifian.avel.common.shader.type.AvelShaderType.Dimension;
import dev.elifian.avel.common.shader.type.AvelShaderType.Kind;
import dev.elifian.avel.common.shader.type.AvelShaderType.Numeric;
import dev.elifian.avel.common.shader.type.AvelShaderType.Opaque;
import dev.elifian.avel.common.shader.type.AvelShaderType.Scalar;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The built-in type names of AvelSL and the GLSL 4.5 implicit conversion rules between them. */
public final class AvelShaderTypes {
    private static final Map<String, AvelShaderType> NAMED = new HashMap<>();
    static final List<Numeric> FLOAT_VECTORS = List.of(AvelShaderType.FLOAT, Numeric.vector(Scalar.FLOAT, 2), Numeric.vector(Scalar.FLOAT, 3), Numeric.vector(Scalar.FLOAT, 4));
    static final List<Opaque> OPAQUES;

    static {
        NAMED.put("void", AvelShaderType.VOID);
        for (Scalar scalar : Scalar.values()) {
            NAMED.put(scalar.glslName, Numeric.scalar(scalar));
            for (int size = 2; size <= 4; size++) NAMED.put(scalar.prefix + "vec" + size, Numeric.vector(scalar, size));
        }
        for (int columns = 2; columns <= 4; columns++) {
            for (int rows = 2; rows <= 4; rows++) NAMED.put(Numeric.matrix(columns, rows).toString(), Numeric.matrix(columns, rows));
            NAMED.put("mat" + columns + "x" + columns, Numeric.matrix(columns, columns));
        }
        List<Opaque> opaques = new ArrayList<>();
        for (Kind kind : Kind.values()) {
            for (Scalar sampled : List.of(Scalar.FLOAT, Scalar.INT, Scalar.UINT)) {
                for (Dimension dimension : Dimension.values()) {
                    opaques.add(Opaque.of(kind, sampled, dimension, false, false));
                    boolean canArray = dimension == Dimension.D1 || dimension == Dimension.D2 || dimension == Dimension.CUBE || dimension == Dimension.D2_MULTISAMPLE;
                    if (canArray) opaques.add(Opaque.of(kind, sampled, dimension, true, false));
                    boolean canShadow = kind == Kind.SAMPLER && sampled == Scalar.FLOAT && (dimension == Dimension.D1 || dimension == Dimension.D2 || dimension == Dimension.CUBE || dimension == Dimension.RECT);
                    if (canShadow) opaques.add(Opaque.of(kind, sampled, dimension, false, true));
                    if (canShadow && dimension != Dimension.RECT) opaques.add(Opaque.of(kind, sampled, dimension, true, true));
                }
            }
        }
        OPAQUES = Collections.unmodifiableList(opaques);
        for (Opaque opaque : opaques) NAMED.put(opaque.name(), opaque);
    }

    private AvelShaderTypes() {
    }

    /** Returns the built-in type spelled {@code name}, or null when it is not a built-in type name. */
    public static AvelShaderType named(String name) {
        return NAMED.get(name);
    }

    public static Numeric vector(Scalar scalar, int size) {
        return size == 1 ? Numeric.scalar(scalar) : Numeric.vector(scalar, size);
    }

    /** Returns 0 when {@code from} is {@code to}, 1 when an implicit conversion reaches it, and -1 when none does. */
    public static int conversionCost(AvelShaderType from, AvelShaderType to) {
        if (from.equals(to)) return 0;
        if (!(from instanceof Numeric source) || !(to instanceof Numeric target)) return -1;
        if (source.columns() != target.columns() || source.rows() != target.rows()) return -1;
        return converts(source.scalar(), target.scalar()) ? 1 : -1;
    }

    public static boolean converts(Scalar from, Scalar to) {
        if (from == to) return true;
        if (from == Scalar.INT) return to == Scalar.UINT || to == Scalar.FLOAT;
        return from == Scalar.UINT && to == Scalar.FLOAT;
    }

    /** Returns the scalar both operands convert to (GLSL 4.5 section 4.1.10), or null when neither converts to the other. */
    public static Scalar common(Scalar left, Scalar right) {
        if (converts(left, right)) return right;
        if (converts(right, left)) return left;
        return null;
    }

    /** Returns the sampler a target or image of this pixel format is sampled through, of {@code dimension}. */
    public static Opaque samplerOf(String format, Dimension dimension) {
        return Opaque.of(Kind.SAMPLER, formatScalar(format), dimension, false, false);
    }

    public static Opaque imageOf(String format, Dimension dimension) {
        return Opaque.of(Kind.IMAGE, formatScalar(format), dimension, false, false);
    }

    /** Returns the sampled scalar of a pixel format: {@code UI} formats are unsigned, other {@code I} formats signed. */
    public static Scalar formatScalar(String format) {
        if (format.endsWith("UI")) return Scalar.UINT;
        if (format.endsWith("I")) return Scalar.INT;
        return Scalar.FLOAT;
    }

    public static boolean isScalar(AvelShaderType type) {
        return type instanceof Numeric numeric && numeric.isScalar();
    }

    public static boolean isIntegral(AvelShaderType type) {
        return type instanceof Numeric numeric && (numeric.scalar() == Scalar.INT || numeric.scalar() == Scalar.UINT) && !numeric.isMatrix();
    }

    public static boolean isBoolScalar(AvelShaderType type) {
        return AvelShaderType.BOOL.equals(type);
    }

    /** Reports whether values of the type may live in a variable: no void and no opaque type. */
    public static boolean isStorable(AvelShaderType type) {
        if (type instanceof AvelShaderType.Array array) return isStorable(array.element());
        return !(type instanceof AvelShaderType.Void) && !(type instanceof Opaque);
    }
}
