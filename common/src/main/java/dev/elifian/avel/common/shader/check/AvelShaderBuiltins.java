package dev.elifian.avel.common.shader.check;

import dev.elifian.avel.common.shader.ir.AvelShaderIr.Qualifier;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Stage;
import dev.elifian.avel.common.shader.type.AvelShaderType;
import dev.elifian.avel.common.shader.type.AvelShaderType.Dimension;
import dev.elifian.avel.common.shader.type.AvelShaderType.Kind;
import dev.elifian.avel.common.shader.type.AvelShaderType.Numeric;
import dev.elifian.avel.common.shader.type.AvelShaderType.Opaque;
import dev.elifian.avel.common.shader.type.AvelShaderType.Scalar;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The GLSL 4.5 built-in function table (GLSL 4.50 specification, chapter 8), without double precision and atomic counter
 * overloads, which AvelSL has no types for. Every overload is listed with concrete types.
 */
public final class AvelShaderBuiltins {
    /** One overload; {@code stages} lists where it may run. */
    public record Signature(String name, List<AvelShaderType> parameters, List<Qualifier> qualifiers, AvelShaderType returnType, Set<Stage> stages) {
        public boolean isRestricted() {
            return this.stages.size() < Stage.values().length;
        }

        @Override
        public String toString() {
            List<String> types = new ArrayList<>();
            for (int i = 0; i < this.parameters.size(); i++) {
                Qualifier qualifier = this.qualifiers.get(i);
                types.add((qualifier == Qualifier.NONE ? "" : qualifier.name().toLowerCase() + " ") + this.parameters.get(i));
            }
            return this.returnType + " " + this.name + "(" + String.join(", ", types) + ")";
        }
    }

    private static final Set<Stage> ALL = Collections.unmodifiableSet(EnumSet.allOf(Stage.class));
    private static final Set<Stage> FRAGMENT = Collections.unmodifiableSet(EnumSet.of(Stage.FRAGMENT));
    private static final Set<Stage> GEOMETRY = Collections.unmodifiableSet(EnumSet.of(Stage.GEOMETRY));
    private static final Set<Stage> COMPUTE = Collections.unmodifiableSet(EnumSet.of(Stage.COMPUTE));
    private static final Set<Stage> BARRIER = Collections.unmodifiableSet(EnumSet.of(Stage.COMPUTE, Stage.TESS_CONTROL));

