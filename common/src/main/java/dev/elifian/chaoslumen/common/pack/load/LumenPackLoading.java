package dev.elifian.chaoslumen.common.pack.load;

import dev.elifian.chaoslumen.common.pack.LumenPack;
import dev.elifian.chaoslumen.common.pack.LumenPackException;
import dev.elifian.chaoslumen.common.pack.load.include.LumenIncludeResolver;
import dev.elifian.chaoslumen.common.pack.load.include.LumenStageSourceReader;
import dev.elifian.chaoslumen.common.pack.load.preprocess.LumenEnvironmentMacros;
import dev.elifian.chaoslumen.common.pack.load.program.LumenDimensionFolder;
import dev.elifian.chaoslumen.common.pack.load.program.LumenDimensionFolderScanner;
import dev.elifian.chaoslumen.common.pack.load.program.LumenDimensionProgramAssembler;
import dev.elifian.chaoslumen.common.pack.load.program.LumenDimensionPrograms;
import dev.elifian.chaoslumen.common.pack.load.program.LumenProgramToggles;
import dev.elifian.chaoslumen.common.pack.material.LumenMaterials;
import dev.elifian.chaoslumen.common.pack.material.LumenMaterialsParser;
import dev.elifian.chaoslumen.common.pack.option.LumenOptionScanner;
import dev.elifian.chaoslumen.common.pack.option.LumenOptionSet.LumenOption;
import dev.elifian.chaoslumen.common.pack.program.LumenComputeChain;
import dev.elifian.chaoslumen.common.pack.program.LumenDimension;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramId;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramSource;
import dev.elifian.chaoslumen.common.pack.properties.LumenPackConstants;
import dev.elifian.chaoslumen.common.pack.properties.LumenPackFeature;
import dev.elifian.chaoslumen.common.pack.properties.LumenPackFeatures;
import dev.elifian.chaoslumen.common.pack.properties.LumenPackProperties;
import dev.elifian.chaoslumen.common.pack.properties.LumenPropertyKeys;
import dev.elifian.chaoslumen.common.pack.properties.directive.LumenPassDirectives;
import dev.elifian.chaoslumen.common.pack.source.LumenPackSource;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

public final class LumenPackLoading {
    private static final String SHADERS_FOLDER = "shaders";
    private static final List<String> SHADER_SOURCE_EXTENSIONS =
            List.of(".vsh", ".tcs", ".tes", ".gsh", ".fsh", ".csh", ".glsl");
    private static final String GL_VERSION_MACRO = "MC_GL_VERSION";
    private static final int MAJOR_VERSION_DIVISOR = 100;
    private static final int MINOR_VERSION_DIVISOR = 10;

    private final LumenPackSource source;
    private final Map<String, String> environment;
    private final Set<LumenPackFeature> supportedFeatures;
    private final List<String> problems = new ArrayList<>();

    LumenPackLoading(LumenPackSource source, Map<String, String> environment,
            Set<LumenPackFeature> supportedFeatures) {
        this.source = source;
        this.environment = environment;
        this.supportedFeatures = supportedFeatures;
    }

    LumenPack load(Map<String, String> optionDefaults, Map<String, String> userValues, String requestedProfile)
            throws IOException, LumenPackException {
        List<String> shaderPaths = this.source.list(SHADERS_FOLDER);
        Map<String, LumenOption> options = LumenOptionScanner.scan(this.source, shaderSourceFiles(shaderPaths));
        LumenPackPropertiesReader propertiesReader = LumenPackPropertiesReader.open(this.source, this.problems);
        LumenOptionSelection selection = LumenOptionSelection.select(options, propertiesReader.profiles(),
                requestedProfile, optionDefaults, userValues);
        Map<String, String> propertyMacros = selection.propertyMacros(this.environment);
        LumenPackProperties properties = propertiesReader.read(propertyMacros, selection.disabledPrograms());
        rejectIfGpuLacksRequiredFeatures(properties);
        List<String> diagnostics = new ArrayList<>();
        LumenPassDirectives passes = LumenPassDirectives.parse(properties, diagnostics);
        LumenIncludeResolver resolver = new LumenIncludeResolver(this.source, selection.options(), selection.values());
        LumenPropertyKeys.check(properties, diagnostics);
        Map<String, String> sourceMacros = LumenEnvironmentMacros.withOptionalFeatures(this.environment,
                LumenPackFeatures.usableOptionalFeatures(properties, this.supportedFeatures));
        List<LumenDimensionPrograms> programsByDimension = assemblePrograms(shaderPaths, properties, resolver,
                sourceMacros);
        LumenMaterials materials = LumenMaterialsParser.parse(this.source, propertyMacros, this.problems);
        throwIfAnyProblem(this.source.name(), this.problems);
        Map<LumenDimension, Map<LumenProgramId, LumenComputeChain>> computeChains = computeChainsByDimension(
                programsByDimension);
        diagnostics.addAll(LumenPackFeatures.diagnose(properties));
        return new LumenPack(this.source.name(), properties, mergePackConstants(programsByDimension),
                drawProgramsByDimension(programsByDimension), selection.toOptionSet(), materials,
                dimensionsOf(programsByDimension), Collections.unmodifiableMap(computeChains), passes,
                List.copyOf(diagnostics), false, null);
    }

