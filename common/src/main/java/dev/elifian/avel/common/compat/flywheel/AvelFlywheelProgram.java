//#file-if MC >= 1.21.1 && MC < 26.3
package dev.elifian.avel.common.compat.flywheel;

import dev.elifian.avel.common.AvelShaderResources;
import dev.elifian.avel.common.glsl.layout.AvelVertexLayout;
import dev.elifian.avel.common.glsl.layout.AvelVertexLayouts;
import dev.elifian.chaoslib.common.engine.ChaosEngineConfig;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import dev.elifian.chaoslib.common.engine.gpu.gl.ChaosGlInterop;
import dev.engine_room.flywheel.backend.engine.embed.EnvironmentStorage;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL31;
import org.lwjgl.opengl.GL43;
import org.lwjgl.system.MemoryStack;

/**
 * One linked Flywheel instancing program seen from a shader pack: its vertex code becomes a mod-draw layout, and the uniforms,
 * samplers and blocks Flywheel sets on the original program are mirrored into the pack program at draw time.
 */
final class AvelFlywheelProgram {
    static final int FLYWHEEL_BLOCK_BINDINGS = 8;
    static final int MIRRORED_BLOCK_BASE = 24;
    static final int FLYWHEEL_STORAGE_BINDINGS = 8;
    private static final int MAX_TEXTURE_UNIT_MASK_BITS = Integer.SIZE;
    private static final int MAX_UNIFORM_COMPONENTS = 16;
    private static final String LAYOUT_PREFIX = "flywheel:";
    private static final String RENAMED_PREFIX = "avel_flw_";
    private static final String INIT_GLSL = "layout/flywheel_init.glsl";
    private static final String CULL_RANGE_UNIFORM = "avel_flwCullRange";
    private static final String BASE_DRAW_UNIFORM = "_flw_baseDraw";
    private static final String INDIRECT_INSTANCES = "_flw_instanceIndices";
    private static final String INSTANCED_INDEX = "_flw_baseInstance + gl_InstanceID";
    private static final String INDIRECT_INDEX = INDIRECT_INSTANCES + "[flw_baseInstance + gl_InstanceID]";
    private static final String CULL_DECLARATIONS = """
            #define AVEL_FLW_CULLABLE
            #define AVEL_FLW_INSTANCE_INDEX %s
            uniform float avel_flwCullRange;
            vec3 avel_flwInstanceOrigin(FlwInstance instance) {
                return %s;
            }
            """;
    private static final String FRAME_TICKS_UNIFORM = "avel_flwFrameTicks";
    // Instance shaders animate from Flywheel's render clock; reading it through variables lets flywheel_init.glsl run them once more at last frame's time.
    private static final Pattern FRAME_CLOCK_USE = Pattern.compile("(?<!\\bfloat\\s)\\b(flw_render(?:Ticks|Seconds))\\b");
    private static final String FRAME_CLOCK_DECLARATIONS = """
            float avel_flw_renderTicks;
            float avel_flw_renderSeconds;
            uniform float avel_flwFrameTicks;
            bool avel_flwPreviousPass;
            """;
    private static final String INDIRECT_PREVIOUS_MODEL = """
            #ifdef FLW_EMBEDDED
            layout(std430) restrict readonly buffer %s {
                vec4 avel_flwPreviousMatrices[];
            };
            mat4 avel_flwPreviousModel() {
                int index = int(_flw_drawCommands[flw_drawId + _flw_baseDraw].matrixIndex) * %d;
                return mat4(avel_flwPreviousMatrices[index], avel_flwPreviousMatrices[index + 1], avel_flwPreviousMatrices[index + 2], avel_flwPreviousMatrices[index + 3]);
            }
            #endif
            """.formatted(AvelFlywheelPreviousMatrices.STORAGE_BLOCK, EnvironmentStorage.MATRIX_SIZE_BYTES / 16);
    private static final String INSTANCED_PREVIOUS_MODEL = """
            #ifdef FLW_EMBEDDED
            uniform mat4 %1$s;
            mat4 avel_flwPreviousModel() {
                return %1$s;
            }
            #endif
            """.formatted(AvelFlywheelPreviousMatrices.MODEL_UNIFORM);
    private static final Pattern INSTANCE_UNPACK = Pattern.compile("\\bFlwInstance\\s+_flw_unpackInstance\\s*\\(");
    private static final Pattern INSTANCE_WORD = Pattern.compile("\\b_flw_instances\\s*\\[([^\\]]+)\\]");
    private static final Pattern INSTANCE_TEXEL = Pattern.compile("\\btexelFetch\\s*\\(\\s*_flw_instances\\s*,");
    private static final String PREVIOUS_INSTANCE_WORDS = """
            layout(std430) restrict readonly buffer %s {
                uint %s[];
            };
            uint avel_flwInstanceWord(uint index) {
                return avel_flwPreviousPass ? %2$s[index] : _flw_instances[index];
            }
            """.formatted(AvelFlywheelPreviousInstances.STORAGE_BLOCK, AvelFlywheelPreviousInstances.STORAGE_ARRAY);
    private static final String PREVIOUS_INSTANCE_TEXELS = """
            uniform usamplerBuffer %1$s;
            uvec4 avel_flwInstanceTexel(int index) {
                return avel_flwPreviousPass ? texelFetch(%1$s, index) : texelFetch(_flw_instances, index);
            }
            """.formatted(AvelFlywheelPreviousInstances.SAMPLER);
    private static final String LIGHTING_SCENE_OUTPUT = "flw_vertexLightingSceneId";
    private static final String LIGHTING_SCENES_DEFINE = "#define AVEL_FLW_LIGHTING_SCENES\n";
    private static final String MAIN_ENTRY = "_flw_main(";
    private static final Pattern EXCLUDED_CONTEXT = Pattern.compile("^\\s*#\\s*define\\s+_FLW_(?:CRUMBLING|OIT)\\b", Pattern.MULTILINE);
    private static final Pattern COMMENT = Pattern.compile("//[^\\n]*|/\\*.*?\\*/", Pattern.DOTALL);
    private static final Pattern INSTANCE_STRUCT = Pattern.compile("\\bstruct\\s+FlwInstance\\s*\\{([^}]*)\\}");
    private static final Pattern POSE_FIELD = Pattern.compile("\\bmat4\\s+pose\\s*;");
    private static final Pattern POSITION_FIELD = Pattern.compile("\\bvec3\\s+position\\s*;");
    private static final Pattern PIVOT_FIELD = Pattern.compile("\\bvec3\\s+pivot\\s*;");
    private static final Pattern LINE_CONTINUATION = Pattern.compile("\\\\\\r?\\n");
    private static final Pattern VERSION = Pattern.compile("^\\s*#\\s*version\\s+(\\d+)[^\\n]*$", Pattern.MULTILINE);
    private static final Pattern ATTRIBUTE = Pattern.compile("^\\s*in\\s+(\\w+)\\s+(\\w+)\\s*;\\s*$");
    private static final Pattern MACRO = Pattern.compile("^\\s*#\\s*define\\s+(\\w+)");
    private static final Pattern STRUCT = Pattern.compile("^\\s*struct\\s+(\\w+)");
    private static final Pattern FUNCTION = Pattern.compile("^\\s*(?:\\w+\\s+)+(\\w+)\\s*\\(");
    private static final Pattern VARIABLE = Pattern.compile("^\\s*(?:const\\s+)?(\\w+)\\s+(\\w+)\\s*[;=\\[]");
    private static final Pattern FLYWHEEL_NAME = Pattern.compile("^_?(?i:flw)");
    private static final Set<String> QUALIFIERS = Set.of("in", "out", "uniform", "buffer", "shared", "flat", "smooth", "noperspective", "centroid", "invariant", "layout", "precision", "attribute", "varying", "return");
    private static final FloatBuffer FLOATS = BufferUtils.createFloatBuffer(MAX_UNIFORM_COMPONENTS);
    private static final IntBuffer INTS = BufferUtils.createIntBuffer(MAX_UNIFORM_COMPONENTS);
    private static int mirroredStorageBase = -1;

