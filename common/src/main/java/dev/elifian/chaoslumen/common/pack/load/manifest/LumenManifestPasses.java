package dev.elifian.chaoslumen.common.pack.load.manifest;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat;
import dev.elifian.chaoslumen.common.pack.load.include.LumenStageSourceReader;
import dev.elifian.chaoslumen.common.pack.load.manifest.LumenManifestAsync.PassUse;
import dev.elifian.chaoslumen.common.pack.load.manifest.LumenManifestImages.Image;
import dev.elifian.chaoslumen.common.pack.load.program.LumenDimensionProgramAssembler;
import dev.elifian.chaoslumen.common.pack.program.LumenComputeChain;
import dev.elifian.chaoslumen.common.pack.program.LumenDimension;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramId;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramKind.Group;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramKind;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramSource;
import dev.elifian.chaoslumen.common.pack.program.LumenShaderStage;
import dev.elifian.chaoslumen.common.pack.properties.directive.LumenDirectiveParser;
import dev.elifian.chaoslumen.common.pack.properties.directive.LumenProgramDirectives.BoundResource;
import dev.elifian.chaoslumen.common.pack.properties.directive.LumenProgramDirectives;
import dev.elifian.chaoslumen.common.pack.properties.macro.LumenMacroTable;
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

final class LumenManifestPasses {
    private static final String SHADERS_FOLDER = "shaders/";
    private static final String FULLSCREEN_VERTEX = "shaders/lumen/fullscreen.vsh";
    private static final String COLOR_TARGET_PREFIX = "colortex";
    private static final Pattern PASS_NAME = Pattern.compile("[A-Za-z0-9_/-]+");
    private static final int MAX_TARGETS = 16;
    private static final Set<String> TARGET_KEYS = Set.of("format", "clear");
    private static final Set<String> PASS_KEYS = Set.of("name", "type", "shader", "when", "reads", "writes",
            "mipmaps", "blend", "dispatch", "async");
    private static final Set<String> DISPATCH_KEYS = Set.of("groups", "scale");
    private static final List<String> RESERVED_TARGET_PREFIXES = List.of("colortex", "shadowcolor", "shadowtex",
            "depthtex", "gaux", "gcolor", "gdepth", "gnormal", "lumen", "chaos", "gl_");
    private static final Set<String> RESERVED_TARGET_NAMES = Set.of("gtexture", "tex", "texture", "lightmap",
            "normals", "specular", "noisetex", "shadow", "watershadow", "composite", "texcoord");
    private static final String GEOMETRY_SEPARATOR = "/";
    private static final int VEC4_COMPONENTS = 4;
    private static final int GROUP_COMPONENTS = 3;
    private static final int SCALE_COMPONENTS = 2;

    private final LumenManifestObject root;
    private final LumenStageSourceReader stageReader;
    private final Set<String> shaderPaths;
    private final LumenMacroTable conditions;
    private final Map<String, Target> targets = new LinkedHashMap<>();
    private Map<String, Image> images = Map.of();
    private Map<String, Integer> buffers = Map.of();
    private Map<String, BoundResource> textures = Map.of();
    private final List<PassUse> passUses = new ArrayList<>();
    private final Map<PassUse, LumenManifestObject> asyncRequests = new LinkedHashMap<>();
    private final Map<LumenProgramId, LumenProgramSource> drawPrograms = new TreeMap<>(
            LumenDimensionProgramAssembler.PIPELINE_ORDER);
    private final Map<LumenProgramId, LumenComputeChain> computeChains = new TreeMap<>(
            LumenDimensionProgramAssembler.PIPELINE_ORDER);
    private final Map<Group, Integer> passCounts = new EnumMap<>(Group.class);
    private final Set<String> passNames = new HashSet<>();
    private final Map<LumenProgramId, PassFiles> passFiles = new HashMap<>();

