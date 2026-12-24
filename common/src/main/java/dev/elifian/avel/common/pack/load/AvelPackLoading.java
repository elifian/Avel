package dev.elifian.avel.common.pack.load;

import dev.elifian.avel.common.glsl.program.AvelDimension;
import dev.elifian.avel.common.glsl.program.AvelProgramId;
import dev.elifian.avel.common.glsl.program.AvelProgramSource;
import dev.elifian.avel.common.pack.AvelPack;
import dev.elifian.avel.common.pack.AvelPackContents;
import dev.elifian.avel.common.pack.AvelPackException;
import dev.elifian.avel.common.pack.load.include.AvelIncludeResolver;
import dev.elifian.avel.common.pack.load.include.AvelStageSourceReader;
import dev.elifian.avel.common.pack.load.preprocess.AvelEnvironmentMacros;
import dev.elifian.avel.common.pack.load.program.AvelDimensionFolder;
import dev.elifian.avel.common.pack.load.program.AvelDimensionFolderScanner;
import dev.elifian.avel.common.pack.load.program.AvelDimensionProgramAssembler;
import dev.elifian.avel.common.pack.load.program.AvelDimensionPrograms;
import dev.elifian.avel.common.pack.load.program.AvelProgramToggles;
import dev.elifian.avel.common.pack.load.reuse.AvelPackLoadReuse;
import dev.elifian.avel.common.pack.material.AvelMaterials;
import dev.elifian.avel.common.pack.material.AvelMaterialsParser;
import dev.elifian.avel.common.pack.option.AvelOptionSet.AvelOption;
import dev.elifian.avel.common.pack.program.AvelComputeChain;
import dev.elifian.avel.common.pack.properties.AvelPackConstants;
import dev.elifian.avel.common.pack.properties.AvelPackFeature;
import dev.elifian.avel.common.pack.properties.AvelPackFeatures;
import dev.elifian.avel.common.pack.properties.AvelPackProperties;
import dev.elifian.avel.common.pack.properties.AvelPropertyKeys;
import dev.elifian.avel.common.pack.properties.directive.AvelPassDirectives;
import dev.elifian.avel.common.pack.source.AvelPackSource;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

public final class AvelPackLoading {
    private static final String SHADERS_FOLDER = "shaders";
    private static final List<String> SHADER_SOURCE_EXTENSIONS = List.of(".vsh", ".tcs", ".tes", ".gsh", ".fsh", ".csh", ".glsl");
    private static final String GL_VERSION_MACRO = "MC_GL_VERSION";
    private static final int MAJOR_VERSION_DIVISOR = 100;
    private static final int MINOR_VERSION_DIVISOR = 10;

    private final AvelPackSource source;
    private final Map<String, String> environment;
    private final Set<AvelPackFeature> supportedFeatures;
    private final List<String> problems = new ArrayList<>();
    private final AvelPackLoadReuse reuse;

    AvelPackLoading(AvelPackSource source, Map<String, String> environment, Set<AvelPackFeature> supportedFeatures, AvelPackLoadReuse reuse) {
        this.source = source;
        this.environment = environment;
        this.supportedFeatures = supportedFeatures;
        this.reuse = reuse;
    }

    AvelPack load(Map<String, String> optionDefaults, Map<String, String> userValues, String requestedProfile) throws IOException, AvelPackException {
        List<String> shaderPaths = this.source.list(SHADERS_FOLDER);
        Map<String, AvelOption> options = this.reuse.options(this.source, shaderSourceFiles(shaderPaths));
        AvelPackPropertiesReader propertiesReader = AvelPackPropertiesReader.open(this.source, this.problems);
        AvelOptionSelection selection = AvelOptionSelection.select(options, propertiesReader.profiles(), requestedProfile, optionDefaults, userValues);
        Map<String, String> propertyMacros = selection.propertyMacros(this.environment);
        AvelPackProperties properties = propertiesReader.read(propertyMacros, selection.disabledPrograms());
        rejectIfGpuLacksRequiredFeatures(properties);
        List<String> diagnostics = new ArrayList<>();
        AvelPassDirectives passes = AvelPassDirectives.parse(properties, diagnostics);
        AvelIncludeResolver resolver = new AvelIncludeResolver(this.source, selection.options(), selection.values(), this.reuse);
        AvelPropertyKeys.check(properties, diagnostics);
        Map<String, String> sourceMacros = AvelEnvironmentMacros.withOptionalFeatures(this.environment, AvelPackFeatures.usableOptionalFeatures(properties, this.supportedFeatures));
        List<AvelDimensionPrograms> programsByDimension = assemblePrograms(shaderPaths, properties, resolver, sourceMacros);
        AvelMaterials materials = AvelMaterialsParser.parse(this.source, propertyMacros, this.problems);
        throwIfAnyProblem(this.source.name(), this.problems);
        Map<AvelDimension, Map<AvelProgramId, AvelComputeChain>> computeChains = computeChainsByDimension(programsByDimension);
        diagnostics.addAll(AvelPackFeatures.diagnose(properties));
        Map<AvelDimension, Map<AvelProgramId, AvelProgramSource>> drawPrograms = drawProgramsByDimension(programsByDimension);
        List<AvelDimension> dimensions = dimensionsOf(programsByDimension);
        return new AvelPack(this.source.name(), properties, mergePackConstants(programsByDimension), drawPrograms, selection.toOptionSet(), materials, dimensions, Collections.unmodifiableMap(computeChains), passes, List.copyOf(diagnostics), AvelPackContents.ofPrograms(dimensions, drawPrograms, computeChains), false, null, Map.of());
    }

