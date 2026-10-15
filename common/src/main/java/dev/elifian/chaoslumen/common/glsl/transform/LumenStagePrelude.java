package dev.elifian.chaoslumen.common.glsl.transform;

import dev.elifian.chaoslumen.common.glsl.layout.LumenVertexLayout;
import dev.elifian.chaoslumen.common.glsl.layout.LumenVertexLayouts;
import dev.elifian.chaoslumen.common.glsl.resource.LumenShaderResources;
import dev.elifian.chaoslumen.common.glsl.transform.rewrite.LumenFragmentOutputs;
import dev.elifian.chaoslumen.common.glsl.transform.rewrite.LumenLegacyVaryings;
import java.util.Set;

public final class LumenStagePrelude {
    private static final int INITIAL_CAPACITY = 4096;
    private static final String OUTPUT_QUALIFIER = "out ";
    private static final String INPUT_QUALIFIER = "in ";
    private static final String NO_QUALIFIER = "";
    private static final String FLAT_QUALIFIER = "flat ";
    public static final String ENTITY_COLOR = "lumen_entityColor";
    private static final String MAIN_DEPTH_SAMPLER = "lumen_mainDepth0";
    private static final String ALBEDO_MIPMAP_LOOKUPS_GLSL = "transform/fragment_albedo_mipmap_lookups.glsl";
    private static final String EXTENSION_DIRECTIVE = "#extension ";
    private static final String ALPHA_TESTED_CONSTANT = "lumen_isAlphaTested";

    private final LumenStageContext stage;
    private final LumenProgramState program;
    private final LumenLegacyVaryings legacyVaryings;
    private final StringBuilder prelude = new StringBuilder(INITIAL_CAPACITY);

    private LumenStagePrelude(LumenStageContext stage) {
        this.stage = stage;
        this.program = stage.program();
        this.legacyVaryings = stage.program().legacyVaryings();
    }

    static String declareStageVariables(LumenStageContext stage) {
        LumenStagePrelude prelude = new LumenStagePrelude(stage);
        if (stage.isVertex()) {
            prelude.declareVertexVariables();
        } else if (stage.isFragment()) {
            prelude.declareFragmentVariables();
        }
        return prelude.prelude.toString();
    }

    private void declareVertexVariables() {
        appendLayoutPrelude(vertexLayout().prelude());
        boolean isColorRead = this.legacyVaryings.fragmentUsesColor();
        boolean isFogRead = this.legacyVaryings.fragmentUsesFog();
        if (this.legacyVaryings.hasFrontColor()) {
            declare(isColorRead ? OUTPUT_QUALIFIER : NO_QUALIFIER, "vec4", "lumen_frontColor");
        }
        if (this.legacyVaryings.hasFogCoordinate()) {
            declare(isFogRead ? OUTPUT_QUALIFIER : NO_QUALIFIER, "float", "lumen_fogFragCoord");
        }
        Set<Integer> texCoordsRead = this.legacyVaryings.fragmentTexCoords();
        for (int index : this.legacyVaryings.allTexCoords()) {
            declare(texCoordsRead.contains(index) ? OUTPUT_QUALIFIER : NO_QUALIFIER, "vec4", texCoordName(index));
        }
        if (this.stage.writesBackColor()) {
            declare(NO_QUALIFIER, "vec4", "lumen_backColor");
        }
        if (this.stage.writesSecondaryColor()) {
            declare(NO_QUALIFIER, "vec4", "lumen_secondaryColor");
        }
        if (this.program.forwardsVertexAlpha()) {
            declare(OUTPUT_QUALIFIER, "float", "lumen_vertexAlpha");
        }
        if (this.program.forwardsEntityColor()) {
            declare(FLAT_QUALIFIER + OUTPUT_QUALIFIER, "vec4", ENTITY_COLOR);
        }
    }

    private void appendLayoutPrelude(String layoutPrelude) {
        for (String line : layoutPrelude.split("\n", -1)) {
            if (!line.startsWith(EXTENSION_DIRECTIVE)) {
                this.prelude.append(line).append('\n');
            } else if (!this.stage.extensions().contains(line)) {
                this.stage.extensions().add(line);
            }
        }
    }

    private LumenVertexLayout vertexLayout() {
        LumenVertexLayout layout = this.program.context().vertexLayout();
        return layout != null ? layout : LumenVertexLayouts.fullscreen();
    }

    private void declareFragmentVariables() {
        this.prelude.append("const bool ").append(ALPHA_TESTED_CONSTANT).append(" = ")
                .append(this.program.isAlphaTested()).append(";\n");
        if (this.program.testsDepthEarly()) {
            this.prelude.append("layout(early_fragment_tests) in;\n");
        }
        if (this.program.drawsForeignTranslucentGeometry()) {
            declare("uniform ", "sampler2D", MAIN_DEPTH_SAMPLER);
            this.program.samplerTypes().put(MAIN_DEPTH_SAMPLER, "sampler2D");
        }
        if (this.legacyVaryings.fragmentUsesColor()) {
            declare(INPUT_QUALIFIER, "vec4", "lumen_frontColor");
        }
        if (this.legacyVaryings.fragmentUsesFog()) {
            declare(INPUT_QUALIFIER, "float", "lumen_fogFragCoord");
        }
        for (int index : this.legacyVaryings.fragmentTexCoords()) {
            declare(INPUT_QUALIFIER, "vec4", texCoordName(index));
        }
        declareFragDataOutputs();
        if (this.program.replacesAlbedo()) {
            declare(NO_QUALIFIER, "vec4", "lumen_albedo");
        }
        if (this.stage.appliesFixedFunctionAlphaTest() && this.program.forwardsVertexAlpha()) {
            declare(INPUT_QUALIFIER, "float", "lumen_vertexAlpha");
        }
        if (this.program.forwardsEntityColor()) {
            declare(FLAT_QUALIFIER + INPUT_QUALIFIER, "vec4", ENTITY_COLOR);
        }
        if (this.program.choosesAlbedoMipmapsPerVertex()) {
            this.prelude.append(LumenShaderResources.load(ALBEDO_MIPMAP_LOOKUPS_GLSL));
        }
    }

    private void declareFragDataOutputs() {
        if (!this.stage.writtenFragData().isEmpty() && !this.stage.declaredOutputs().isEmpty()) {
            this.stage.warn("mixes gl_FragData/gl_FragColor with declared outputs");
        }
        int[] drawBuffers = this.program.context().drawBuffers();
        for (int location : this.stage.writtenFragData()) {
            String name = LumenFragmentOutputs.outputName(location);
            declare(this.program.outputLocationQualifier(location) + OUTPUT_QUALIFIER, "vec4", name);
            this.program.outputs().put(name, location);
            if (drawBuffers != null && location >= drawBuffers.length) {
                this.stage.warn("gl_FragData[" + location + "] has no draw buffer (" + drawBuffers.length
                        + " listed); the write is discarded");
            }
        }
    }

    private void declare(String qualifiers, String type, String name) {
        this.prelude.append(qualifiers).append(type).append(' ').append(name).append(";\n");
    }

    public static String texCoordName(int index) {
        return "lumen_texCoord_" + index;
    }
}
