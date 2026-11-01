package dev.elifian.avel.common.pack.load.manifest;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.elifian.avel.common.pack.load.include.AvelStageSourceReader;
import dev.elifian.avel.common.pack.load.manifest.AvelManifestImages.Image;
import dev.elifian.avel.common.pack.load.program.AvelDimensionProgramAssembler;
import dev.elifian.avel.common.pack.program.AvelComputeChain;
import dev.elifian.avel.common.pack.program.AvelDimension;
import dev.elifian.avel.common.pack.program.AvelDistantHorizonsPrograms;
import dev.elifian.avel.common.pack.program.AvelProgramId;
import dev.elifian.avel.common.pack.program.AvelProgramKind.Group;
import dev.elifian.avel.common.pack.program.AvelProgramKind;
import dev.elifian.avel.common.pack.program.AvelProgramSource;
import dev.elifian.avel.common.pack.program.AvelShaderStage;
import dev.elifian.avel.common.pack.properties.directive.AvelDirectiveParser;
import dev.elifian.avel.common.pack.properties.directive.AvelProgramDirectives.BoundResource;
import dev.elifian.avel.common.pack.properties.directive.AvelProgramDirectives;
import dev.elifian.avel.common.pack.properties.macro.AvelMacroTable;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;
import java.util.stream.IntStream;

final class AvelManifestPasses {
    private static final String SHADERS_FOLDER = "shaders/";
    private static final String FULLSCREEN_VERTEX = "shaders/avel/fullscreen.vsh";
    private static final String COLOR_TARGET_PREFIX = "colortex";
    private static final Pattern PASS_NAME = Pattern.compile("[A-Za-z0-9_/-]+");
    private static final String SHADOW_TARGET_PREFIX = "shadowcolor";
    private static final int MAX_TARGETS = 16;
    private static final int MAX_SHADOW_TARGETS = 8;
    private static final Set<String> TARGET_KEYS = Set.of("format", "clear", "shadow", "scale", "size");
    private static final String SIZE_PREFIX = "size.buffer.";
    private static final String SCALE_PROBLEM = "must be two numbers or a list of { when, scale: [x, y] }";
    private static final Set<String> PASS_KEYS = Set.of("name", "type", "shader", "when", "reads", "writes", "mipmaps", "blend", "dispatch");
    private static final Set<String> DISPATCH_KEYS = Set.of("groups", "scale");
    private static final List<String> RESERVED_TARGET_PREFIXES = List.of("colortex", "shadowcolor", "shadowtex", "depthtex", "gaux", "gcolor", "gdepth", "gnormal", "avel", "chaos", "gl_");
    private static final Set<String> RESERVED_TARGET_NAMES = Set.of("gtexture", "tex", "texture", "lightmap", "normals", "specular", "noisetex", "shadow", "watershadow", "composite", "texcoord");
    private static final String GEOMETRY_SEPARATOR = "/";
    private static final int VEC4_COMPONENTS = 4;
    private static final int GROUP_COMPONENTS = 3;
    private static final int SCALE_COMPONENTS = 2;

    private final AvelManifestObject root;
    private final AvelStageSourceReader stageReader;
    private final Set<String> shaderPaths;
    private final AvelMacroTable conditions;
    private final Map<String, Target> targets = new LinkedHashMap<>();
    private Map<String, Image> images = Map.of();
    private Map<String, Integer> buffers = Map.of();
    private Map<String, BoundResource> textures = Map.of();
    private final Map<AvelProgramId, AvelProgramSource> drawPrograms = new TreeMap<>(AvelDimensionProgramAssembler.PIPELINE_ORDER);
    private final Map<AvelProgramId, AvelComputeChain> computeChains = new TreeMap<>(AvelDimensionProgramAssembler.PIPELINE_ORDER);
    private final Map<Group, Integer> passCounts = new EnumMap<>(Group.class);
    private final Set<String> passNames = new HashSet<>();
    private final Set<String> absentShaders = new HashSet<>();
    private final Map<AvelProgramId, PassFiles> passFiles = new HashMap<>();