    private void rejectIfGpuLacksRequiredFeatures(LumenPackProperties properties) throws LumenPackException {
        Set<LumenPackFeature> missingFeatures = LumenPackFeatures.missingRequiredFeatures(properties,
                this.supportedFeatures);
        if (missingFeatures.isEmpty()) {
            return;
        }
        List<String> featureNames = missingFeatures.stream().map(LumenPackFeature::name).toList();
        String message = "Shader pack " + this.source.name() + " requires " + String.join(", ", featureNames)
                + ", which this GPU (GL " + glVersionLabel() + ") does not support";
        throw new LumenPackException(message, List.of(message));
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
            if (isShaderSource(path)) {
                sourceFiles.add(path);
            }
        }
        return sourceFiles;
    }

    private static boolean isShaderSource(String path) {
        for (String extension : SHADER_SOURCE_EXTENSIONS) {
            if (path.endsWith(extension)) {
                return true;
            }
        }
        return false;
    }

    private List<LumenDimensionPrograms> assemblePrograms(List<String> shaderPaths, LumenPackProperties properties,
            LumenIncludeResolver resolver, Map<String, String> sourceMacros) throws IOException {
        LumenStageSourceReader stageReader = new LumenStageSourceReader(resolver, sourceMacros, this.problems);
        LumenDimensionProgramAssembler assembler = new LumenDimensionProgramAssembler(
                new LumenProgramToggles(properties), stageReader);
        List<LumenDimensionPrograms> programsByDimension = new ArrayList<>();
        for (LumenDimensionFolder folder : LumenDimensionFolderScanner.scan(shaderPaths)) {
            programsByDimension.add(assembler.assemble(folder));
        }
        return programsByDimension;
    }

    public static void throwIfAnyProblem(String packName, List<String> problems) throws LumenPackException {
        if (problems.isEmpty()) {
            return;
        }
        List<String> uniqueProblems = List.copyOf(new LinkedHashSet<>(problems));
        throw new LumenPackException("Shader pack " + packName + " has " + uniqueProblems.size()
                + " problem(s): " + uniqueProblems.get(0), uniqueProblems);
    }

    private static Map<LumenDimension, Map<LumenProgramId, LumenComputeChain>> computeChainsByDimension(
            List<LumenDimensionPrograms> programsByDimension) {
        Map<LumenDimension, Map<LumenProgramId, LumenComputeChain>> computeChains = new LinkedHashMap<>();
        for (LumenDimensionPrograms programs : programsByDimension) {
            computeChains.put(programs.dimension(), programs.computeChains());
        }
        return computeChains;
    }

    private static LumenPackConstants mergePackConstants(List<LumenDimensionPrograms> programsByDimension) {
        Map<String, String> constants = new TreeMap<>();
        List<LumenDimensionPrograms> lowestPriorityFirst = new ArrayList<>(programsByDimension);
        Collections.reverse(lowestPriorityFirst);
        for (LumenDimensionPrograms programs : lowestPriorityFirst) {
            constants.putAll(programs.constants());
        }
        return new LumenPackConstants(Collections.unmodifiableMap(constants));
    }

    private static Map<LumenDimension, Map<LumenProgramId, LumenProgramSource>> drawProgramsByDimension(
            List<LumenDimensionPrograms> programsByDimension) {
        Map<LumenDimension, Map<LumenProgramId, LumenProgramSource>> drawPrograms = new LinkedHashMap<>();
        for (LumenDimensionPrograms programs : programsByDimension) {
            drawPrograms.put(programs.dimension(), programs.drawPrograms());
        }
        return Collections.unmodifiableMap(drawPrograms);
    }

    private static List<LumenDimension> dimensionsOf(List<LumenDimensionPrograms> programsByDimension) {
        List<LumenDimension> dimensions = new ArrayList<>(programsByDimension.size());
        for (LumenDimensionPrograms programs : programsByDimension) {
            dimensions.add(programs.dimension());
        }
        return List.copyOf(dimensions);
    }
}