    /*
     * Generic spellings, as in the specification: genF/genI/genU/genB are the scalar and the 2 to 4 component vectors of one
     * size per overload, vecF/vecI/vecU/vecB only the vectors; every generic word of one line takes the same size.
     */
    private static final String[] COMMON = {
            "genF radians(genF)", "genF degrees(genF)", "genF sin(genF)", "genF cos(genF)", "genF tan(genF)", "genF asin(genF)", "genF acos(genF)",
            "genF atan(genF,genF)", "genF atan(genF)", "genF sinh(genF)", "genF cosh(genF)", "genF tanh(genF)", "genF asinh(genF)", "genF acosh(genF)", "genF atanh(genF)",
            "genF pow(genF,genF)", "genF exp(genF)", "genF log(genF)", "genF exp2(genF)", "genF log2(genF)", "genF sqrt(genF)", "genF inversesqrt(genF)",
            "genF abs(genF)", "genI abs(genI)", "genF sign(genF)", "genI sign(genI)", "genF floor(genF)", "genF trunc(genF)", "genF round(genF)",
            "genF roundEven(genF)", "genF ceil(genF)", "genF fract(genF)", "genF mod(genF,float)", "genF mod(genF,genF)", "genF modf(genF,out genF)",
            "genF min(genF,genF)", "genF min(genF,float)", "genI min(genI,genI)", "genI min(genI,int)", "genU min(genU,genU)", "genU min(genU,uint)",
            "genF max(genF,genF)", "genF max(genF,float)", "genI max(genI,genI)", "genI max(genI,int)", "genU max(genU,genU)", "genU max(genU,uint)",
            "genF clamp(genF,genF,genF)", "genF clamp(genF,float,float)", "genI clamp(genI,genI,genI)", "genI clamp(genI,int,int)",
            "genU clamp(genU,genU,genU)", "genU clamp(genU,uint,uint)", "genF mix(genF,genF,genF)", "genF mix(genF,genF,float)",
            "genF mix(genF,genF,genB)", "genI mix(genI,genI,genB)", "genU mix(genU,genU,genB)", "genB mix(genB,genB,genB)",
            "genF step(genF,genF)", "genF step(float,genF)", "genF smoothstep(genF,genF,genF)", "genF smoothstep(float,float,genF)",
            "genB isnan(genF)", "genB isinf(genF)", "genI floatBitsToInt(genF)", "genU floatBitsToUint(genF)", "genF intBitsToFloat(genI)",
            "genF uintBitsToFloat(genU)", "genF fma(genF,genF,genF)", "genF frexp(genF,out genI)", "genF ldexp(genF,genI)",
            "uint packUnorm2x16(vec2)", "uint packSnorm2x16(vec2)", "uint packUnorm4x8(vec4)", "uint packSnorm4x8(vec4)",
            "vec2 unpackUnorm2x16(uint)", "vec2 unpackSnorm2x16(uint)", "vec4 unpackUnorm4x8(uint)", "vec4 unpackSnorm4x8(uint)",
            "uint packHalf2x16(vec2)", "vec2 unpackHalf2x16(uint)",
            "float length(genF)", "float distance(genF,genF)", "float dot(genF,genF)", "vec3 cross(vec3,vec3)", "genF normalize(genF)",
            "genF faceforward(genF,genF,genF)", "genF reflect(genF,genF)", "genF refract(genF,genF,float)",
            "vecB lessThan(vecF,vecF)", "vecB lessThan(vecI,vecI)", "vecB lessThan(vecU,vecU)",
            "vecB lessThanEqual(vecF,vecF)", "vecB lessThanEqual(vecI,vecI)", "vecB lessThanEqual(vecU,vecU)",
            "vecB greaterThan(vecF,vecF)", "vecB greaterThan(vecI,vecI)", "vecB greaterThan(vecU,vecU)",
            "vecB greaterThanEqual(vecF,vecF)", "vecB greaterThanEqual(vecI,vecI)", "vecB greaterThanEqual(vecU,vecU)",
            "vecB equal(vecF,vecF)", "vecB equal(vecI,vecI)", "vecB equal(vecU,vecU)", "vecB equal(vecB,vecB)",
            "vecB notEqual(vecF,vecF)", "vecB notEqual(vecI,vecI)", "vecB notEqual(vecU,vecU)", "vecB notEqual(vecB,vecB)",
            "bool any(vecB)", "bool all(vecB)", "vecB not(vecB)",
            "genU uaddCarry(genU,genU,out genU)", "genU usubBorrow(genU,genU,out genU)", "void umulExtended(genU,genU,out genU,out genU)",
            "void imulExtended(genI,genI,out genI,out genI)", "genI bitfieldExtract(genI,int,int)", "genU bitfieldExtract(genU,int,int)",
            "genI bitfieldInsert(genI,genI,int,int)", "genU bitfieldInsert(genU,genU,int,int)", "genI bitfieldReverse(genI)", "genU bitfieldReverse(genU)",
            "genI bitCount(genI)", "genI bitCount(genU)", "genI findLSB(genI)", "genI findLSB(genU)", "genI findMSB(genI)", "genI findMSB(genU)",
            "int atomicAdd(inout int,int)", "uint atomicAdd(inout uint,uint)", "int atomicMin(inout int,int)", "uint atomicMin(inout uint,uint)",
            "int atomicMax(inout int,int)", "uint atomicMax(inout uint,uint)", "int atomicAnd(inout int,int)", "uint atomicAnd(inout uint,uint)",
            "int atomicOr(inout int,int)", "uint atomicOr(inout uint,uint)", "int atomicXor(inout int,int)", "uint atomicXor(inout uint,uint)",
            "int atomicExchange(inout int,int)", "uint atomicExchange(inout uint,uint)", "int atomicCompSwap(inout int,int,int)",
            "uint atomicCompSwap(inout uint,uint,uint)", "float noise1(genF)", "vec2 noise2(genF)", "vec3 noise3(genF)", "vec4 noise4(genF)",
            "void memoryBarrier()", "void memoryBarrierAtomicCounter()", "void memoryBarrierBuffer()", "void memoryBarrierImage()",
    };
    private static final String[] FRAGMENT_ONLY = {
            "genF dFdx(genF)", "genF dFdy(genF)", "genF dFdxFine(genF)", "genF dFdyFine(genF)", "genF dFdxCoarse(genF)", "genF dFdyCoarse(genF)",
            "genF fwidth(genF)", "genF fwidthFine(genF)", "genF fwidthCoarse(genF)", "genF interpolateAtCentroid(genF)",
            "genF interpolateAtSample(genF,int)", "genF interpolateAtOffset(genF,vec2)",
    };
    private static final String[] GEOMETRY_ONLY = {"void EmitVertex()", "void EndPrimitive()", "void EmitStreamVertex(int)", "void EndStreamPrimitive(int)"};
    private static final String[] COMPUTE_ONLY = {"void memoryBarrierShared()", "void groupMemoryBarrier()"};

