package dev.elifian.chaoslumen.common.glsl.transform.rewrite;

import dev.elifian.chaoslumen.common.glsl.layout.LumenVertexLayouts;
import dev.elifian.chaoslumen.common.glsl.transform.LumenGlslTransformer;
import dev.elifian.chaoslumen.common.glsl.transform.LumenStageContext;
import dev.elifian.chaoslumen.common.glsl.transform.LumenStagePrelude;
import dev.elifian.chaoslumen.common.glsl.transform.parse.LumenGlslLexer.Kind;
import dev.elifian.chaoslumen.common.glsl.transform.parse.LumenGlslLexer.Token;
import dev.elifian.chaoslumen.common.glsl.transform.parse.LumenTokenEdits;
import java.util.Map;
import java.util.Set;

public final class LumenLegacyBuiltinRewriter {
    private static final int NO_TOKEN = -1;
    private static final int MAIN_TEXTURE_UNIT = 0;
    private static final Set<Integer> LIGHTMAP_TEXTURE_UNITS = Set.of(1, 2);
    private static final String LIGHTMAP_TEXTURE_MATRIX = "mat4(vec4(0.00390625, 0.0, 0.0, 0.0), "
            + "vec4(0.0, 0.00390625, 0.0, 0.0), vec4(0.0, 0.0, 0.00390625, 0.0), vec4(0.03125, 0.03125, 0.03125, 1.0))";
    private static final String IDENTITY_MATRIX = "mat4(1.0)";
    private static final String NORMALIZED_LIGHTMAP_INPUT = "vec4(lumen_vertex_uv2(), 0.0, 1.0)";
    private static final String FIXED_FUNCTION_POSITION =
            "(projectionMatrix * modelViewMatrix * lumen_vertex_position())";
    private static final String UNSUPPLIED_TEX_COORD = "vec4(0.0, 0.0, 0.0, 1.0)";
    private static final String ALBEDO_VARIABLE = "lumen_albedo";
    private static final String MAIN_TEXTURE_SAMPLER = "gtexture";

    private static final Map<String, String> MATRICES = Map.ofEntries(
            Map.entry("gl_ModelViewMatrix", "modelViewMatrix"),
            Map.entry("gl_ProjectionMatrix", "projectionMatrix"),
            Map.entry("gl_ModelViewProjectionMatrix", "(projectionMatrix * modelViewMatrix)"),
            Map.entry("gl_NormalMatrix", "mat3(normalMatrix)"),
            Map.entry("gl_ModelViewMatrixInverse", "modelViewMatrixInverse"),
            Map.entry("gl_ProjectionMatrixInverse", "projectionMatrixInverse"),
            Map.entry("gl_ModelViewProjectionMatrixInverse", "(modelViewMatrixInverse * projectionMatrixInverse)"),
            Map.entry("gl_ModelViewMatrixTranspose", "transpose(modelViewMatrix)"),
            Map.entry("gl_ProjectionMatrixTranspose", "transpose(projectionMatrix)"),
            Map.entry("gl_ModelViewProjectionMatrixTranspose", "transpose(projectionMatrix * modelViewMatrix)"),
            Map.entry("gl_ModelViewMatrixInverseTranspose", "transpose(modelViewMatrixInverse)"),
            Map.entry("gl_ProjectionMatrixInverseTranspose", "transpose(projectionMatrixInverse)"));

    private static final Map<String, String> VERTEX_INPUTS = Map.of(
            "gl_Vertex", "lumen_vertex_position()",
            "gl_Normal", "lumen_vertex_normal()",
            "gl_MultiTexCoord0", "vec4(lumen_vertex_uv0(), 0.0, 1.0)",
            "gl_MultiTexCoord1", "vec4(lumen_vertex_uv2() * 256.0 - 8.0, 0.0, 1.0)",
            "gl_MultiTexCoord2", "vec4(lumen_vertex_uv2() * 256.0 - 8.0, 0.0, 1.0)",
            "gl_MultiTexCoord3", "vec4(lumen_vertex_mid_tex(), 0.0, 1.0)");

    private static final Set<String> UNSUPPLIED_TEX_COORDS = Set.of("gl_MultiTexCoord4", "gl_MultiTexCoord5",
            "gl_MultiTexCoord6", "gl_MultiTexCoord7");

