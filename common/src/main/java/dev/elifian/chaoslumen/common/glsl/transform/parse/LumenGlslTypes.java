package dev.elifian.chaoslumen.common.glsl.transform.parse;

import dev.elifian.chaoslumen.common.runtime.uniform.LumenFrameLayout;
import java.util.Set;

public final class LumenGlslTypes {
    private static final int SCALAR_COMPONENTS = 1;
    private static final int MATRIX_COMPONENTS = 16;
    private static final int NOT_A_VALUE_TYPE = 0;
    private static final int VECTOR_NAME_LENGTH = 4;
    private static final int VECTOR_SIZE_POSITION = 3;
    private static final int VERTEX_FETCH_W_COMPONENT = 3;
    private static final String VECTOR_PREFIX = "vec";
    private static final String MATRIX_PREFIX = "mat";
    private static final Set<String> SCALAR_TYPES = Set.of("float", "int", "uint", "bool");
    private static final Set<String> MATRIX_TYPES = Set.of("mat2", "mat3", "mat4", "mat2x2", "mat3x3", "mat4x4",
            "mat2x3", "mat2x4", "mat3x2", "mat3x4", "mat4x2", "mat4x3");

    private LumenGlslTypes() {
    }

    public static boolean isOpaque(String type) {
        String baseType = hasIntegerOpaquePrefix(type) ? type.substring(1) : type;
        return baseType.startsWith("sampler") || baseType.startsWith("image") || type.equals("atomic_uint");
    }

    public static boolean isImage(String type) {
        return type.contains("image");
    }

    public static String frameMemberType(String name) {
        LumenFrameLayout.Member member = LumenFrameLayout.member(name);
        if (member == null) {
            return null;
        }
        String type = member.type().glsl();
        return member.isArray() ? type + "[" + member.arrayLength() + "]" : type;
    }

    public static String convertUniform(String fromType, String toType, String expression) {
        return convert(fromType, toType, expression, false);
    }

    public static String convertAttribute(String fromType, String toType, String expression) {
        return convert(fromType, toType, expression, true);
    }

    private static String convert(String fromType, String toType, String expression, boolean padsLikeVertexFetch) {
        if (fromType.equals(toType)) {
            return expression;
        }
        int fromSize = componentCount(fromType);
        int toSize = componentCount(toType);
        if (fromSize == NOT_A_VALUE_TYPE || toSize == NOT_A_VALUE_TYPE) {
            return null;
        }
        if (fromType.startsWith(MATRIX_PREFIX) || toType.startsWith(MATRIX_PREFIX)) {
            return convertMatrix(fromType, toType, expression);
        }
        if (toSize == SCALAR_COMPONENTS) {
            return fromSize == SCALAR_COMPONENTS ? construct(toType, expression)
                    : construct(toType, firstComponent(expression));
        }
        boolean isScalarSplat = fromSize == SCALAR_COMPONENTS && !padsLikeVertexFetch;
        if (isScalarSplat || toSize <= fromSize) {
            return construct(toType, expression);
        }
        return constructPadded(toType, expression, fromSize, toSize, padsLikeVertexFetch);
    }

    private static String convertMatrix(String fromType, String toType, String expression) {
        boolean areBothMatrices = fromType.startsWith(MATRIX_PREFIX) && toType.startsWith(MATRIX_PREFIX);
        return areBothMatrices ? construct(toType, expression) : null;
    }

    private static String constructPadded(String type, String expression, int fromSize, int toSize,
            boolean padsLikeVertexFetch) {
        StringBuilder text = new StringBuilder(type).append('(').append(expression);
        for (int component = fromSize; component < toSize; component++) {
            boolean isFetchedW = padsLikeVertexFetch && component == VERTEX_FETCH_W_COMPONENT;
            text.append(", ").append(isFetchedW ? "1" : "0");
        }
        return text.append(')').toString();
    }

    private static String construct(String type, String expression) {
        return type + "(" + expression + ")";
    }

    private static String firstComponent(String expression) {
        return "(" + expression + ").x";
    }

    public static int componentCount(String type) {
        if (SCALAR_TYPES.contains(type)) {
            return SCALAR_COMPONENTS;
        }
        if (MATRIX_TYPES.contains(type)) {
            return MATRIX_COMPONENTS;
        }
        String floatName = hasNonFloatVectorPrefix(type) ? type.substring(1) : type;
        if (isVectorName(floatName)) {
            return floatName.charAt(VECTOR_SIZE_POSITION) - '0';
        }
        return NOT_A_VALUE_TYPE;
    }

    private static boolean isVectorName(String name) {
        if (name.length() != VECTOR_NAME_LENGTH || !name.startsWith(VECTOR_PREFIX)) {
            return false;
        }
        char size = name.charAt(VECTOR_SIZE_POSITION);
        return size >= '2' && size <= '4';
    }

    private static boolean hasNonFloatVectorPrefix(String type) {
        return type.startsWith("i") || type.startsWith("u") || type.startsWith("b");
    }

    private static boolean hasIntegerOpaquePrefix(String type) {
        return type.startsWith("isampler") || type.startsWith("usampler") || type.startsWith("iimage")
                || type.startsWith("uimage");
    }
}