    AvelManifestPasses(AvelManifestObject root, AvelStageSourceReader stageReader, List<String> shaderPaths, Map<String, String> optionMacros) {
        this.root = root;
        this.stageReader = stageReader;
        this.shaderPaths = new HashSet<>(shaderPaths);
        this.conditions = conditions(optionMacros, root.problems());
    }

    static AvelMacroTable conditions(Map<String, String> optionMacros, List<String> problems) {
        AvelMacroTable conditions = new AvelMacroTable(problems);
        optionMacros.forEach((name, value) -> conditions.define(name, value == null || value.isEmpty() ? "1" : value));
        conditions.location(AvelManifestLoading.MANIFEST_FILE);
        conditions.define("true", "1");
        conditions.define("false", "0");
        return conditions;
    }

    Map<AvelProgramId, AvelProgramSource> drawPrograms() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(this.drawPrograms));
    }

    Map<AvelProgramId, AvelComputeChain> computeChains() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(this.computeChains));
    }

    FolderPrograms programsIn(String folder, AvelManifestObject section) throws IOException {
        Set<String> usedFiles = new HashSet<>();
        Map<AvelProgramId, AvelProgramSource> draws = new LinkedHashMap<>();
        for (Map.Entry<AvelProgramId, AvelProgramSource> program : this.drawPrograms.entrySet()) {
            draws.put(program.getKey(), inFolder(program.getValue(), folder, usedFiles));
        }
        Map<AvelProgramId, AvelComputeChain> computes = new LinkedHashMap<>();
        for (Map.Entry<AvelProgramId, AvelComputeChain> chain : this.computeChains.entrySet()) {
            AvelProgramSource program = inFolder(chain.getValue().stages().get(0), folder, usedFiles);
            computes.put(chain.getKey(), new AvelComputeChain(chain.getKey(), List.of(program)));
        }
        String folderPrefix = SHADERS_FOLDER + folder + "/";
        boolean hasFiles = false;
        for (String path : this.shaderPaths) {
            if (!path.startsWith(folderPrefix)) continue;
            hasFiles = true;
            if (isStageFile(path) && !usedFiles.contains(path) && !isRootPassFile(path) && !isAbsentShader(path, folderPrefix)) {
                section.problem(folder, path + " is not the shader of any pass");
            }
        }
        if (!hasFiles) section.problem(folder, "has no files in " + folderPrefix);
        return new FolderPrograms(Collections.unmodifiableMap(draws), Collections.unmodifiableMap(computes));
    }

    private AvelProgramSource inFolder(AvelProgramSource program, String folder, Set<String> usedFiles) throws IOException {
        PassFiles files = this.passFiles.get(program.id());
        Map<AvelShaderStage, String> stages = new EnumMap<>(program.stages());
        boolean isReplaced = false;
        for (AvelShaderStage stage : files.paths().keySet()) {
            String path = SHADERS_FOLDER + folder + "/" + files.shader() + "." + stage.extension();
            if (this.shaderPaths.contains(path)) {
                usedFiles.add(path);
                stages.put(stage, this.stageReader.readCollectingConstants(path, stage, new HashMap<>()));
                isReplaced = true;
            }
        }
        if (!isReplaced) return program;
        AvelProgramDirectives directives = program.directives();
        if (files.drawBuffers() != null) {
            directives = directives.withDrawBuffers(files.drawnBy(stages.get(AvelShaderStage.FRAGMENT)));
        }
        if (stages.containsKey(AvelShaderStage.COMPUTE)) {
            directives = directives.withLocalSize(AvelDirectiveParser.parse(stages).localSize());
        }
        return new AvelProgramSource(new AvelDimension(folder), program.id(), program.name(), Collections.unmodifiableMap(stages), directives);
    }

    private static boolean isStageFile(String path) {
        for (AvelShaderStage stage : AvelShaderStage.values()) {
            if (path.endsWith("." + stage.extension())) return true;
        }
        return false;
    }

    private boolean isAbsentShader(String path, String folderPrefix) {
        String file = path.substring(folderPrefix.length());
        return this.absentShaders.contains(file.substring(0, file.lastIndexOf('.')));
    }

    private boolean isRootPassFile(String path) {
        for (PassFiles files : this.passFiles.values()) {
            if (files.paths().containsValue(path)) return true;
        }
        return false;
    }

    void read(Map<String, String> entries, Map<String, String> constants) throws IOException {
        readTargets(this.root.object("targets"), entries, constants);
        this.images = AvelManifestImages.read(this.root.object("images"), this::isFreeName, entries);
        this.buffers = AvelManifestBuffers.read(this.root.object("buffers"), this::isFreeName, entries);
        this.textures = AvelManifestTextures.read(this.root.object("textures"), this::isFreeName, this.shaderPaths, entries);
        for (AvelManifestObject pass : this.root.objectList("passes")) readPass(pass, entries);
    }

    private void readTargets(AvelManifestObject section, Map<String, String> entries, Map<String, String> constants) {
        for (String name : section.keys()) {
            if (!AvelManifestOptions.isName(name) || isReservedTargetName(name)) {
                section.problem(name, "is not a usable target name; built-in sampler names are taken");
                continue;
            }
            AvelManifestObject definition = section.object(name);
            definition.rejectKeysOtherThan(TARGET_KEYS);
            boolean isShadow = definition.bool("shadow", false);
            int index = (int) this.targets.values().stream().filter(target -> target.isShadow() == isShadow).count();
            int limit = isShadow ? MAX_SHADOW_TARGETS : MAX_TARGETS;
            if (index == limit) {
                section.problem(name, "is over the limit of " + limit + (isShadow ? " shadow targets" : " targets"));
                continue;
            }
            String prefix = (isShadow ? SHADOW_TARGET_PREFIX : COLOR_TARGET_PREFIX) + index;
            String format = definition.string("format", ChaosGpuTextureFormat.RGBA8.name());
            ChaosGpuTextureFormat parsedFormat = AvelManifestTextures.format(format);
            if (parsedFormat == null) {
                definition.problem("format", format + " is not a texture format");
                parsedFormat = ChaosGpuTextureFormat.RGBA8;
            }
            constants.put(prefix + "Format", parsedFormat.name());
            readClear(definition, prefix, constants);
            if (definition.has("scale") && definition.has("size")) {
                definition.problem("size", "and scale can't both be set");
            } else if (definition.has("scale")) {
                readScale(definition, isShadow, prefix, entries);
            } else if (definition.has("size")) {
                readSize(definition, isShadow, prefix, entries);
            }
            this.targets.put(name, new Target(prefix, index, isShadow, samplerType(parsedFormat)));
        }
    }

    private boolean isFreeName(String name) {
        return AvelManifestOptions.isName(name) && !isReservedTargetName(name) && !this.targets.containsKey(name) && !this.images.containsKey(name) && !this.buffers.containsKey(name) && !this.textures.containsKey(name);
    }

    private static boolean isReservedTargetName(String name) {
        if (RESERVED_TARGET_NAMES.contains(name)) return true;
        for (String prefix : RESERVED_TARGET_PREFIXES) {
            if (name.startsWith(prefix)) return true;
        }
        return false;
    }

    private static String samplerType(ChaosGpuTextureFormat format) {
        String name = format.name();
        if (name.endsWith("UI")) return "usampler2D";
        return name.endsWith("I") ? "isampler2D" : "sampler2D";
    }

    private void readScale(AvelManifestObject definition, boolean isShadow, String prefix, Map<String, String> entries) {
        if (isShadow) {
            definition.problem("scale", "doesn't apply to shadow targets, they have the size of the shadow map");
            return;
        }
        JsonArray scale = definition.get("scale").isJsonArray() ? definition.get("scale").getAsJsonArray() : new JsonArray();
        if (scale.size() == 2 && areNumbers(scale)) {
            entries.put(SIZE_PREFIX + prefix, sizeEntry(scale));
            return;
        }
        for (JsonElement element : scale) {
            JsonObject alternative = element.isJsonObject() ? element.getAsJsonObject() : null;
            JsonElement size = alternative == null ? null : alternative.get("scale");
            JsonElement when = alternative == null ? null : alternative.get("when");
            if (!isScaleAlternative(size, when)) {
                definition.problem("scale", SCALE_PROBLEM);
                return;
            }
            if (when == null || this.conditions.evaluate(when.getAsString())) {
                entries.put(SIZE_PREFIX + prefix, sizeEntry(size.getAsJsonArray()));
                return;
            }
        }
        if (scale.isEmpty()) definition.problem("scale", SCALE_PROBLEM);
    }

    private static boolean isScaleAlternative(JsonElement size, JsonElement when) {
        boolean isSize = size != null && size.isJsonArray() && size.getAsJsonArray().size() == 2 && areNumbers(size.getAsJsonArray());
        return isSize && (when == null || when.isJsonPrimitive() && when.getAsJsonPrimitive().isString());
    }

    private static void readSize(AvelManifestObject definition, boolean isShadow, String prefix, Map<String, String> entries) {
        if (isShadow) {
            definition.problem("size", "doesn't apply to shadow targets, they have the size of the shadow map");
            return;
        }
        JsonArray size = definition.get("size").isJsonArray() ? definition.get("size").getAsJsonArray() : new JsonArray();
        if (size.size() != 2 || !isPixelCount(size.get(0)) || !isPixelCount(size.get(1))) {
            definition.problem("size", "must be two whole numbers of pixels");
            return;
        }
        entries.put(SIZE_PREFIX + prefix, size.get(0).getAsInt() + " " + size.get(1).getAsInt());
    }

    private static boolean isPixelCount(JsonElement element) {
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) return false;
        double value = element.getAsDouble();
        return value >= 1.0 && value == Math.floor(value);
    }

    private static String sizeEntry(JsonArray scale) {
        return scale.get(0).getAsDouble() + " " + scale.get(1).getAsDouble();
    }

    private static void readClear(AvelManifestObject definition, String prefix, Map<String, String> constants) {
        if (!definition.has("clear")) return;
        JsonElement clear = definition.get("clear");
        if (AvelManifestObject.isBoolean(clear)) {
            constants.put(prefix + "Clear", clear.getAsString());
            return;
        }
        List<String> color = definition.literals("clear");
        if (color.size() != VEC4_COMPONENTS || !areNumbers(clear.getAsJsonArray())) {
            definition.problem("clear", "must be true, false or four numbers");
            return;
        }
        constants.put(prefix + "ClearColor", String.join(", ", color));
    }

    private static boolean areNumbers(JsonArray array) {
        for (JsonElement element : array) {
            if (!AvelManifestObject.isNumber(element)) return false;
        }
        return true;
    }

    private void readPass(AvelManifestObject pass, Map<String, String> entries) throws IOException {
        pass.rejectKeysOtherThan(PASS_KEYS);
        String shader = pass.string("shader", null);
        String type = pass.string("type", null);
        if (shader == null || type == null) {
            pass.problem(shader == null ? "shader" : "type", "is required");
            return;
        }
        String name = pass.string("name", shader);
        if (!PASS_NAME.matcher(name).matches()) {
            pass.problem("name", name + " may only use letters, digits, _, - and /");
            return;
        }
        if (!this.passNames.add(name)) {
            pass.problem("name", name + " is used by another pass");
            return;
        }
        String lodProgram = AvelDistantHorizonsPrograms.PASS_TYPES.get(type);
        AvelProgramId lodId = lodProgram == null ? null : AvelProgramId.addon(lodProgram);
        if (lodProgram != null && lodId == null) {
            this.absentShaders.add(shader);
            return;
        }
        AvelProgramKind kind = lodId != null ? lodId.kind() : kindOf(type);
        if (kind == null) {
            pass.problem("type", type + " is not a pass type");
            return;
        }
        String condition = pass.string("when", null);
        if (condition != null && !this.conditions.evaluate(condition)) return;
        AvelProgramId id = lodId != null ? onlyPassOf(pass, type, lodId) : nextId(pass, type, kind);
        if (id == null) return;
        Map<AvelShaderStage, String> stagePaths = stagePaths(pass, shader, kind);
        if (stagePaths == null) return;
        Map<AvelShaderStage, String> stages = new EnumMap<>(AvelShaderStage.class);
        Map<String, String> ignoredConstants = new HashMap<>();
        for (Map.Entry<AvelShaderStage, String> stage : stagePaths.entrySet()) {
            stages.put(stage.getKey(), this.stageReader.readCollectingConstants(stage.getValue(), stage.getKey(), ignoredConstants));
        }
        boolean isCompute = stages.containsKey(AvelShaderStage.COMPUTE);
        AvelProgramDirectives directives = directives(pass, id, isCompute, stages);
        List<String> drawTargets = new ArrayList<>();
        for (String written : pass.strings("writes")) {
            if (!this.buffers.containsKey(written)) drawTargets.add(written);
        }
        PassFiles files = new PassFiles(shader, stagePaths, drawTargets, directives.drawBuffers());
        this.passFiles.put(id, files);
        if (files.drawBuffers() != null) {
            directives = directives.withDrawBuffers(files.drawnBy(stages.get(AvelShaderStage.FRAGMENT)));
        }
        AvelProgramSource program = new AvelProgramSource(AvelDimension.ROOT, id, name, Collections.unmodifiableMap(stages), directives);
        if (isCompute) this.computeChains.put(id, new AvelComputeChain(id, List.of(program)));
        else this.drawPrograms.put(id, program);
        readBlend(pass, name, entries);
    }

    private static AvelProgramKind kindOf(String type) {
        int separator = type.indexOf(GEOMETRY_SEPARATOR);
        if (separator < 0) {
            AvelProgramKind kind = AvelProgramKind.byFileName(type);
            boolean isStage = kind != null && (kind.group().isNumbered() || kind == AvelProgramKind.FINAL || kind == AvelProgramKind.SHADOW);
            return isStage ? kind : null;
        }
        String stage = type.substring(0, separator);
        if (!stage.equals("gbuffers") && !stage.equals("shadow")) return null;
        return AvelProgramKind.byFileName(stage + "_" + type.substring(separator + 1));
    }

    private AvelProgramId nextId(AvelManifestObject pass, String type, AvelProgramKind kind) {
        if (!kind.group().isNumbered()) return onlyPassOf(pass, type, AvelProgramId.of(kind));
        int index = this.passCounts.merge(kind.group(), 1, Integer::sum) - 1;
        if (index > AvelProgramId.MAX_INDEX) {
            pass.problem("type", "has more than " + (AvelProgramId.MAX_INDEX + 1) + " passes");
            return null;
        }
        return new AvelProgramId(kind, index);
    }

    private AvelProgramId onlyPassOf(AvelManifestObject pass, String type, AvelProgramId id) {
        if (this.drawPrograms.containsKey(id) || this.computeChains.containsKey(id)) {
            pass.problem("type", "repeats " + type + "; one pass per type");
            return null;
        }
        return id;
    }

    private Map<AvelShaderStage, String> stagePaths(AvelManifestObject pass, String shader, AvelProgramKind kind) {
        Map<AvelShaderStage, String> paths = new EnumMap<>(AvelShaderStage.class);
        for (AvelShaderStage stage : AvelShaderStage.values()) {
            String path = SHADERS_FOLDER + shader + "." + stage.extension();
            if (this.shaderPaths.contains(path)) paths.put(stage, path);
        }
        boolean isCompute = paths.containsKey(AvelShaderStage.COMPUTE);
        boolean hasFragment = paths.containsKey(AvelShaderStage.FRAGMENT);
        if (isCompute == hasFragment) {
            pass.problem("shader", isCompute ? "has both .csh and .fsh files; split them into two passes" : "needs " + shader + ".fsh, or " + shader + ".csh for a compute pass");
            return null;
        }
        if (isCompute && (kind.isShadow() || kind.isGbuffers() || kind == AvelProgramKind.FINAL)) {
            pass.problem("shader", "is a compute shader; " + kind.fileName() + " passes draw geometry or the screen");
            return null;
        }
        if (!isCompute && kind.group().isComputeOnly()) {
            pass.problem("shader", "needs " + shader + ".csh; setup passes are compute only");
            return null;
        }
        if (hasFragment && !paths.containsKey(AvelShaderStage.VERTEX)) {
            if (!kind.group().isFullscreen()) {
                pass.problem("shader", "needs " + shader + ".vsh");
                return null;
            }
            paths.put(AvelShaderStage.VERTEX, FULLSCREEN_VERTEX);
        }
        return paths;
    }

    private AvelProgramDirectives directives(AvelManifestObject pass, AvelProgramId id, boolean isCompute, Map<AvelShaderStage, String> stages) {
        Map<String, BoundResource> bound = new LinkedHashMap<>();
        Map<String, Integer> storage = new LinkedHashMap<>();
        Set<String> writtenResources = new HashSet<>();
        for (String name : pass.strings("reads")) {
            Image image = this.images.get(name);
            BoundResource texture = this.textures.get(name);
            if (image != null) {
                bound.put(name, image.sampled());
                continue;
            }
            if (texture != null) {
                bound.put(name, texture);
                continue;
            }
            if (this.buffers.containsKey(name)) {
                storage.put(name, this.buffers.get(name));
                continue;
            }
            Target target = target(pass, "reads", name);
            if (target != null) bound.put(name, new BoundResource(target.buffer(), target.samplerType(), null));
        }
        List<Integer> mipmapped = new ArrayList<>();
        for (String name : pass.strings("mipmaps")) {
            Target target = target(pass, "mipmaps", name);
            if (target != null && target.isShadow()) {
                pass.problem("mipmaps", "names " + name + ", a shadow target; mipmaps are built for screen targets");
            } else if (target != null) {
                mipmapped.add(target.index());
            }
        }
        int[] mipmappedBuffers = mipmapped.isEmpty() ? null : mipmapped.stream().mapToInt(Integer::intValue).toArray();
        AvelProgramDirectives directives;
        if (isCompute) {
            readComputeWrites(pass, bound, storage, writtenResources);
            AvelProgramDirectives layout = AvelDirectiveParser.parse(stages);
            AvelManifestObject dispatch = pass.object("dispatch");
            dispatch.rejectKeysOtherThan(DISPATCH_KEYS);
            int[] groups = integers(dispatch, "groups", GROUP_COMPONENTS);
            float[] scale = groups == null ? scale(dispatch) : null;
            directives = new AvelProgramDirectives(null, groups, scale, layout.localSize(), mipmappedBuffers, bound, storage);
        } else {
            int[] drawBuffers = drawBuffers(pass, id.kind(), storage, writtenResources);
            directives = new AvelProgramDirectives(drawBuffers, null, null, null, mipmappedBuffers, bound, storage);
        }
        return directives;
    }

    private void readComputeWrites(AvelManifestObject pass, Map<String, BoundResource> bound, Map<String, Integer> storage, Set<String> writtenResources) {
        for (String name : pass.strings("writes")) {
            Image image = this.images.get(name);
            if (writesBuffer(pass, name, storage, writtenResources)) continue;
            if (image == null) {
                pass.problem("writes", "names " + name + (this.targets.containsKey(name) ? ", a target; compute passes write images and buffers" : ", which is not an image or a buffer"));
            } else if (bound.containsKey(name)) {
                pass.problem("writes", "names " + name + ", which is also in reads; list it only in writes to read it with imageLoad");
            } else {
                bound.put(name, image.written());
                writtenResources.add(name);
            }
        }
    }

    private boolean writesBuffer(AvelManifestObject pass, String name, Map<String, Integer> storage, Set<String> writtenResources) {
        Integer buffer = this.buffers.get(name);
        if (buffer == null) return false;
        if (storage.containsKey(name)) {
            pass.problem("writes", "names " + name + ", which is also in reads; writing passes read it too");
        }
        storage.put(name, buffer);
        writtenResources.add(name);
        return true;
    }

    private int[] drawBuffers(AvelManifestObject pass, AvelProgramKind kind, Map<String, Integer> storage, Set<String> writtenResources) {
        List<String> writes = new ArrayList<>();
        for (String name : pass.strings("writes")) {
            if (!writesBuffer(pass, name, storage, writtenResources)) writes.add(name);
        }
        if (kind == AvelProgramKind.FINAL) {
            if (!writes.isEmpty()) {
                pass.problem("writes", "lists " + String.join(", ", writes) + ", but final passes write no targets, only buffers");
            }
            return null;
        }
        boolean writesShadowTargets = kind.isShadow() || kind == AvelProgramKind.SHADOWCOMP;
        if (writes.isEmpty()) {
            if (!kind.isShadow()) {
                pass.problem("writes", "must list at least one " + (writesShadowTargets ? "shadow target" : "target"));
            }
            return null;
        }
        int[] drawBuffers = new int[writes.size()];
        for (int i = 0; i < drawBuffers.length; i++) {
            Target target = target(pass, "writes", writes.get(i));
            if (target != null && target.isShadow() != writesShadowTargets) {
                String group = kind.group().name().toLowerCase(Locale.ROOT);
                pass.problem("writes", "names " + writes.get(i) + (target.isShadow() ? ", a shadow target; only shadow and shadowcomp passes write those" : ", a screen target; " + group + " passes write shadow targets"));
            }
            drawBuffers[i] = target == null ? 0 : target.index();
        }
        return drawBuffers;
    }

    private Target target(AvelManifestObject pass, String key, String name) {
        Target target = this.targets.get(name);
        if (target == null) {
            pass.problem(key, "names " + name + (this.images.containsKey(name) ? ", an image; images are read by any pass and written by compute passes" : this.textures.containsKey(name) ? ", a texture; textures are only read" : this.buffers.containsKey(name) ? ", a buffer; list buffers in reads or writes" : ", which is not a target"));
        }
        return target;
    }

    private static int[] integers(AvelManifestObject dispatch, String key, int count) {
        if (!dispatch.has(key)) return null;
        List<String> values = dispatch.literals(key);
        try {
            int[] parsed = new int[count];
            for (int i = 0; i < count; i++) parsed[i] = i < values.size() ? Integer.parseInt(values.get(i)) : 1;
            return parsed;
        } catch (NumberFormatException malformed) {
            dispatch.problem(key, "must list up to " + count + " whole numbers");
            return null;
        }
    }

    private static float[] scale(AvelManifestObject dispatch) {
        List<String> values = dispatch.literals("scale");
        try {
            float[] parsed = { 1.0f, 1.0f };
            for (int i = 0; i < Math.min(values.size(), SCALE_COMPONENTS); i++) {
                parsed[i] = Float.parseFloat(values.get(i));
            }
            return parsed;
        } catch (NumberFormatException malformed) {
            dispatch.problem("scale", "must list two numbers");
            return null;
        }
    }

    private void readBlend(AvelManifestObject pass, String name, Map<String, String> entries) {
        if (!pass.has("blend")) return;
        if (pass.isString("blend")) {
            entries.put("blend." + name, pass.string("blend", null));
            return;
        }
        AvelManifestObject blends = pass.object("blend");
        for (String targetName : blends.keys()) {
            Target target = target(pass, "blend", targetName);
            String blend = blends.string(targetName, null);
            if (target != null && blend != null) entries.put("blend." + name + "." + target.buffer(), blend);
        }
    }

    private record Target(String buffer, int index, boolean isShadow, String samplerType) {
    }

    private record PassFiles(String shader, Map<AvelShaderStage, String> paths, List<String> drawTargets, int[] drawBuffers) {
        int[] drawnBy(String fragment) {
            if (fragment == null || !fragment.contains(AvelProgramDirectives.UNWRITTEN_MARKER)) return this.drawBuffers;
            return IntStream.range(0, this.drawBuffers.length)
                    .filter(i -> !fragment.contains(AvelProgramDirectives.UNWRITTEN_MARKER + this.drawTargets.get(i) + " */"))
                    .map(i -> this.drawBuffers[i])
                    .toArray();
        }
    }

    record FolderPrograms(Map<AvelProgramId, AvelProgramSource> drawPrograms, Map<AvelProgramId, AvelComputeChain> computeChains) {
    }
}