    private static final Map<String, String> TEXTURE_FUNCTIONS = Map.ofEntries(
            Map.entry("texture1D", "texture"),
            Map.entry("texture2D", "texture"),
            Map.entry("texture3D", "texture"),
            Map.entry("textureCube", "texture"),
            Map.entry("texture2DRect", "texture"),
            Map.entry("texture1DLod", "textureLod"),
            Map.entry("texture2DLod", "textureLod"),
            Map.entry("texture2DLodEXT", "textureLod"),
            Map.entry("texture3DLod", "textureLod"),
            Map.entry("textureCubeLod", "textureLod"),
            Map.entry("texture1DProj", "textureProj"),
            Map.entry("texture2DProj", "textureProj"),
            Map.entry("texture3DProj", "textureProj"),
            Map.entry("texture2DProjLod", "textureProjLod"),
            Map.entry("texture2DGrad", "textureGrad"),
            Map.entry("texture2DGradARB", "textureGrad"),
            Map.entry("texture2DGradEXT", "textureGrad"),
            Map.entry("texelFetch2D", "texelFetch"),
            Map.entry("texelFetch3D", "texelFetch"),
            Map.entry("textureSize2D", "textureSize"),
            Map.entry("textureSize3D", "textureSize"));

    private static final Map<String, String> VEC4_RETURNING_SHADOW_FUNCTIONS = Map.of(
            "shadow1D", "texture",
            "shadow2D", "texture",
            "shadow2DLod", "textureLod",
            "shadow2DProj", "textureProj",
            "shadow2DProjLod", "textureProjLod",
            "shadow2DGradARB", "textureGrad");

    private static final Set<String> FIXED_FUNCTION_STATE = Set.of("gl_LightSource", "gl_FrontMaterial",
            "gl_BackMaterial", "gl_LightModel", "gl_FrontLightModelProduct", "gl_BackLightModelProduct",
            "gl_FrontLightProduct", "gl_BackLightProduct", "gl_TextureEnvColor", "gl_EyePlaneS", "gl_EyePlaneT",
            "gl_EyePlaneR", "gl_EyePlaneQ", "gl_ObjectPlaneS", "gl_ObjectPlaneT", "gl_ObjectPlaneR", "gl_ObjectPlaneQ",
            "gl_ClipPlane", "gl_Point", "gl_ClipVertex", "gl_PositionIn", "gl_FrontColorIn", "gl_BackColorIn",
            "gl_TexCoordIn", "gl_FogFragCoordIn", "gl_PointSizeIn");

    private static final Set<String> ALBEDO_SAMPLERS = Set.of("tex", "texture", "gtexture");
    private static final String CORE_TEXTURE_FUNCTION = "texture";
    private static final Map<String, String> ALBEDO_MIPMAP_LOOKUPS = Map.of(
            CORE_TEXTURE_FUNCTION, "lumen_albedoTexture",
            "textureLod", "lumen_albedoTextureLod",
            "textureGrad", "lumen_albedoTextureGrad");

    private final LumenStageContext stage;
    private final LumenTokenEdits edits;

    private LumenLegacyBuiltinRewriter(LumenStageContext stage) {
        this.stage = stage;
        this.edits = stage.edits();
    }

    public static void rewrite(LumenStageContext stage) {
        new LumenLegacyBuiltinRewriter(stage).rewriteIdentifiers();
    }

    private void rewriteIdentifiers() {
        int previous = NO_TOKEN;
        int endOfSource = this.edits.size() - 1;
        for (int i = 0; i < endOfSource; i++) {
            if (this.edits.token(i).isTrivia()) {
                continue;
            }
            if (isRewritableIdentifier(i, previous)) {
                i = rewriteIdentifier(i);
            }
            previous = i;
        }
    }

    private boolean isRewritableIdentifier(int index, int previous) {
        boolean isMemberName = previous != NO_TOKEN && this.edits.token(previous).isPunctuation(".");
        return this.edits.token(index).kind() == Kind.IDENTIFIER && !this.edits.isRewritten(index) && !isMemberName;
    }