    private static final Map<String, List<Signature>> TABLE = new HashMap<>();

    static {
        for (String line : COMMON) addLine(line, ALL);
        for (String line : FRAGMENT_ONLY) addLine(line, FRAGMENT);
        for (String line : GEOMETRY_ONLY) addLine(line, GEOMETRY);
        for (String line : COMPUTE_ONLY) addLine(line, COMPUTE);
        addLine("void barrier()", BARRIER);
        addMatrixFunctions();
        for (Opaque opaque : AvelShaderTypes.OPAQUES) {
            if (opaque.kind() == Kind.SAMPLER) addTextureFunctions(opaque);
            else addImageFunctions(opaque);
        }
        TABLE.replaceAll((name, overloads) -> List.copyOf(overloads));
    }

    private AvelShaderBuiltins() {
    }

    /** Returns every overload of the built-in function {@code name}, empty when there is none. */
    public static List<Signature> overloads(String name) {
        return TABLE.getOrDefault(name, List.of());
    }

    public static boolean exists(String name) {
        return TABLE.containsKey(name);
    }

    private static void addLine(String line, Set<Stage> stages) {
        int space = line.indexOf(' ');
        int open = line.indexOf('(');
        String returnWord = line.substring(0, space);
        String name = line.substring(space + 1, open);
        String inside = line.substring(open + 1, line.length() - 1);
        List<String> words = inside.isEmpty() ? List.of() : List.of(inside.split(","));
        boolean isGeneric = line.contains("gen");
        boolean isVector = line.contains("vecF") || line.contains("vecI") || line.contains("vecU") || line.contains("vecB");
        int first = isGeneric ? 1 : isVector ? 2 : 0;
        int last = isGeneric || isVector ? 4 : 0;
        for (int size = first; size <= last; size++) {
            List<AvelShaderType> parameters = new ArrayList<>();
            List<Qualifier> qualifiers = new ArrayList<>();
            for (String word : words) {
                String type = word;
                Qualifier qualifier = Qualifier.NONE;
                if (word.startsWith("out ")) {
                    qualifier = Qualifier.OUT;
                    type = word.substring(4);
                } else if (word.startsWith("inout ")) {
                    qualifier = Qualifier.INOUT;
                    type = word.substring(6);
                }
                parameters.add(resolve(type, size));
                qualifiers.add(qualifier);
            }
            add(new Signature(name, List.copyOf(parameters), List.copyOf(qualifiers), resolve(returnWord, size), stages));
        }
    }