    private final int glProgram;
    private final AvelVertexLayout layout;
    private final List<CopiedUniform> uniforms;
    private final List<Sampler> samplers;
    private final List<Block> blocks;
    private final List<Block> storageBlocks;
    private final int hostTextureUnits;
    private final Map<ChaosGpuPipeline, MirroredLocations> mirroredLocations = new WeakHashMap<>();

    private AvelFlywheelProgram(int glProgram, AvelVertexLayout layout, List<CopiedUniform> uniforms, List<Sampler> samplers, List<Block> blocks, List<Block> storageBlocks, int hostTextureUnits) {
        this.glProgram = glProgram;
        this.layout = layout;
        this.uniforms = uniforms;
        this.samplers = samplers;
        this.blocks = blocks;
        this.storageBlocks = storageBlocks;
        this.hostTextureUnits = hostTextureUnits;
    }

    /** Returns null when the program is not a plain Flywheel instancing or indirect program or uses something the mirror cannot carry. */
    static AvelFlywheelProgram analyze(int glProgram) {
        String source = vertexSource(glProgram);
        if (source == null || !source.contains(MAIN_ENTRY) || EXCLUDED_CONTEXT.matcher(source).find()) return null;
        String code = LINE_CONTINUATION.matcher(COMMENT.matcher(source).replaceAll(" ")).replaceAll(" ");
        Matcher version = VERSION.matcher(code);
        int glslVersion = version.find() ? Integer.parseInt(version.group(1)) : AvelVertexLayout.ANY_GLSL_VERSION;
        code = version.replaceAll("");
        List<String[]> attributes = new ArrayList<>();
        Set<String> renamed = new LinkedHashSet<>();
        StringBuilder body = new StringBuilder();
        int depth = 0;
        for (String line : code.split("\n")) {
            if (depth == 0) {
                Matcher attribute = ATTRIBUTE.matcher(line);
                if (attribute.matches()) {
                    attributes.add(new String[]{attribute.group(1), attribute.group(2)});
                    continue;
                }
                collectGlobalName(line, renamed);
            }
            body.append(line).append('\n');
            depth += braceBalance(line);
        }
        String vertexCode = renamed.isEmpty() ? body.toString() : renameAll(body.toString(), renamed);
        vertexCode = FRAME_CLOCK_USE.matcher(vertexCode).replaceAll("avel_$1");
        vertexCode = readPreviousInstances(vertexCode);
        List<String> locatedAttributes = new ArrayList<>();
        StringBuilder declarations = new StringBuilder();
        for (String[] attribute : attributes) {
            int location = GL20.glGetAttribLocation(glProgram, attribute[1]);
            String declaration = attribute[0] + " " + attribute[1];
            if (location < 0) {
                declarations.append(declaration).append(";\n");
                continue;
            }
            while (locatedAttributes.size() <= location) locatedAttributes.add("");
            locatedAttributes.set(location, declaration);
        }
        declarations.append(FRAME_CLOCK_DECLARATIONS);
        declarations.append(vertexCode).append('\n');
        boolean isIndirect = references(vertexCode, INDIRECT_INSTANCES);
        String instanceOrigin = instanceOrigin(vertexCode);
        if (instanceOrigin != null) {
            declarations.append(CULL_DECLARATIONS.formatted(isIndirect ? INDIRECT_INDEX : INSTANCED_INDEX, instanceOrigin));
        }
        if (references(vertexCode, LIGHTING_SCENE_OUTPUT)) declarations.append(LIGHTING_SCENES_DEFINE);
        declarations.append(isIndirect ? INDIRECT_PREVIOUS_MODEL : INSTANCED_PREVIOUS_MODEL);
        declarations.append(AvelShaderResources.load(INIT_GLSL));
        List<CopiedUniform> uniforms = new ArrayList<>();
        List<Sampler> samplers = new ArrayList<>();
        int hostTextureUnits = 0;
        int callerTextureUnits = 0;
        if (references(vertexCode, AvelFlywheelPreviousInstances.SAMPLER)) callerTextureUnits |= 1 << AvelFlywheelPreviousInstances.INSTANCED_UNIT;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer size = stack.mallocInt(1);
            IntBuffer type = stack.mallocInt(1);
            int uniformCount = GL20.glGetProgrami(glProgram, GL20.GL_ACTIVE_UNIFORMS);
            for (int index = 0; index < uniformCount; index++) {
                String name = arrayBase(GL20.glGetActiveUniform(glProgram, index, size, type));
                if (GL31.glGetActiveUniformsi(glProgram, index, GL31.GL_UNIFORM_BLOCK_INDEX) >= 0) continue;
                int location = GL20.glGetUniformLocation(glProgram, name);
                boolean isSampler = isSampler(type.get(0));
                int unit = isSampler ? GL20.glGetUniformi(glProgram, location) : 0;
                if (isSampler && unit >= MAX_TEXTURE_UNIT_MASK_BITS) return null;
                if (type.get(0) == GL20.GL_SAMPLER_2D) hostTextureUnits |= 1 << unit;
                if (!references(vertexCode, name)) continue;
                if (size.get(0) != 1) return null;
                if (isSampler) {
                    samplers.add(new Sampler(name, unit));
                    callerTextureUnits |= 1 << unit;
                } else if (componentCount(type.get(0)) > 0) {
                    uniforms.add(new CopiedUniform(name, type.get(0), location));
                } else {
                    return null;
                }
            }
        }
        List<Block> blocks = new ArrayList<>();
        int blockCount = GL20.glGetProgrami(glProgram, GL31.GL_ACTIVE_UNIFORM_BLOCKS);
        for (int index = 0; index < blockCount; index++) {
            int binding = GL31.glGetActiveUniformBlocki(glProgram, index, GL31.GL_UNIFORM_BLOCK_BINDING);
            if (binding >= FLYWHEEL_BLOCK_BINDINGS) return null;
            blocks.add(new Block(GL31.glGetActiveUniformBlockName(glProgram, index), binding));
        }
        List<Block> storageBlocks = isIndirect ? storageBlocks(glProgram) : List.of();
        if (storageBlocks == null) return null;
        String layoutName = LAYOUT_PREFIX + Integer.toHexString((String.join(",", locatedAttributes) + declarations).hashCode()) + Integer.toHexString(callerTextureUnits);
        AvelVertexLayout layout = AvelVertexLayouts.registerModDraw(layoutName, locatedAttributes, declarations.toString(), callerTextureUnits, glslVersion);
        return new AvelFlywheelProgram(glProgram, layout, List.copyOf(uniforms), List.copyOf(samplers), List.copyOf(blocks), storageBlocks, hostTextureUnits);
    }

    /** Lets the previous-frame pass of flywheel_init.glsl unpack instances from last frame's data instead of this frame's. */
    private static String readPreviousInstances(String vertexCode) {
        Matcher unpack = INSTANCE_UNPACK.matcher(vertexCode);
        if (!unpack.find()) return vertexCode;
        String declarations = vertexCode.substring(0, unpack.start());
        String unpacking = vertexCode.substring(unpack.start());
        Matcher words = INSTANCE_WORD.matcher(unpacking);
        if (words.find()) return declarations + PREVIOUS_INSTANCE_WORDS + words.replaceAll("avel_flwInstanceWord($1)");
        Matcher texels = INSTANCE_TEXEL.matcher(unpacking);
        if (texels.find()) return declarations + PREVIOUS_INSTANCE_TEXELS + texels.replaceAll("avel_flwInstanceTexel(");
        return vertexCode;
    }

    AvelVertexLayout layout() {
        return this.layout;
    }

    List<Block> blocks() {
        return this.blocks;
    }

    List<Block> storageBlocks() {
        return this.storageBlocks;
    }

    static int mirroredStorageBase() {
        if (mirroredStorageBase < 0) {
            mirroredStorageBase = GL11.glGetInteger(GL43.GL_MAX_SHADER_STORAGE_BUFFER_BINDINGS) - FLYWHEEL_STORAGE_BINDINGS;
        }
        return mirroredStorageBase;
    }

    static boolean canMirrorStorage() {
        return mirroredStorageBase() > FLYWHEEL_STORAGE_BINDINGS;
    }

    /** Binding of last frame's embedding matrices, just below the mirrored Flywheel storage. */
    static int previousMatricesBinding() {
        return mirroredStorageBase() - 1;
    }

    /** Binding of last frame's instance data, below the previous matrices. */
    static int previousInstancesBinding() {
        return mirroredStorageBase() - 2;
    }

    void setBaseDraw(ChaosGpuPipeline pipeline, int baseDraw) {
        int location = this.mirroredLocations.get(pipeline).baseDraw();
        if (location >= 0) GL30.glUniform1ui(location, baseDraw);
    }

    /** 2D texture units Flywheel's own program samples; it binds them from the shader texture slots of the same index. */
    int hostTextureUnits() {
        return this.hostTextureUnits;
    }

    void mirrorInto(ChaosGpuPipeline pipeline, float cullRange) {
        int target = ChaosGlInterop.id(pipeline);
        MirroredLocations mirrored = this.mirroredLocations.computeIfAbsent(pipeline, linked -> link(target));
        for (int i = 0; i < mirrored.uniforms().length; i++) {
            if (mirrored.uniforms()[i] >= 0) copy(this.uniforms.get(i), mirrored.uniforms()[i]);
        }
        if (mirrored.cullRange() >= 0) GL20.glUniform1f(mirrored.cullRange(), cullRange);
        if (mirrored.frameTicks() >= 0) GL20.glUniform1f(mirrored.frameTicks(), frameTicks());
        if (mirrored.previousModel() >= 0) AvelFlywheelPreviousMatrices.uploadInstanced(mirrored.previousModel());
    }

    /** Client ticks between the previous frame and this one: how far Flywheel's render clock moved. */
    private static float frameTicks() {
        return -ChaosEngineConfig.previousPartialTick(0.0f);
    }

    private MirroredLocations link(int target) {
        for (Sampler sampler : this.samplers) {
            int location = GL20.glGetUniformLocation(target, sampler.name());
            if (location >= 0) GL20.glUniform1i(location, sampler.unit());
        }
        for (Block block : this.blocks) {
            int index = GL31.glGetUniformBlockIndex(target, block.name());
            if (index != GL31.GL_INVALID_INDEX) {
                GL31.glUniformBlockBinding(target, index, MIRRORED_BLOCK_BASE + block.binding());
            }
        }
        for (Block block : this.storageBlocks) {
            int index = GL43.glGetProgramResourceIndex(target, GL43.GL_SHADER_STORAGE_BLOCK, block.name());
            if (index != GL31.GL_INVALID_INDEX) {
                GL43.glShaderStorageBlockBinding(target, index, mirroredStorageBase() + block.binding());
            }
        }
        int previousMatrices = GL43.glGetProgramResourceIndex(target, GL43.GL_SHADER_STORAGE_BLOCK, AvelFlywheelPreviousMatrices.STORAGE_BLOCK);
        if (previousMatrices != GL31.GL_INVALID_INDEX) GL43.glShaderStorageBlockBinding(target, previousMatrices, previousMatricesBinding());
        int previousInstances = GL43.glGetProgramResourceIndex(target, GL43.GL_SHADER_STORAGE_BLOCK, AvelFlywheelPreviousInstances.STORAGE_BLOCK);
        if (previousInstances != GL31.GL_INVALID_INDEX) GL43.glShaderStorageBlockBinding(target, previousInstances, previousInstancesBinding());
        int previousTexels = GL20.glGetUniformLocation(target, AvelFlywheelPreviousInstances.SAMPLER);
        if (previousTexels >= 0) GL20.glUniform1i(previousTexels, AvelFlywheelPreviousInstances.INSTANCED_UNIT);
        int[] locations = new int[this.uniforms.size()];
        for (int i = 0; i < locations.length; i++) {
            locations[i] = GL20.glGetUniformLocation(target, this.uniforms.get(i).name());
        }
        return new MirroredLocations(locations, GL20.glGetUniformLocation(target, CULL_RANGE_UNIFORM), GL20.glGetUniformLocation(target, BASE_DRAW_UNIFORM), GL20.glGetUniformLocation(target, FRAME_TICKS_UNIFORM), GL20.glGetUniformLocation(target, AvelFlywheelPreviousMatrices.MODEL_UNIFORM));
    }

    private void copy(CopiedUniform uniform, int target) {
        int components = componentCount(uniform.type());
        switch (uniform.type()) {
            case GL11.GL_FLOAT, GL20.GL_FLOAT_VEC2, GL20.GL_FLOAT_VEC3, GL20.GL_FLOAT_VEC4, GL20.GL_FLOAT_MAT2, GL20.GL_FLOAT_MAT3, GL20.GL_FLOAT_MAT4 -> {
                FLOATS.clear().limit(components);
                GL20.glGetUniformfv(this.glProgram, uniform.location(), FLOATS);
                uploadFloats(uniform.type(), target);
            }
            case GL30.GL_UNSIGNED_INT, GL30.GL_UNSIGNED_INT_VEC2, GL30.GL_UNSIGNED_INT_VEC3, GL30.GL_UNSIGNED_INT_VEC4 -> {
                INTS.clear().limit(components);
                GL30.glGetUniformuiv(this.glProgram, uniform.location(), INTS);
                uploadUnsigned(components, target);
            }
            default -> {
                INTS.clear().limit(components);
                GL20.glGetUniformiv(this.glProgram, uniform.location(), INTS);
                uploadInts(components, target);
            }
        }
    }

    private static void uploadFloats(int type, int target) {
        switch (type) {
            case GL11.GL_FLOAT -> GL20.glUniform1fv(target, FLOATS);
            case GL20.GL_FLOAT_VEC2 -> GL20.glUniform2fv(target, FLOATS);
            case GL20.GL_FLOAT_VEC3 -> GL20.glUniform3fv(target, FLOATS);
            case GL20.GL_FLOAT_VEC4 -> GL20.glUniform4fv(target, FLOATS);
            case GL20.GL_FLOAT_MAT2 -> GL20.glUniformMatrix2fv(target, false, FLOATS);
            case GL20.GL_FLOAT_MAT3 -> GL20.glUniformMatrix3fv(target, false, FLOATS);
            default -> GL20.glUniformMatrix4fv(target, false, FLOATS);
        }
    }

    private static void uploadUnsigned(int components, int target) {
        switch (components) {
            case 1 -> GL30.glUniform1uiv(target, INTS);
            case 2 -> GL30.glUniform2uiv(target, INTS);
            case 3 -> GL30.glUniform3uiv(target, INTS);
            default -> GL30.glUniform4uiv(target, INTS);
        }
    }

    private static void uploadInts(int components, int target) {
        switch (components) {
            case 1 -> GL20.glUniform1iv(target, INTS);
            case 2 -> GL20.glUniform2iv(target, INTS);
            case 3 -> GL20.glUniform3iv(target, INTS);
            default -> GL20.glUniform4iv(target, INTS);
        }
    }

    private static int componentCount(int type) {
        return switch (type) {
            case GL11.GL_FLOAT, GL11.GL_INT, GL20.GL_BOOL, GL30.GL_UNSIGNED_INT -> 1;
            case GL20.GL_FLOAT_VEC2, GL20.GL_INT_VEC2, GL20.GL_BOOL_VEC2, GL30.GL_UNSIGNED_INT_VEC2 -> 2;
            case GL20.GL_FLOAT_VEC3, GL20.GL_INT_VEC3, GL20.GL_BOOL_VEC3, GL30.GL_UNSIGNED_INT_VEC3 -> 3;
            case GL20.GL_FLOAT_VEC4, GL20.GL_INT_VEC4, GL20.GL_BOOL_VEC4, GL30.GL_UNSIGNED_INT_VEC4, GL20.GL_FLOAT_MAT2 -> 4;
            case GL20.GL_FLOAT_MAT3 -> 9;
            case GL20.GL_FLOAT_MAT4 -> 16;
            default -> 0;
        };
    }

    private static boolean isSampler(int type) {
        return switch (type) {
            case GL20.GL_SAMPLER_1D, GL20.GL_SAMPLER_2D, GL20.GL_SAMPLER_3D, GL20.GL_SAMPLER_CUBE, GL30.GL_SAMPLER_2D_ARRAY, GL31.GL_SAMPLER_BUFFER, GL30.GL_INT_SAMPLER_2D, GL30.GL_INT_SAMPLER_3D, GL31.GL_INT_SAMPLER_BUFFER, GL30.GL_UNSIGNED_INT_SAMPLER_2D, GL30.GL_UNSIGNED_INT_SAMPLER_3D, GL31.GL_UNSIGNED_INT_SAMPLER_BUFFER -> true;
            default -> false;
        };
    }

    private static List<Block> storageBlocks(int glProgram) {
        if (!canMirrorStorage()) return null;
        List<Block> blocks = new ArrayList<>();
        int blockCount = GL43.glGetProgramInterfacei(glProgram, GL43.GL_SHADER_STORAGE_BLOCK, GL43.GL_ACTIVE_RESOURCES);
        try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer property = stack.ints(GL43.GL_BUFFER_BINDING);
            IntBuffer binding = stack.mallocInt(1);
            for (int index = 0; index < blockCount; index++) {
                GL43.glGetProgramResourceiv(glProgram, GL43.GL_SHADER_STORAGE_BLOCK, index, property, null, binding);
                if (binding.get(0) >= FLYWHEEL_STORAGE_BINDINGS) return null;
                blocks.add(new Block(GL43.glGetProgramResourceName(glProgram, GL43.GL_SHADER_STORAGE_BLOCK, index), binding.get(0)));
            }
        }
        return List.copyOf(blocks);
    }

    private static String vertexSource(int glProgram) {
        int shaderCount = GL20.glGetProgrami(glProgram, GL20.GL_ATTACHED_SHADERS);
        if (shaderCount <= 0) return null;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer shaders = stack.mallocInt(shaderCount);
            GL20.glGetAttachedShaders(glProgram, null, shaders);
            for (int i = 0; i < shaders.limit(); i++) {
                int shader = shaders.get(i);
                if (GL20.glGetShaderi(shader, GL20.GL_SHADER_TYPE) == GL20.GL_VERTEX_SHADER) {
                    return GL20.glGetShaderSource(shader);
                }
            }
        }
        return null;
    }

    private static String instanceOrigin(String vertexCode) {
        Matcher struct = INSTANCE_STRUCT.matcher(vertexCode);
        if (!struct.find()) return null;
        String fields = struct.group(1);
        if (POSE_FIELD.matcher(fields).find()) return "instance.pose[3].xyz";
        if (POSITION_FIELD.matcher(fields).find() && PIVOT_FIELD.matcher(fields).find()) {
            return "instance.position + instance.pivot";
        }
        return null;
    }

    private static void collectGlobalName(String line, Set<String> renamed) {
        String name = globalName(line);
        if (name != null && !FLYWHEEL_NAME.matcher(name).find()) renamed.add(name);
    }

    private static String globalName(String line) {
        Matcher macro = MACRO.matcher(line);
        if (macro.find()) return macro.group(1);
        if (line.stripLeading().startsWith("#")) return null;
        Matcher struct = STRUCT.matcher(line);
        if (struct.find()) return struct.group(1);
        Matcher function = FUNCTION.matcher(line);
        if (function.find()) return function.group(1);
        Matcher variable = VARIABLE.matcher(line);
        return variable.find() && !QUALIFIERS.contains(variable.group(1)) ? variable.group(2) : null;
    }

    private static int braceBalance(String line) {
        int balance = 0;
        for (int i = 0; i < line.length(); i++) {
            char character = line.charAt(i);
            if (character == '{') balance++;
            else if (character == '}') balance--;
        }
        return balance;
    }

    private static String renameAll(String code, Set<String> names) {
        Pattern pattern = Pattern.compile(names.stream().map(Pattern::quote).collect(Collectors.joining("|", "\\b(?:", ")\\b")));
        return pattern.matcher(code).replaceAll(match -> RENAMED_PREFIX + match.group());
    }

    private static boolean references(String code, String name) {
        return Pattern.compile("\\b" + Pattern.quote(name) + "\\b").matcher(code).find();
    }

    private static String arrayBase(String name) {
        int subscript = name.indexOf('[');
        return subscript < 0 ? name : name.substring(0, subscript);
    }

    record Block(String name, int binding) {
    }

    private record Sampler(String name, int unit) {
    }

    private record MirroredLocations(int[] uniforms, int cullRange, int baseDraw, int frameTicks, int previousModel) {
    }

    private record CopiedUniform(String name, int type, int location) {
    }
}