    private int rewriteIdentifier(int index) {
        String name = this.edits.token(index).text();
        return switch (name) {
            case "gl_FragData" -> rewriteFragData(index);
            case "gl_FragColor" -> rewriteFragColor(index);
            case "gl_TextureMatrix" -> rewriteTextureMatrix(index);
            case "gl_TexCoord" -> rewriteTexCoord(index);
            case "gl_Fog" -> rewriteFogMember(index);
            case "ftransform" -> rewriteFtransform(index);
            case "gl_Color" -> rewriteColor(index);
            case "gl_FrontColor" -> replaceInVertexStage(index, "lumen_frontColor");
            case "gl_BackColor" -> rewriteBackColor(index);
            case "gl_FrontSecondaryColor", "gl_BackSecondaryColor" -> rewriteSecondaryColor(index);
            case "gl_SecondaryColor" -> replaceUnsupported(index, "vec4(0.0)");
            case "gl_FogFragCoord" -> rewriteFogCoordinate(index);
            case "gl_FogCoord" -> replaceUnsupported(index, "0.0");
            case "attribute" -> rewriteAttributeQualifier(index);
            case "varying" -> rewriteVaryingQualifier(index);
            case "texture" -> rewriteTextureIdentifier(index);
            default -> rewriteMappedIdentifier(index, name);
        };
    }

    private int rewriteFragData(int index) {
        if (!this.stage.isFragment()) {
            return this.stage.failAt(index, "gl_FragData outside the fragment stage");
        }
        int location = this.edits.constantSubscript(index);
        if (location == LumenTokenEdits.NO_CONSTANT_SUBSCRIPT) {
            return this.stage.failAt(index, "gl_FragData needs a constant index");
        }
        this.stage.writtenFragData().add(location);
        return this.edits.replaceSubscripted(index, LumenGlslTransformer.OUTPUT_PREFIX + location);
    }

    private int rewriteFragColor(int index) {
        if (!this.stage.isFragment()) {
            return this.stage.failAt(index, "gl_FragColor outside the fragment stage");
        }
        this.stage.writtenFragData().add(0);
        return this.edits.replaceToken(index, LumenGlslTransformer.OUTPUT_PREFIX + 0);
    }

    private int rewriteTextureMatrix(int index) {
        int textureUnit = this.edits.constantSubscript(index);
        if (textureUnit == LumenTokenEdits.NO_CONSTANT_SUBSCRIPT) {
            this.stage.warn("gl_TextureMatrix without constant index reads textureMatrix");
            return this.edits.replaceToken(index, "textureMatrix");
        }
        return this.edits.replaceSubscripted(index, textureMatrixOf(textureUnit));
    }

    private String textureMatrixOf(int textureUnit) {
        if (textureUnit == MAIN_TEXTURE_UNIT) {
            return "textureMatrix";
        }
        boolean isScaledLightmap = LIGHTMAP_TEXTURE_UNITS.contains(textureUnit) && !readsNormalizedLightmap();
        return isScaledLightmap ? LIGHTMAP_TEXTURE_MATRIX : IDENTITY_MATRIX;
    }

    private boolean readsNormalizedLightmap() {
        return LumenVertexLayouts.isAddon(this.stage.program().context().vertexLayout());
    }

    private int rewriteTexCoord(int index) {
        int texCoordIndex = this.edits.constantSubscript(index);
        boolean isVaryingStage = this.stage.isVertex() || this.stage.isFragment();
        if (texCoordIndex == LumenTokenEdits.NO_CONSTANT_SUBSCRIPT || !isVaryingStage) {
            return this.stage.failAt(index, "gl_TexCoord needs a constant index in vertex/fragment stages");
        }
        return this.edits.replaceSubscripted(index, LumenStagePrelude.texCoordName(texCoordIndex));
    }

    private int rewriteFogMember(int index) {
        int dot = this.edits.nextSignificant(index + 1);
        int member = this.edits.nextSignificant(dot + 1);
        if (!this.edits.token(dot).isPunctuation(".") || this.edits.token(member).kind() != Kind.IDENTIFIER) {
            return this.stage.failAt(index, "gl_Fog must be accessed by member");
        }
        String memberName = this.edits.token(member).text();
        String replacement = fogMemberValue(memberName);
        if (replacement == null) {
            return this.stage.failAt(index, "gl_Fog." + memberName + " is not supported");
        }
        this.edits.replaceToken(index, replacement);
        this.edits.blank(index + 1, member);
        return member;
    }

