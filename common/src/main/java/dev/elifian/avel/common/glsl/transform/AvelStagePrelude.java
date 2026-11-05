package dev.elifian.avel.common.glsl.transform;

import dev.elifian.avel.common.glsl.layout.AvelVertexLayout;
import dev.elifian.avel.common.glsl.layout.AvelVertexLayouts;
import dev.elifian.avel.common.glsl.resource.AvelShaderResources;
import dev.elifian.avel.common.glsl.transform.rewrite.AvelFragmentOutputs;
import dev.elifian.avel.common.glsl.transform.rewrite.AvelLegacyVaryings;
import java.util.Set;

public final class AvelStagePrelude {
    private static final int INITIAL_CAPACITY = 4096;
    private static final String OUTPUT_QUALIFIER = "out ";
    private static final String INPUT_QUALIFIER = "in ";
    private static final String NO_QUALIFIER = "";
    private static final String FLAT_QUALIFIER = "flat ";
    public static final String ENTITY_COLOR = "avel_entityColor";
    public static final String ENTITY_COLOR_UNIFORM = "entityColor";
    private static final String MAIN_DEPTH_SAMPLER = "avel_mainDepth0";
    private static final String VANILLA_COLUMNS_SAMPLER = "avel_vanillaColumns";
    private static final String ALBEDO_MIPMAP_LOOKUPS_GLSL = "transform/fragment_albedo_mipmap_lookups.glsl";
    private static final String EXTENSION_DIRECTIVE = "#extension ";
    private static final String ALPHA_TESTED_CONSTANT = "avel_isAlphaTested";
    private static final String INVARIANT_POSITION = "invariant gl_Position;\n";

    private final AvelStageContext stage;
    private final AvelProgramState program;
    private final AvelLegacyVaryings legacyVaryings;
    private final StringBuilder prelude = new StringBuilder(INITIAL_CAPACITY);

    private AvelStagePrelude(AvelStageContext stage) {
        this.stage = stage;
        this.program = stage.program();
        this.legacyVaryings = stage.program().legacyVaryings();
    }

    static String declareStageVariables(AvelStageContext stage) {
        AvelStagePrelude prelude = new AvelStagePrelude(stage);
        if (stage.isVertex()) prelude.declareVertexVariables();
        else if (stage.isFragment()) prelude.declareFragmentVariables();
        return prelude.prelude.toString();
    }

    private void declareVertexVariables() {
        this.prelude.append(INVARIANT_POSITION);
        appendLayoutPrelude(vertexLayout().prelude());
        boolean isColorRead = this.legacyVaryings.fragmentUsesColor();
        boolean isFogRead = this.legacyVaryings.fragmentUsesFog();
        if (this.legacyVaryings.hasFrontColor()) {
            declare(isColorRead ? OUTPUT_QUALIFIER : NO_QUALIFIER, "vec4", "avel_frontColor");
        }
        if (this.legacyVaryings.hasFogCoordinate()) {
            declare(isFogRead ? OUTPUT_QUALIFIER : NO_QUALIFIER, "float", "avel_fogFragCoord");
        }
        Set<Integer> texCoordsRead = this.legacyVaryings.fragmentTexCoords();
        for (int index : this.legacyVaryings.allTexCoords()) {
            declare(texCoordsRead.contains(index) ? OUTPUT_QUALIFIER : NO_QUALIFIER, "vec4", texCoordName(index));
        }
        if (this.stage.writesBackColor()) declare(NO_QUALIFIER, "vec4", "avel_backColor");
        if (this.stage.writesSecondaryColor()) declare(NO_QUALIFIER, "vec4", "avel_secondaryColor");
        if (this.program.forwardsVertexAlpha()) declare(OUTPUT_QUALIFIER, "float", "avel_vertexAlpha");
        if (this.program.forwardsEntityColor()) declare(FLAT_QUALIFIER + OUTPUT_QUALIFIER, "vec4", ENTITY_COLOR);
    }

    private void appendLayoutPrelude(String layoutPrelude) {
        for (String line : layoutPrelude.split("\n", -1)) {
            if (!line.startsWith(EXTENSION_DIRECTIVE)) this.prelude.append(line).append('\n');
            else if (!this.stage.extensions().contains(line)) this.stage.extensions().add(line);
        }
    }

    private AvelVertexLayout vertexLayout() {
        AvelVertexLayout layout = this.program.context().vertexLayout();
        return layout != null ? layout : AvelVertexLayouts.fullscreen();
    }

    private void declareFragmentVariables() {
        this.prelude.append("const bool ")
                .append(ALPHA_TESTED_CONSTANT)
                .append(" = ")
                .append(this.program.isAlphaTested())
                .append(";\n");
        if (this.program.testsDepthEarly()) this.prelude.append("layout(early_fragment_tests) in;\n");
        if (this.program.drawsForeignSceneGeometry()) {
            declare("uniform ", "sampler2D", MAIN_DEPTH_SAMPLER);
            this.program.samplerTypes().put(MAIN_DEPTH_SAMPLER, "sampler2D");
        }
        if (this.program.hidesBehindVanillaColumns()) {
            declare("uniform ", "sampler2D", VANILLA_COLUMNS_SAMPLER);
            this.program.samplerTypes().put(VANILLA_COLUMNS_SAMPLER, "sampler2D");
        }
        if (this.legacyVaryings.fragmentUsesColor()) declare(INPUT_QUALIFIER, "vec4", "avel_frontColor");
        if (this.legacyVaryings.fragmentUsesFog()) declare(INPUT_QUALIFIER, "float", "avel_fogFragCoord");
        for (int index : this.legacyVaryings.fragmentTexCoords()) declare(INPUT_QUALIFIER, "vec4", texCoordName(index));
        declareFragDataOutputs();
        if (this.program.replacesAlbedo()) declare(NO_QUALIFIER, "vec4", "avel_albedo");
        if (this.stage.appliesFixedFunctionAlphaTest() && this.program.forwardsVertexAlpha()) {
            declare(INPUT_QUALIFIER, "float", "avel_vertexAlpha");
        }
        if (this.program.forwardsEntityColor()) declare(FLAT_QUALIFIER + INPUT_QUALIFIER, "vec4", ENTITY_COLOR);
        if (this.program.choosesAlbedoMipmapsPerVertex()) {
            this.prelude.append(AvelShaderResources.load(ALBEDO_MIPMAP_LOOKUPS_GLSL));
        }
    }

    private void declareFragDataOutputs() {
        if (!this.stage.writtenFragData().isEmpty() && !this.stage.declaredOutputs().isEmpty()) {
            this.stage.warn("mixes gl_FragData/gl_FragColor with declared outputs");
        }
        int[] drawBuffers = this.program.context().drawBuffers();
        for (int location : this.stage.writtenFragData()) {
            String name = AvelFragmentOutputs.outputName(location);
            declare(this.program.outputLocationQualifier(location) + OUTPUT_QUALIFIER, "vec4", name);
            this.program.outputs().put(name, location);
            if (drawBuffers != null && location >= drawBuffers.length) {
                this.stage.warn("gl_FragData[" + location + "] has no draw buffer (" + drawBuffers.length + " listed); the write is discarded");
            }
        }
    }

    private void declare(String qualifiers, String type, String name) {
        this.prelude.append(qualifiers)
                .append(type)
                .append(' ')
                .append(name)
                .append(";\n");
    }

    public static String texCoordName(int index) {
        return "avel_texCoord_" + index;
    }
}