    private static AvelShaderType resolve(String word, int size) {
        if (word.length() == 4 && (word.startsWith("gen") || word.startsWith("vec")) && "FIUB".indexOf(word.charAt(3)) >= 0) {
            Scalar scalar = switch (word.charAt(3)) {
                case 'F' -> Scalar.FLOAT;
                case 'I' -> Scalar.INT;
                case 'U' -> Scalar.UINT;
                default -> Scalar.BOOL;
            };
            return AvelShaderTypes.vector(scalar, size);
        }
        return AvelShaderTypes.named(word);
    }

    /* Generic lines overlap at size one ({@code min(genF,genF)} and {@code min(genF,float)}); the first spelling wins. */
    private static void add(Signature signature) {
        List<Signature> overloads = TABLE.computeIfAbsent(signature.name(), name -> new ArrayList<>());
        for (Signature existing : overloads) {
            if (existing.parameters().equals(signature.parameters())) return;
        }
        overloads.add(signature);
    }

    private static void add(String name, AvelShaderType returnType, Set<Stage> stages, AvelShaderType... parameters) {
        List<Qualifier> qualifiers = Collections.nCopies(parameters.length, Qualifier.NONE);
        add(new Signature(name, List.of(parameters), qualifiers, returnType, stages));
    }

    private static void addMatrixFunctions() {
        for (int columns = 2; columns <= 4; columns++) {
            for (int rows = 2; rows <= 4; rows++) {
                Numeric matrix = Numeric.matrix(columns, rows);
                add("matrixCompMult", matrix, ALL, matrix, matrix);
                add("transpose", Numeric.matrix(rows, columns), ALL, matrix);
                add("outerProduct", matrix, ALL, Numeric.vector(Scalar.FLOAT, rows), Numeric.vector(Scalar.FLOAT, columns));
            }
            Numeric square = Numeric.matrix(columns, columns);
            add("determinant", AvelShaderType.FLOAT, ALL, square);
            add("inverse", square, ALL, square);
        }
    }

    private static Numeric floats(int size) {
        return AvelShaderTypes.vector(Scalar.FLOAT, size);
    }

    private static Numeric ints(int size) {
        return AvelShaderTypes.vector(Scalar.INT, size);
    }

