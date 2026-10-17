package dev.elifian.avel.common.glsl.transform;

import dev.elifian.avel.common.api.surface.AvelGbufferChannel;
import dev.elifian.avel.common.api.surface.AvelGbufferLayout;
import dev.elifian.avel.common.api.surface.AvelSurfaceEncoding;
import dev.elifian.avel.common.api.surface.AvelSurfaceField;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslTypes;
import dev.elifian.avel.common.glsl.transform.rewrite.AvelFragmentOutputs;
import java.util.LinkedHashMap;
import java.util.Map;

public final class AvelSurfaceDefines {
    private static final String DEFINE_PREFIX = "AVEL_SURFACE_";
    private static final String SOURCE_SUFFIX = "_SOURCE";
    private static final String MEMBER_SUFFIX = "_MEMBER";
    private static final String DECODE_SUFFIX = "_DECODE";
    private static final String ENCODE_SUFFIX = "_ENCODE";
    private static final String VIEW_SPACE_NORMAL_DEFINE = "AVEL_SURFACE_NORMAL_VIEW_SPACE";
    private static final String FORWARD_LIT_DEFINE = "AVEL_SURFACE_FORWARD_LIT";
    private static final String TARGET_COMPONENTS = "rgba";
    private static final String MEMBER_COMPONENTS = "xyzw";
    private static final String IDENTITY = "";
    private static final String SCALAR_TYPE = "float";
    private static final String FLOAT_VECTOR_PREFIX = "vec";

    private AvelSurfaceDefines() {
    }

    public static Map<String, String> of(AvelGbufferLayout layout, AvelFragmentOutputs outputs,
            AvelStageContext stage) {
        Map<String, String> defines = new LinkedHashMap<>();
        if (layout.isForwardLit()) {
            defines.put(FORWARD_LIT_DEFINE, IDENTITY);
        }
        for (AvelGbufferChannel channel : layout.channels().values()) {
            AvelFragmentOutputs.Output output = outputs.outputFor(channel.colorTarget());
            if (output == null) {
                continue;
            }
            String source = sourceExpression(output, channel.components());
            if (source == null) {
                stage.warn("surface " + channel.field() + " skipped: colortex" + channel.colorTarget()
                        + " is written as " + output.type() + " " + output.name() + ", not as float components "
                        + channel.components());
                continue;
            }
            putChannel(defines, channel, source);
        }
        return defines;
    }

    private static void putChannel(Map<String, String> defines, AvelGbufferChannel channel, String source) {
        String prefix = DEFINE_PREFIX + channel.field().name();
        defines.put(prefix + SOURCE_SUFFIX, source);
        defines.put(prefix + MEMBER_SUFFIX, member(channel.field(), channel.components().length(),
                channel.encoding()));
        defines.put(prefix + DECODE_SUFFIX, decodeFunction(channel));
        defines.put(prefix + ENCODE_SUFFIX, encodeFunction(channel));
        if (channel.field() == AvelSurfaceField.NORMAL && channel.isViewSpace()) {
            defines.put(VIEW_SPACE_NORMAL_DEFINE, IDENTITY);
        }
    }

    private static String sourceExpression(AvelFragmentOutputs.Output output, String components) {
        String type = output.type();
        if (type == null) {
            return null;
        }
        if (type.equals(SCALAR_TYPE)) {
            return components.equals(TARGET_COMPONENTS.substring(0, 1)) ? output.name() : null;
        }
        if (!type.startsWith(FLOAT_VECTOR_PREFIX)) {
            return null;
        }
        int available = AvelGlslTypes.componentCount(type);
        for (int i = 0; i < components.length(); i++) {
            if (TARGET_COMPONENTS.indexOf(components.charAt(i)) >= available) {
                return null;
            }
        }
        return output.name() + "." + components;
    }

    private static String member(AvelSurfaceField field, int storedComponents, AvelSurfaceEncoding encoding) {
        String name = memberName(field);
        boolean decodesToWholeMember = field.componentCount() == 1 || encoding != AvelSurfaceEncoding.RAW
                || storedComponents == field.componentCount();
        return decodesToWholeMember ? name : name + "." + MEMBER_COMPONENTS.substring(0, storedComponents);
    }

    private static String memberName(AvelSurfaceField field) {
        return switch (field) {
            case ALBEDO -> "albedo";
            case NORMAL -> "normal";
            case SPECULAR -> "specular";
            case EMISSION -> "emission";
            case MATERIAL_ID -> "materialId";
            case LIGHTMAP -> "lightmap";
        };
    }

    private static String decodeFunction(AvelGbufferChannel channel) {
        return switch (channel.encoding()) {
            case RAW -> channel.field() == AvelSurfaceField.MATERIAL_ID ? "avel_surfaceDecodeRawId" : IDENTITY;
            case SIGNED_UNORM -> "avel_surfaceDecodeSigned";
            case OCTAHEDRAL -> "avel_surfaceDecodeOctahedral";
            case SPHEREMAP -> "avel_surfaceDecodeSpheremap";
            case UNORM8_ID -> "avel_surfaceDecodeUnorm8Id";
        };
    }

    private static String encodeFunction(AvelGbufferChannel channel) {
        return switch (channel.encoding()) {
            case RAW -> channel.field() == AvelSurfaceField.MATERIAL_ID ? "avel_surfaceEncodeRawId" : IDENTITY;
            case SIGNED_UNORM -> "avel_surfaceEncodeSigned";
            case OCTAHEDRAL -> "avel_surfaceEncodeOctahedral";
            case SPHEREMAP -> "avel_surfaceEncodeSpheremap";
            case UNORM8_ID -> "avel_surfaceEncodeUnorm8Id";
        };
    }
}
