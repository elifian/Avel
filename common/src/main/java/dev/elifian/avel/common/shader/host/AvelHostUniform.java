package dev.elifian.avel.common.shader.host;

import dev.elifian.avel.common.shader.type.AvelShaderType;
import dev.elifian.avel.common.shader.type.AvelShaderType.Numeric;
import dev.elifian.avel.common.shader.type.AvelShaderType.Scalar;

/**
 * A uniform or sampler a host component or a mod provides, by its final name. {@code type} is what AvelSL sees and
 * {@code storage} what the host writes into the uniform block; they differ only for a flag stored as an int and a mat3
 * stored as a mat4, which {@link #read} converts.
 */
public record AvelHostUniform(String name, Type type, Type storage) {
    public enum Type {
        BOOL("bool", Numeric.scalar(Scalar.BOOL)),
        FLOAT("float", AvelShaderType.FLOAT),
        INT("int", AvelShaderType.INT),
        VEC2("vec2", Numeric.vector(Scalar.FLOAT, 2)),
        VEC3("vec3", Numeric.vector(Scalar.FLOAT, 3)),
        VEC4("vec4", Numeric.vector(Scalar.FLOAT, 4)),
        IVEC2("ivec2", Numeric.vector(Scalar.INT, 2)),
        IVEC3("ivec3", Numeric.vector(Scalar.INT, 3)),
        IVEC4("ivec4", Numeric.vector(Scalar.INT, 4)),
        MAT3("mat3", Numeric.matrix(3, 3)),
        MAT4("mat4", Numeric.matrix(4, 4)),
        SAMPLER_2D("sampler2D", null),
        SAMPLER_BUFFER("samplerBuffer", null);

        private final String slName;
        private final Numeric numeric;

        Type(String slName, Numeric numeric) {
            this.slName = slName;
            this.numeric = numeric;
        }

        /** The type as AvelSL spells it. */
        public String slName() {
            return this.slName;
        }

        /** The AvelSL type of a numeric uniform; null for a sampler. */
        public Numeric numeric() {
            return this.numeric;
        }

        /** A sampler is declared with {@code texture}, any other type with {@code uniform}. */
        public boolean isSampler() {
            return this.numeric == null;
        }

        /** The type spelled {@code slName} in GLSL and AvelSL alike. */
        public static Type of(String slName) {
            for (Type type : values()) {
                if (type.slName.equals(slName)) return type;
            }
            throw new IllegalArgumentException("No host uniform type " + slName);
        }
    }

    public AvelHostUniform {
        boolean isFlag = type == Type.BOOL && storage == Type.INT;
        boolean isNormalMatrix = type == Type.MAT3 && storage == Type.MAT4;
        if (type != storage && !isFlag && !isNormalMatrix) throw new IllegalArgumentException(name + " cannot be read as " + type + " from " + storage);
    }

    public AvelHostUniform(String name, Type type) {
        this(name, type, type);
    }

    public boolean isConverted() {
        return this.type != this.storage;
    }

    /** GLSL that reads this uniform as its AvelSL type from an expression of its storage type. */
    public String read(String storageExpression) {
        if (this.type == Type.BOOL) return "(" + storageExpression + " != 0)";
        if (this.type == Type.MAT3) return "mat3(" + storageExpression + ")";
        return storageExpression;
    }
}