    private static String fogMemberValue(String memberName) {
        return switch (memberName) {
            case "color" -> "vec4(fogColor, 1.0)";
            case "start" -> "fogStart";
            case "end" -> "fogEnd";
            case "density" -> "fogDensity";
            case "scale" -> "(1.0 / (fogEnd - fogStart))";
            default -> null;
        };
    }

    private int rewriteFtransform(int index) {
        int open = this.edits.nextSignificant(index + 1);
        int close = this.edits.nextSignificant(open + 1);
        boolean isEmptyCall = this.edits.token(open).isPunctuation("(") && this.edits.token(close).isPunctuation(")");
        if (!this.stage.isVertex() || !isEmptyCall) {
            return this.stage.failAt(index, "ftransform() is only available in the vertex stage");
        }
        this.edits.replaceToken(index, FIXED_FUNCTION_POSITION);
        this.edits.blank(index + 1, close);
        return close;
    }

    private int rewriteColor(int index) {
        if (this.stage.isVertex()) {
            return this.edits.replaceToken(index, "lumen_vertex_color()");
        }
        if (this.stage.isFragment()) {
            return this.edits.replaceToken(index, "lumen_frontColor");
        }
        return this.stage.failAt(index, "gl_Color in " + this.stage.stageName());
    }

    private int rewriteBackColor(int index) {
        this.stage.recordBackColorWrite();
        return replaceInVertexStage(index, "lumen_backColor");
    }

    private int rewriteSecondaryColor(int index) {
        this.stage.recordSecondaryColorWrite();
        return replaceInVertexStage(index, "lumen_secondaryColor");
    }

    private int replaceInVertexStage(int index, String replacement) {
        if (!this.stage.isVertex()) {
            return this.stage.failAt(index, this.edits.token(index).text() + " outside the vertex stage");
        }
        return this.edits.replaceToken(index, replacement);
    }

    private int replaceUnsupported(int index, String defaultValue) {
        this.stage.warn(this.edits.token(index).text() + " is not supported and reads " + defaultValue);
        return this.edits.replaceToken(index, defaultValue);
    }

    private int rewriteFogCoordinate(int index) {
        if (!this.stage.isVertex() && !this.stage.isFragment()) {
            return this.stage.failAt(index, "gl_FogFragCoord in " + this.stage.stageName());
        }
        return this.edits.replaceToken(index, "lumen_fogFragCoord");
    }

    private int rewriteAttributeQualifier(int index) {
        if (!this.stage.isVertex()) {
            this.stage.warn("attribute qualifier outside the vertex stage");
        }
        return this.edits.replaceToken(index, "in");
    }

    private int rewriteVaryingQualifier(int index) {
        if (this.stage.isVertex()) {
            return this.edits.replaceToken(index, "out");
        }
        if (this.stage.isFragment()) {
            return this.edits.replaceToken(index, "in");
        }
        Token next = this.edits.token(this.edits.nextSignificant(index + 1));
        boolean hasDirection = next.isIdentifier("in") || next.isIdentifier("out");
        return this.edits.replaceToken(index, hasDirection ? "" : "out");
    }

    private int rewriteTextureIdentifier(int index) {
        int next = this.edits.nextSignificant(index + 1);
        if (!this.edits.token(next).isPunctuation("(")) {
            return this.stage.declaresTextureSampler() ? this.edits.replaceToken(index, MAIN_TEXTURE_SAMPLER) : index;
        }
        int albedoEnd = replaceAlbedoLookup(index, next);
        return albedoEnd != NO_TOKEN ? albedoEnd : rewriteAlbedoMipmapLookup(index, CORE_TEXTURE_FUNCTION);
    }