    /* Texture lookups of GLSL 4.50 section 8.9, overload by overload, for one sampler type. */
    private static void addTextureFunctions(Opaque sampler) {
        Dimension dimension = sampler.dimension();
        boolean isArrayed = sampler.isArrayed();
        boolean isShadow = sampler.isShadow();
        int coordinates = dimension.coordinates + (isArrayed ? 1 : 0);
        Numeric texel = isShadow ? AvelShaderType.FLOAT : Numeric.vector(sampler.sampled(), 4);
        Numeric gatherTexel = Numeric.vector(sampler.sampled(), 4);
        boolean isCube = dimension == Dimension.CUBE;
        boolean isRect = dimension == Dimension.RECT;
        boolean isBuffer = dimension == Dimension.BUFFER;
        boolean isMultisample = dimension == Dimension.D2_MULTISAMPLE;
        boolean hasMips = !isRect && !isBuffer && !isMultisample;
        int sizeComponents = isCube ? 2 + (isArrayed ? 1 : 0) : coordinates;
        Numeric size = ints(sizeComponents);
        int offsetSize = dimension == Dimension.D3 ? 3 : dimension == Dimension.D1 ? 1 : 2;
        Numeric offset = ints(offsetSize);
        Numeric gradient = floats(isCube ? 3 : dimension == Dimension.D3 ? 3 : dimension == Dimension.D1 ? 1 : 2);

        if (hasMips) {
            add("textureSize", size, ALL, sampler, AvelShaderType.INT);
            add("textureQueryLevels", AvelShaderType.INT, ALL, sampler);
            add("textureQueryLod", floats(2), FRAGMENT, sampler, floats(dimension.coordinates));
        } else {
            add("textureSize", size, ALL, sampler);
        }
        if (isMultisample) {
            add("textureSamples", AvelShaderType.INT, ALL, sampler);
            add("texelFetch", texel, ALL, sampler, ints(coordinates), AvelShaderType.INT);
            return;
        }
        if (isBuffer) {
            add("texelFetch", texel, ALL, sampler, AvelShaderType.INT);
            return;
        }

        Numeric lookup = floats(coordinates + (isShadow ? 1 : 0));
        boolean isCubeArrayShadow = isCube && isArrayed && isShadow;
        if (isCubeArrayShadow) {
            add("texture", texel, ALL, sampler, floats(4), AvelShaderType.FLOAT);
        } else {
            if (isShadow && dimension == Dimension.D1) lookup = floats(3);
            add("texture", texel, ALL, sampler, lookup);
            boolean hasBias = !isRect && !(isShadow && isArrayed && dimension == Dimension.D2);
            if (hasBias) add("texture", texel, ALL, sampler, lookup, AvelShaderType.FLOAT);
        }

        boolean canLod = !isRect && !(isShadow && (isCube || isArrayed && dimension == Dimension.D2));
        if (canLod) add("textureLod", texel, ALL, sampler, lookup, AvelShaderType.FLOAT);

        if (!isCube) {
            boolean hasBias = !isRect && !(isShadow && isArrayed);
            add("textureOffset", texel, ALL, sampler, lookup, offset);
            if (hasBias) add("textureOffset", texel, ALL, sampler, lookup, offset, AvelShaderType.FLOAT);
            if (canLod) add("textureLodOffset", texel, ALL, sampler, lookup, AvelShaderType.FLOAT, offset);
            if (!isShadow) {
                if (isRect) {
                    add("texelFetch", texel, ALL, sampler, ints(coordinates));
                    add("texelFetchOffset", texel, ALL, sampler, ints(coordinates), offset);
                } else {
                    add("texelFetch", texel, ALL, sampler, ints(coordinates), AvelShaderType.INT);
                    add("texelFetchOffset", texel, ALL, sampler, ints(coordinates), AvelShaderType.INT, offset);
                }
            }
        }
        if (!(isShadow && isCube && isArrayed)) {
            add("textureGrad", texel, ALL, sampler, lookup, gradient, gradient);
            if (!isCube) add("textureGradOffset", texel, ALL, sampler, lookup, gradient, gradient, offset);
        }

        if (!isArrayed && !isCube) addProjections(sampler, texel, offset, gradient, isShadow, isRect);
        addGather(sampler, gatherTexel, isShadow, isCube, isArrayed, coordinates, dimension);
    }

    private static void addProjections(Opaque sampler, Numeric texel, Numeric offset, Numeric gradient, boolean isShadow, boolean isRect) {
        List<Numeric> projected = new ArrayList<>();
        int coordinates = sampler.dimension().coordinates;
        if (isShadow) {
            projected.add(floats(4));
        } else {
            projected.add(floats(coordinates + 1));
            if (coordinates < 3) projected.add(floats(4));
        }
        for (Numeric coordinate : projected) {
            add("textureProj", texel, ALL, sampler, coordinate);
            add("textureProjOffset", texel, ALL, sampler, coordinate, offset);
            add("textureProjGrad", texel, ALL, sampler, coordinate, gradient, gradient);
            add("textureProjGradOffset", texel, ALL, sampler, coordinate, gradient, gradient, offset);
            if (isRect) continue;
            add("textureProj", texel, ALL, sampler, coordinate, AvelShaderType.FLOAT);
            add("textureProjOffset", texel, ALL, sampler, coordinate, offset, AvelShaderType.FLOAT);
            add("textureProjLod", texel, ALL, sampler, coordinate, AvelShaderType.FLOAT);
            add("textureProjLodOffset", texel, ALL, sampler, coordinate, AvelShaderType.FLOAT, offset);
        }
    }

