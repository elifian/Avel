package dev.elifian.avel.common.shader.type;

import java.util.List;

/**
 * A type of the typed AvelSL IR. Instances are immutable values: two types are the same type exactly when they are equal.
 * {@link #toString()} gives the GLSL spelling for numeric, opaque and array types and the qualified name for structs.
 */
public sealed interface AvelShaderType {
    Void VOID = new Void();
    Numeric BOOL = Numeric.scalar(Scalar.BOOL);
    Numeric INT = Numeric.scalar(Scalar.INT);
    Numeric UINT = Numeric.scalar(Scalar.UINT);
    Numeric FLOAT = Numeric.scalar(Scalar.FLOAT);

    <R> R accept(Visitor<R> visitor);

    interface Visitor<R> {
        R visitVoid(Void type);

        R visitNumeric(Numeric type);

        R visitOpaque(Opaque type);

        R visitArray(Array type);

        R visitStruct(Struct type);

        R visitParameter(Parameter type);
    }

    enum Scalar {
        BOOL("b", "bool"),
        INT("i", "int"),
        UINT("u", "uint"),
        FLOAT("", "float");

        /** GLSL vector and opaque type prefix: {@code ivec3}, {@code usampler2D}. */
        public final String prefix;
        public final String glslName;

        Scalar(String prefix, String glslName) {
            this.prefix = prefix;
            this.glslName = glslName;
        }
    }

    record Void() implements AvelShaderType {
        @Override
        public <R> R accept(Visitor<R> visitor) {
            return visitor.visitVoid(this);
        }

        @Override
        public String toString() {
            return "void";
        }
    }

    /** A scalar (1x1), a vector ({@code columns} 1, {@code rows} 2 to 4) or a float matrix ({@code columns} x {@code rows}, each 2 to 4). */
    record Numeric(Scalar scalar, int columns, int rows) implements AvelShaderType {
        public static Numeric scalar(Scalar scalar) {
            return new Numeric(scalar, 1, 1);
        }

        public static Numeric vector(Scalar scalar, int size) {
            return new Numeric(scalar, 1, size);
        }

        public static Numeric matrix(int columns, int rows) {
            return new Numeric(Scalar.FLOAT, columns, rows);
        }

        public boolean isScalar() {
            return this.columns == 1 && this.rows == 1;
        }

        public boolean isVector() {
            return this.columns == 1 && this.rows > 1;
        }

        public boolean isMatrix() {
            return this.columns > 1;
        }

        public int componentCount() {
            return this.columns * this.rows;
        }

        /** Returns the same shape with another scalar; matrices exist only for float. */
        public Numeric withScalar(Scalar other) {
            return new Numeric(other, this.columns, this.rows);
        }

        /** Returns the type of one column of a matrix, one component of a vector, or this scalar. */
        public Numeric element() {
            if (this.isMatrix()) return vector(this.scalar, this.rows);
            return scalar(this.scalar);
        }

        @Override
        public <R> R accept(Visitor<R> visitor) {
            return visitor.visitNumeric(this);
        }

        @Override
        public String toString() {
            if (this.isScalar()) return this.scalar.glslName;
            if (this.isVector()) return this.scalar.prefix + "vec" + this.rows;
            return this.columns == this.rows ? "mat" + this.columns : "mat" + this.columns + "x" + this.rows;
        }
    }

    enum Kind { SAMPLER, IMAGE }

    enum Dimension {
        D1("1D", 1),
        D2("2D", 2),
        D3("3D", 3),
        CUBE("Cube", 3),
        RECT("2DRect", 2),
        BUFFER("Buffer", 1),
        D2_MULTISAMPLE("2DMS", 2);

        public final String suffix;
        /** Components of a texel coordinate without the array layer. */
        public final int coordinates;

        Dimension(String suffix, int coordinates) {
            this.suffix = suffix;
            this.coordinates = coordinates;
        }
    }

    /** A sampler or image; {@code name} is the GLSL type name, such as {@code usampler2DArray} or {@code sampler2DShadow}. */
    record Opaque(String name, Kind kind, Scalar sampled, Dimension dimension, boolean isArrayed, boolean isShadow) implements AvelShaderType {
        public static Opaque of(Kind kind, Scalar sampled, Dimension dimension, boolean isArrayed, boolean isShadow) {
            String base = kind == Kind.SAMPLER ? "sampler" : "image";
            String name = sampled.prefix + base + dimension.suffix + (isArrayed ? "Array" : "") + (isShadow ? "Shadow" : "");
            return new Opaque(name, kind, sampled, dimension, isArrayed, isShadow);
        }

        @Override
        public <R> R accept(Visitor<R> visitor) {
            return visitor.visitOpaque(this);
        }

        @Override
        public String toString() {
            return this.name;
        }
    }

    /**
     * A fixed array, or an unsized one when {@code length} is 0: the last member of a storage buffer, or a per-vertex input or
     * output of a tessellation or geometry stage.
     * <p>
     * {@code lengthOf} names, as {@code module:NAME}, the specialized option or the constant computed from them whose value is
     * the length, null for a length written as a constant. Such a length differs between variants: {@code length} is its
     * smallest value over every allowed option value, and the linker replaces the array with the fixed one of the variant.
     */
    record Array(AvelShaderType element, int length, String lengthOf) implements AvelShaderType {
        public Array(AvelShaderType element, int length) {
            this(element, length, null);
        }

        public boolean isRuntimeSized() {
            return this.length == 0;
        }

        public boolean isOptionSized() {
            return this.lengthOf != null;
        }

        @Override
        public <R> R accept(Visitor<R> visitor) {
            return visitor.visitArray(this);
        }

        @Override
        public String toString() {
            if (this.lengthOf != null) return this.element + "[" + this.lengthOf.substring(this.lengthOf.lastIndexOf(':') + 1) + "]";
            return this.element + "[" + (this.length == 0 ? "" : this.length) + "]";
        }
    }

    record Field(String name, AvelShaderType type) {
    }

    /**
     * A struct declared in module {@code module}. {@code interfaces} holds the qualified names ({@code module:Name}) of the
     * interfaces it implements.
     */
    record Struct(String module, String name, List<Field> fields, List<String> interfaces) implements AvelShaderType {
        public Field field(String fieldName) {
            for (Field field : this.fields) {
                if (field.name().equals(fieldName)) return field;
            }
            return null;
        }

        public String qualifiedName() {
            return this.module + ":" + this.name;
        }

        @Override
        public <R> R accept(Visitor<R> visitor) {
            return visitor.visitStruct(this);
        }

        @Override
        public String toString() {
            return this.qualifiedName();
        }
    }

    /** A type parameter of a generic function; {@code bounds} holds the qualified names of the interfaces it must implement. */
    record Parameter(String name, List<String> bounds) implements AvelShaderType {
        @Override
        public <R> R accept(Visitor<R> visitor) {
            return visitor.visitParameter(this);
        }

        @Override
        public String toString() {
            return this.name;
        }
    }
}