    LumenManifestPasses(LumenManifestObject root, LumenStageSourceReader stageReader, List<String> shaderPaths,
            Map<String, String> optionMacros) {
        this.root = root;
        this.stageReader = stageReader;
        this.shaderPaths = new HashSet<>(shaderPaths);
        this.conditions = new LumenMacroTable(root.problems());
        optionMacros.forEach((name, value) -> this.conditions.define(name, value == null || value.isEmpty()
                ? "1" : value));
        this.conditions.location(LumenManifestLoading.MANIFEST_FILE);
        this.conditions.define("true", "1");
        this.conditions.define("false", "0");
    }

    Map<LumenProgramId, LumenProgramSource> drawPrograms() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(this.drawPrograms));
    }

    Map<LumenProgramId, LumenComputeChain> computeChains() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(this.computeChains));
    }

    FolderPrograms programsIn(String folder, LumenManifestObject section) throws IOException {
        Set<String> usedFiles = new HashSet<>();
        Map<LumenProgramId, LumenProgramSource> draws = new LinkedHashMap<>();
        for (Map.Entry<LumenProgramId, LumenProgramSource> program : this.drawPrograms.entrySet()) {
            draws.put(program.getKey(), inFolder(program.getValue(), folder, usedFiles));
        }
        Map<LumenProgramId, LumenComputeChain> computes = new LinkedHashMap<>();
        for (Map.Entry<LumenProgramId, LumenComputeChain> chain : this.computeChains.entrySet()) {
            LumenProgramSource program = inFolder(chain.getValue().stages().get(0), folder, usedFiles);
            computes.put(chain.getKey(), new LumenComputeChain(chain.getKey(), List.of(program)));
        }
        String folderPrefix = SHADERS_FOLDER + folder + "/";
        boolean hasFiles = false;
        for (String path : this.shaderPaths) {
            if (!path.startsWith(folderPrefix)) {
                continue;
            }
            hasFiles = true;
            if (isStageFile(path) && !usedFiles.contains(path) && !isRootPassFile(path)) {
                section.problem(folder, path + " is not the shader of any pass");
            }
        }
        if (!hasFiles) {
            section.problem(folder, "has no files in " + folderPrefix);
        }
        return new FolderPrograms(Collections.unmodifiableMap(draws), Collections.unmodifiableMap(computes));
    }

    private LumenProgramSource inFolder(LumenProgramSource program, String folder, Set<String> usedFiles)
            throws IOException {
        PassFiles files = this.passFiles.get(program.id());
        Map<LumenShaderStage, String> stages = new EnumMap<>(program.stages());
        boolean isReplaced = false;
        for (LumenShaderStage stage : files.paths().keySet()) {
            String path = SHADERS_FOLDER + folder + "/" + files.shader() + "." + stage.extension();
            if (this.shaderPaths.contains(path)) {
                usedFiles.add(path);
                stages.put(stage, this.stageReader.readCollectingConstants(path, stage, new HashMap<>()));
                isReplaced = true;
            }
        }
        if (!isReplaced) {
            return program;
        }
        LumenProgramDirectives directives = program.directives();
        if (stages.containsKey(LumenShaderStage.COMPUTE)) {
            directives = directives.withLocalSize(LumenDirectiveParser.parse(stages).localSize());
        }
        return new LumenProgramSource(new LumenDimension(folder), program.id(), program.name(),
                Collections.unmodifiableMap(stages), directives);
    }

    private static boolean isStageFile(String path) {
        for (LumenShaderStage stage : LumenShaderStage.values()) {
            if (path.endsWith("." + stage.extension())) {
                return true;
            }
        }
        return false;
    }

    private boolean isRootPassFile(String path) {
        for (PassFiles files : this.passFiles.values()) {
            if (files.paths().containsValue(path)) {
                return true;
            }
        }
        return false;
    }

    void read(Map<String, String> entries, Map<String, String> constants) throws IOException {
        readTargets(this.root.object("targets"), constants);
        this.images = LumenManifestImages.read(this.root.object("images"), this::isFreeName, entries);
        this.buffers = LumenManifestBuffers.read(this.root.object("buffers"), this::isFreeName, entries);
        this.textures = LumenManifestTextures.read(this.root.object("textures"), this::isFreeName,
                this.shaderPaths, entries);
        for (LumenManifestObject pass : this.root.objectList("passes")) {
            readPass(pass, entries);
        }
        markAsyncPasses();
    }

    private void markAsyncPasses() {
        Set<String> cleared = new HashSet<>();
        this.images.values().stream().filter(Image::shouldClear).forEach(image -> cleared.add(image.name()));
        for (Map.Entry<PassUse, LumenManifestObject> request : this.asyncRequests.entrySet()) {
            String blocker = LumenManifestAsync.blocker(this.passUses, cleared, request.getKey());
            if (blocker != null) {
                request.getValue().problem("async", blocker);
                continue;
            }
            LumenProgramId id = request.getKey().id();
            LumenProgramSource program = this.computeChains.get(id).stages().get(0);
            LumenProgramSource async = new LumenProgramSource(program.dimension(), id, program.name(),
                    program.stages(), program.directives().asAsync());
            this.computeChains.put(id, new LumenComputeChain(id, List.of(async)));
        }
    }

    private void readTargets(LumenManifestObject section, Map<String, String> constants) {
        for (String name : section.keys()) {
            if (!LumenManifestOptions.isName(name) || isReservedTargetName(name)) {
                section.problem(name, "is not a usable target name; built-in sampler names are taken");
                continue;
            }
            if (this.targets.size() == MAX_TARGETS) {
                section.problem(name, "is over the limit of " + MAX_TARGETS + " targets");
                return;
            }
            LumenManifestObject definition = section.object(name);
            definition.rejectKeysOtherThan(TARGET_KEYS);
            int index = this.targets.size();
            String prefix = COLOR_TARGET_PREFIX + index;
            String format = definition.string("format", ChaosGpuTextureFormat.RGBA8.name());
            ChaosGpuTextureFormat parsedFormat = LumenManifestTextures.format(format);
            if (parsedFormat == null) {
                definition.problem("format", format + " is not a texture format");
                parsedFormat = ChaosGpuTextureFormat.RGBA8;
            }
            constants.put(prefix + "Format", parsedFormat.name());
            readClear(definition, prefix, constants);
            this.targets.put(name, new Target(index, samplerType(parsedFormat)));
        }
    }

    private boolean isFreeName(String name) {
        return LumenManifestOptions.isName(name) && !isReservedTargetName(name) && !this.targets.containsKey(name)
                && !this.images.containsKey(name) && !this.buffers.containsKey(name)
                && !this.textures.containsKey(name);
    }

    private static boolean isReservedTargetName(String name) {
        if (RESERVED_TARGET_NAMES.contains(name)) {
            return true;
        }
        for (String prefix : RESERVED_TARGET_PREFIXES) {
            if (name.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    private static String samplerType(ChaosGpuTextureFormat format) {
        String name = format.name();
        if (name.endsWith("UI")) {
            return "usampler2D";
        }
        return name.endsWith("I") ? "isampler2D" : "sampler2D";
    }

    private static void readClear(LumenManifestObject definition, String prefix, Map<String, String> constants) {
        if (!definition.has("clear")) {
            return;
        }
        JsonElement clear = definition.get("clear");
        if (LumenManifestObject.isBoolean(clear)) {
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
            if (!LumenManifestObject.isNumber(element)) {
                return false;
            }
        }
        return true;
    }

    private void readPass(LumenManifestObject pass, Map<String, String> entries) throws IOException {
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
        LumenProgramKind kind = kindOf(type);
        if (kind == null) {
            pass.problem("type", type + " is not a pass type");
            return;
        }
        String condition = pass.string("when", null);
        if (condition != null && !this.conditions.evaluate(condition)) {
            return;
        }
        LumenProgramId id = nextId(pass, kind);
        if (id == null) {
            return;
        }
        Map<LumenShaderStage, String> stagePaths = stagePaths(pass, shader, kind);
        if (stagePaths == null) {
            return;
        }
        Map<LumenShaderStage, String> stages = new EnumMap<>(LumenShaderStage.class);
        Map<String, String> ignoredConstants = new HashMap<>();
        for (Map.Entry<LumenShaderStage, String> stage : stagePaths.entrySet()) {
            stages.put(stage.getKey(), this.stageReader.readCollectingConstants(stage.getValue(), stage.getKey(),
                    ignoredConstants));
        }
        boolean isCompute = stages.containsKey(LumenShaderStage.COMPUTE);
        this.passFiles.put(id, new PassFiles(shader, stagePaths));
        LumenProgramDirectives directives = directives(pass, id, name, isCompute, stages);
        LumenProgramSource program = new LumenProgramSource(LumenDimension.ROOT, id, name,
                Collections.unmodifiableMap(stages), directives);
        if (isCompute) {
            this.computeChains.put(id, new LumenComputeChain(id, List.of(program)));
        } else {
            this.drawPrograms.put(id, program);
        }
        readBlend(pass, name, entries);
    }

    private static LumenProgramKind kindOf(String type) {
        int separator = type.indexOf(GEOMETRY_SEPARATOR);
        if (separator < 0) {
            LumenProgramKind kind = LumenProgramKind.byFileName(type);
            boolean isStage = kind != null && (kind.group().isNumbered() || kind == LumenProgramKind.FINAL
                    || kind == LumenProgramKind.SHADOW);
            return isStage ? kind : null;
        }
        String stage = type.substring(0, separator);
        if (!stage.equals("gbuffers") && !stage.equals("shadow")) {
            return null;
        }
        return LumenProgramKind.byFileName(stage + "_" + type.substring(separator + 1));
    }

    private LumenProgramId nextId(LumenManifestObject pass, LumenProgramKind kind) {
        if (!kind.group().isNumbered()) {
            LumenProgramId id = LumenProgramId.of(kind);
            if (this.drawPrograms.containsKey(id) || this.computeChains.containsKey(id)) {
                pass.problem("type", "repeats " + kind.fileName().replace('_', '/') + "; one pass per type");
                return null;
            }
            return id;
        }
        int index = this.passCounts.merge(kind.group(), 1, Integer::sum) - 1;
        if (index > LumenProgramId.MAX_INDEX) {
            pass.problem("type", "has more than " + (LumenProgramId.MAX_INDEX + 1) + " passes");
            return null;
        }
        return new LumenProgramId(kind, index);
    }

    private Map<LumenShaderStage, String> stagePaths(LumenManifestObject pass, String shader,
            LumenProgramKind kind) {
        Map<LumenShaderStage, String> paths = new EnumMap<>(LumenShaderStage.class);
        for (LumenShaderStage stage : LumenShaderStage.values()) {
            String path = SHADERS_FOLDER + shader + "." + stage.extension();
            if (this.shaderPaths.contains(path)) {
                paths.put(stage, path);
            }
        }
        boolean isCompute = paths.containsKey(LumenShaderStage.COMPUTE);
        boolean hasFragment = paths.containsKey(LumenShaderStage.FRAGMENT);
        if (isCompute == hasFragment) {
            pass.problem("shader", isCompute ? "has both .csh and .fsh files; split them into two passes"
                    : "needs " + shader + ".fsh, or " + shader + ".csh for a compute pass");
            return null;
        }
        if (isCompute && (kind.isShadow() || kind.isGbuffers() || kind == LumenProgramKind.FINAL)) {
            pass.problem("shader", "is a compute shader; " + kind.fileName() + " passes draw geometry or the screen");
            return null;
        }
        if (!isCompute && kind.group().isComputeOnly()) {
            pass.problem("shader", "needs " + shader + ".csh; setup passes are compute only");
            return null;
        }
        if (hasFragment && !paths.containsKey(LumenShaderStage.VERTEX)) {
            if (!kind.group().isFullscreen()) {
                pass.problem("shader", "needs " + shader + ".vsh");
                return null;
            }
            paths.put(LumenShaderStage.VERTEX, FULLSCREEN_VERTEX);
        }
        return paths;
    }

    private LumenProgramDirectives directives(LumenManifestObject pass, LumenProgramId id, String passName,
            boolean isCompute, Map<LumenShaderStage, String> stages) {
        Map<String, BoundResource> bound = new LinkedHashMap<>();
        Map<String, Integer> storage = new LinkedHashMap<>();
        Set<String> readResources = new HashSet<>();
        Set<String> writtenResources = new HashSet<>();
        boolean readsTargets = false;
        for (String name : pass.strings("reads")) {
            Image image = this.images.get(name);
            BoundResource texture = this.textures.get(name);
            if (image != null) {
                bound.put(name, image.sampled());
                readResources.add(name);
                continue;
            }
            if (texture != null) {
                bound.put(name, texture);
                continue;
            }
            if (this.buffers.containsKey(name)) {
                storage.put(name, this.buffers.get(name));
                readResources.add(name);
                continue;
            }
            Target target = target(pass, "reads", name);
            if (target != null) {
                bound.put(name, new BoundResource(COLOR_TARGET_PREFIX + target.index(), target.samplerType(), null));
                readsTargets = true;
            }
        }
        List<Integer> mipmapped = new ArrayList<>();
        for (String name : pass.strings("mipmaps")) {
            Target target = target(pass, "mipmaps", name);
            if (target != null) {
                mipmapped.add(target.index());
            }
        }
        int[] mipmappedBuffers = mipmapped.isEmpty() ? null
                : mipmapped.stream().mapToInt(Integer::intValue).toArray();
        LumenProgramDirectives directives;
        if (isCompute) {
            readComputeWrites(pass, bound, storage, writtenResources);
            LumenProgramDirectives layout = LumenDirectiveParser.parse(stages);
            LumenManifestObject dispatch = pass.object("dispatch");
            dispatch.rejectKeysOtherThan(DISPATCH_KEYS);
            int[] groups = integers(dispatch, "groups", GROUP_COMPONENTS);
            float[] scale = groups == null ? scale(dispatch) : null;
            directives = new LumenProgramDirectives(null, groups, scale, layout.localSize(), mipmappedBuffers, bound,
                    storage, false);
        } else {
            int[] drawBuffers = drawBuffers(pass, id.kind(), storage, writtenResources);
            directives = new LumenProgramDirectives(drawBuffers, null, null, null, mipmappedBuffers, bound, storage,
                    false);
        }
        PassUse use = new PassUse(id, passName, isCompute, readsTargets, !storage.isEmpty(), readResources,
                writtenResources);
        this.passUses.add(use);
        readAsyncRequest(pass, use);
        return directives;
    }

    private void readAsyncRequest(LumenManifestObject pass, PassUse use) {
        if (!pass.has("async")) {
            return;
        }
        if (!LumenManifestObject.isBoolean(pass.get("async"))) {
            pass.problem("async", "must be true or false");
        } else if (pass.get("async").getAsBoolean()) {
            this.asyncRequests.put(use, pass);
        }
    }

    private void readComputeWrites(LumenManifestObject pass, Map<String, BoundResource> bound,
            Map<String, Integer> storage, Set<String> writtenResources) {
        for (String name : pass.strings("writes")) {
            Image image = this.images.get(name);
            if (writesBuffer(pass, name, storage, writtenResources)) {
                continue;
            }
            if (image == null) {
                pass.problem("writes", "names " + name + (this.targets.containsKey(name)
                        ? ", a target; compute passes write images and buffers"
                        : ", which is not an image or a buffer"));
            } else if (bound.containsKey(name)) {
                pass.problem("writes", "names " + name + ", which is also in reads; list it only in writes to "
                        + "read it with imageLoad");
            } else {
                bound.put(name, image.written());
                writtenResources.add(name);
            }
        }
    }

    private boolean writesBuffer(LumenManifestObject pass, String name, Map<String, Integer> storage,
            Set<String> writtenResources) {
        Integer buffer = this.buffers.get(name);
        if (buffer == null) {
            return false;
        }
        if (storage.containsKey(name)) {
            pass.problem("writes", "names " + name + ", which is also in reads; writing passes read it too");
        }
        storage.put(name, buffer);
        writtenResources.add(name);
        return true;
    }

    private int[] drawBuffers(LumenManifestObject pass, LumenProgramKind kind, Map<String, Integer> storage,
            Set<String> writtenResources) {
        List<String> writes = new ArrayList<>();
        for (String name : pass.strings("writes")) {
            if (!writesBuffer(pass, name, storage, writtenResources)) {
                writes.add(name);
            }
        }
        boolean writesScreenOrDepth = kind == LumenProgramKind.FINAL || kind.isShadow();
        if (writesScreenOrDepth) {
            if (!writes.isEmpty()) {
                pass.problem("writes", "lists " + String.join(", ", writes) + ", but "
                        + kind.group().name().toLowerCase(Locale.ROOT) + " passes write no targets, only buffers");
            }
            return null;
        }
        if (writes.isEmpty()) {
            pass.problem("writes", "must list at least one target");
            return null;
        }
        int[] drawBuffers = new int[writes.size()];
        for (int i = 0; i < drawBuffers.length; i++) {
            Target target = target(pass, "writes", writes.get(i));
            drawBuffers[i] = target == null ? 0 : target.index();
        }
        return drawBuffers;
    }

    private Target target(LumenManifestObject pass, String key, String name) {
        Target target = this.targets.get(name);
        if (target == null) {
            pass.problem(key, "names " + name + (this.images.containsKey(name)
                    ? ", an image; images are read by any pass and written by compute passes"
                    : this.textures.containsKey(name) ? ", a texture; textures are only read"
                    : this.buffers.containsKey(name) ? ", a buffer; list buffers in reads or writes"
                    : ", which is not a target"));
        }
        return target;
    }

    private static int[] integers(LumenManifestObject dispatch, String key, int count) {
        if (!dispatch.has(key)) {
            return null;
        }
        List<String> values = dispatch.literals(key);
        try {
            int[] parsed = new int[count];
            for (int i = 0; i < count; i++) {
                parsed[i] = i < values.size() ? Integer.parseInt(values.get(i)) : 1;
            }
            return parsed;
        } catch (NumberFormatException malformed) {
            dispatch.problem(key, "must list up to " + count + " whole numbers");
            return null;
        }
    }

    private static float[] scale(LumenManifestObject dispatch) {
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

    private void readBlend(LumenManifestObject pass, String name, Map<String, String> entries) {
        if (!pass.has("blend")) {
            return;
        }
        if (pass.isString("blend")) {
            entries.put("blend." + name, pass.string("blend", null));
            return;
        }
        LumenManifestObject blends = pass.object("blend");
        for (String targetName : blends.keys()) {
            Target target = target(pass, "blend", targetName);
            String blend = blends.string(targetName, null);
            if (target != null && blend != null) {
                entries.put("blend." + name + "." + COLOR_TARGET_PREFIX + target.index(), blend);
            }
        }
    }

    private record Target(int index, String samplerType) {
    }

    private record PassFiles(String shader, Map<LumenShaderStage, String> paths) {
    }

    record FolderPrograms(Map<LumenProgramId, LumenProgramSource> drawPrograms,
            Map<LumenProgramId, LumenComputeChain> computeChains) {
    }
}