    private static void addGather(Opaque sampler, Numeric texel, boolean isShadow, boolean isCube, boolean isArrayed, int coordinates, Dimension dimension) {
        boolean canGather = dimension == Dimension.D2 || dimension == Dimension.RECT || isCube;
        if (!canGather) return;
        Numeric coordinate = floats(coordinates);
        Numeric gatherTexel = isShadow ? floats(4) : texel;
        AvelShaderType offsets = new AvelShaderType.Array(ints(2), 4);
        if (isShadow) {
            add("textureGather", gatherTexel, ALL, sampler, coordinate, AvelShaderType.FLOAT);
        } else {
            add("textureGather", gatherTexel, ALL, sampler, coordinate);
            add("textureGather", gatherTexel, ALL, sampler, coordinate, AvelShaderType.INT);
        }
        if (isCube) return;
        if (isShadow) {
            add("textureGatherOffset", gatherTexel, ALL, sampler, coordinate, AvelShaderType.FLOAT, ints(2));
            add("textureGatherOffsets", gatherTexel, ALL, sampler, coordinate, AvelShaderType.FLOAT, offsets);
            return;
        }
        add("textureGatherOffset", gatherTexel, ALL, sampler, coordinate, ints(2));
        add("textureGatherOffset", gatherTexel, ALL, sampler, coordinate, ints(2), AvelShaderType.INT);
        add("textureGatherOffsets", gatherTexel, ALL, sampler, coordinate, offsets);
        add("textureGatherOffsets", gatherTexel, ALL, sampler, coordinate, offsets, AvelShaderType.INT);
    }

    /* Image functions of GLSL 4.50 section 8.12. */
    private static void addImageFunctions(Opaque image) {
        Dimension dimension = image.dimension();
        int coordinates = dimension.coordinates + (image.isArrayed() ? 1 : 0);
        boolean isMultisample = dimension == Dimension.D2_MULTISAMPLE;
        Numeric coordinate = ints(coordinates);
        Numeric texel = Numeric.vector(image.sampled(), 4);
        Numeric scalar = Numeric.scalar(image.sampled());
        int sizeComponents = dimension == Dimension.CUBE ? 2 + (image.isArrayed() ? 1 : 0) : coordinates;
        add("imageSize", ints(sizeComponents), ALL, image);
        if (isMultisample) {
            add("imageSamples", AvelShaderType.INT, ALL, image);
            add("imageLoad", texel, ALL, image, coordinate, AvelShaderType.INT);
            add("imageStore", AvelShaderType.VOID, ALL, image, coordinate, AvelShaderType.INT, texel);
        } else {
            add("imageLoad", texel, ALL, image, coordinate);
            add("imageStore", AvelShaderType.VOID, ALL, image, coordinate, texel);
        }
        List<AvelShaderType> prefix = new ArrayList<>(List.of(image, coordinate));
        if (isMultisample) prefix.add(AvelShaderType.INT);
        if (image.sampled() != Scalar.FLOAT) {
            for (String operation : List.of("imageAtomicAdd", "imageAtomicMin", "imageAtomicMax", "imageAtomicAnd", "imageAtomicOr", "imageAtomicXor", "imageAtomicExchange")) {
                addImageAtomic(operation, scalar, prefix, scalar);
            }
            addImageAtomic("imageAtomicCompSwap", scalar, prefix, scalar, scalar);
        } else {
            addImageAtomic("imageAtomicExchange", scalar, prefix, scalar);
        }
    }

    private static void addImageAtomic(String name, AvelShaderType returnType, List<AvelShaderType> prefix, AvelShaderType... data) {
        List<AvelShaderType> parameters = new ArrayList<>(prefix);
        parameters.addAll(List.of(data));
        add(name, returnType, ALL, parameters.toArray(new AvelShaderType[0]));
    }
}