    private void rejectIfGpuLacksRequiredFeatures(AvelPackProperties properties) throws AvelPackException {
        Set<AvelPackFeature> missingFeatures = AvelPackFeatures.missingRequiredFeatures(properties, this.supportedFeatures);
        if (missingFeatures.isEmpty()) return;
        List<String> featureNames = missingFeatures.stream().map(AvelPackFeature::name).toList();
        String message = "Shader pack " + this.source.name() + " requires " + String.join(", ", featureNames) + ", which this GPU (GL " + glVersionLabel() + ") does not support";
        throw new AvelPackException(message, List.of(message));
    }

    private String glVersionLabel() {
        String macroValue = this.environment.get(GL_VERSION_MACRO);
        try {
            int version = Integer.parseInt(macroValue);
            return version / MAJOR_VERSION_DIVISOR + "." + version % MAJOR_VERSION_DIVISOR / MINOR_VERSION_DIVISOR;
        } catch (NumberFormatException exception) {
            return macroValue;
        }
    }

    private static List<String> shaderSourceFiles(List<String> shaderPaths) {
        List<String> sourceFiles = new ArrayList<>();
        for (String path : shaderPaths) {
            if (isShaderSource(path)) sourceFiles.add(path);
        }
        return sourceFiles;
    }

    private static boolean isShaderSource(String path) {
        for (String extension : SHADER_SOURCE_EXTENSIONS) {
            if (path.endsWith(extension)) return true;
        }
        return false;
    }

    private List<AvelDimensionPrograms> assemblePrograms(List<String> shaderPaths, AvelPackProperties properties, AvelIncludeResolver resolver, Map<String, String> sourceMacros) throws IOException {
        AvelStageSourceReader stageReader = new AvelStageSourceReader(resolver, sourceMacros, this.problems);
        AvelDimensionProgramAssembler assembler = new AvelDimensionProgramAssembler(new AvelProgramToggles(properties), stageReader);
        List<AvelDimensionPrograms> programsByDimension = new ArrayList<>();
        for (AvelDimensionFolder folder : AvelDimensionFolderScanner.scan(shaderPaths, properties.dimensions().keySet())) {
            programsByDimension.add(assembler.assemble(folder));
        }
        return programsByDimension;
    }

    public static void throwIfAnyProblem(String packName, List<String> problems) throws AvelPackException {
        if (problems.isEmpty()) return;
        List<String> uniqueProblems = List.copyOf(new LinkedHashSet<>(problems));
        throw new AvelPackException("Shader pack " + packName + " has " + uniqueProblems.size() + " problem(s): " + uniqueProblems.get(0), uniqueProblems);
    }

    private static Map<AvelDimension, Map<AvelProgramId, AvelComputeChain>> computeChainsByDimension(List<AvelDimensionPrograms> programsByDimension) {
        Map<AvelDimension, Map<AvelProgramId, AvelComputeChain>> computeChains = new LinkedHashMap<>();
        for (AvelDimensionPrograms programs : programsByDimension) {
            computeChains.put(programs.dimension(), programs.computeChains());
        }
        return computeChains;
    }

    private static AvelPackConstants mergePackConstants(List<AvelDimensionPrograms> programsByDimension) {
        Map<String, String> constants = new TreeMap<>();
        List<AvelDimensionPrograms> lowestPriorityFirst = new ArrayList<>(programsByDimension);
        Collections.reverse(lowestPriorityFirst);
        for (AvelDimensionPrograms programs : lowestPriorityFirst) constants.putAll(programs.constants());
        return new AvelPackConstants(Collections.unmodifiableMap(constants));
    }

    private static Map<AvelDimension, Map<AvelProgramId, AvelProgramSource>> drawProgramsByDimension(List<AvelDimensionPrograms> programsByDimension) {
        Map<AvelDimension, Map<AvelProgramId, AvelProgramSource>> drawPrograms = new LinkedHashMap<>();
        for (AvelDimensionPrograms programs : programsByDimension) {
            drawPrograms.put(programs.dimension(), programs.drawPrograms());
        }
        return Collections.unmodifiableMap(drawPrograms);
    }

    private static List<AvelDimension> dimensionsOf(List<AvelDimensionPrograms> programsByDimension) {
        List<AvelDimension> dimensions = new ArrayList<>(programsByDimension.size());
        for (AvelDimensionPrograms programs : programsByDimension) dimensions.add(programs.dimension());
        return List.copyOf(dimensions);
    }
}