    private int rewriteMappedIdentifier(int index, String name) {
        if (MATRICES.containsKey(name)) {
            return this.edits.replaceToken(index, MATRICES.get(name));
        }
        if (VERTEX_INPUTS.containsKey(name)) {
            boolean isLightmapInput = name.equals("gl_MultiTexCoord1") || name.equals("gl_MultiTexCoord2");
            String input = isLightmapInput && readsNormalizedLightmap()
                    ? NORMALIZED_LIGHTMAP_INPUT
                    : VERTEX_INPUTS.get(name);
            return replaceInVertexStage(index, input);
        }
        if (UNSUPPLIED_TEX_COORDS.contains(name)) {
            this.stage.warn(name + " is not supplied and reads vec4(0, 0, 0, 1)");
            return this.edits.replaceToken(index, UNSUPPLIED_TEX_COORD);
        }
        if (TEXTURE_FUNCTIONS.containsKey(name)) {
            return rewriteTextureFunction(index, name);
        }
        if (VEC4_RETURNING_SHADOW_FUNCTIONS.containsKey(name)) {
            return rewriteShadowFunction(index, VEC4_RETURNING_SHADOW_FUNCTIONS.get(name));
        }
        if (ALBEDO_MIPMAP_LOOKUPS.containsKey(name)) {
            return rewriteAlbedoMipmapLookup(index, name);
        }
        if (FIXED_FUNCTION_STATE.contains(name)) {
            return this.stage.failAt(index, name + " (fixed-function state) is not supported");
        }
        return rewriteDeclaredSymbol(index, name);
    }

    private int rewriteTextureFunction(int index, String name) {
        int next = this.edits.nextSignificant(index + 1);
        if (name.equals("texture2D") && this.edits.token(next).isPunctuation("(")) {
            int albedoEnd = replaceAlbedoLookup(index, next);
            if (albedoEnd != NO_TOKEN) {
                return albedoEnd;
            }
        }
        String coreFunction = TEXTURE_FUNCTIONS.get(name);
        String lookup = isAlbedoMipmapLookup(next, coreFunction) ? ALBEDO_MIPMAP_LOOKUPS.get(coreFunction)
                : coreFunction;
        return this.edits.replaceToken(index, lookup);
    }

    private int rewriteShadowFunction(int index, String coreFunction) {
        int open = this.edits.nextSignificant(index + 1);
        if (!this.edits.token(open).isPunctuation("(")) {
            return this.edits.replaceToken(index, coreFunction);
        }
        this.edits.appendAfter(this.edits.matchingClose(open), ")");
        return this.edits.replaceToken(index, "vec4(" + coreFunction);
    }

    private int rewriteDeclaredSymbol(int index, String name) {
        String adapter = this.stage.adapters().get(name);
        if (adapter != null) {
            return this.edits.replaceToken(index, adapter);
        }
        LumenPackAttributes.Attribute implicitAttribute = LumenPackAttributes.find(name);
        if (implicitAttribute != null && this.stage.isVertex() && !this.stage.declaredNames().contains(name)) {
            return this.edits.replaceToken(index, implicitAttribute.expression());
        }
        String rename = this.stage.renames().get(name);
        return rename != null ? this.edits.replaceToken(index, rename) : index;
    }

    private int replaceAlbedoLookup(int index, int open) {
        if (!this.stage.program().replacesAlbedo() || !this.stage.isFragment() || !isAlbedoSamplerCall(open)) {
            return NO_TOKEN;
        }
        int close = this.edits.matchingClose(open);
        this.edits.replaceToken(index, ALBEDO_VARIABLE);
        this.edits.blank(index + 1, close);
        this.stage.recordAlbedoReplacement();
        return close;
    }

    private int rewriteAlbedoMipmapLookup(int index, String coreFunction) {
        int open = this.edits.nextSignificant(index + 1);
        if (!isAlbedoMipmapLookup(open, coreFunction)) {
            return index;
        }
        return this.edits.replaceToken(index, ALBEDO_MIPMAP_LOOKUPS.get(coreFunction));
    }

    private boolean isAlbedoMipmapLookup(int open, String coreFunction) {
        return ALBEDO_MIPMAP_LOOKUPS.containsKey(coreFunction) && this.stage.isFragment()
                && this.stage.program().choosesAlbedoMipmapsPerVertex() && isAlbedoSamplerCall(open);
    }

    private boolean isAlbedoSamplerCall(int open) {
        if (!this.edits.token(open).isPunctuation("(")) {
            return false;
        }
        int sampler = this.edits.nextSignificant(open + 1);
        int comma = this.edits.nextSignificant(sampler + 1);
        Token samplerToken = this.edits.token(sampler);
        boolean isAlbedoSampler = samplerToken.kind() == Kind.IDENTIFIER
                && ALBEDO_SAMPLERS.contains(samplerToken.text());
        return isAlbedoSampler && this.edits.token(comma).isPunctuation(",");
    }
}
