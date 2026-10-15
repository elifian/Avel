package dev.elifian.chaoslumen.common.glsl.transform;

import dev.elifian.chaoslumen.common.api.surface.LumenGbufferChannel;
import dev.elifian.chaoslumen.common.api.surface.LumenGbufferLayout;
import dev.elifian.chaoslumen.common.api.surface.LumenSurfaceEncoding;
import dev.elifian.chaoslumen.common.api.surface.LumenSurfaceField;
import dev.elifian.chaoslumen.common.glsl.transform.parse.LumenGlslTypes;
import dev.elifian.chaoslumen.common.glsl.transform.rewrite.LumenFragmentOutputs;
import java.util.LinkedHashMap;
import java.util.Map;

public final class LumenSurfaceDefines {
    private static final String DEFINE_PREFIX = "LUMEN_SURFACE_";
    private static final String SOURCE_SUFFIX = "_SOURCE";
    private static final String MEMBER_SUFFIX = "_MEMBER";
    private static final String DECODE_SUFFIX = "_DECODE";
    private static final String ENCODE_SUFFIX = "_ENCODE";
    private static final String VIEW_SPACE_NORMAL_DEFINE = "LUMEN_SURFACE_NORMAL_VIEW_SPACE";
    private static final String FORWARD_LIT_DEFINE = "LUMEN_SURFACE_FORWARD_LIT";
    private static final String TARGET_COMPONENTS = "rgba";
    private static final String MEMBER_COMPONENTS = "xyzw";
    private static final String IDENTITY = "";
    private static final String SCALAR_TYPE = "float";
    private static final String FLOAT_VECTOR_PREFIX = "vec";

    private LumenSurfaceDefines() {
    }

    public static Map<String, String> of(LumenGbufferLayout layout, LumenFragmentOutputs outputs,
            LumenStageContext stage) {
        Map<String, String> defines = new LinkedHashMap<>();
        if (layout.isForwardLit()) {
            defines.put(FORWARD_LIT_DEFINE, IDENTITY);
        }
        for (LumenGbufferChannel channel : layout.channels().values()) {
            LumenFragmentOutputs.Output output = outputs.outputFor(channel.colorTarget());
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

    private static void putChannel(Map<String, String> defines, LumenGbufferChannel channel, String source) {
        String prefix = DEFINE_PREFIX + channel.field().name();
        defines.put(prefix + SOURCE_SUFFIX, source);
        defines.put(prefix + MEMBER_SUFFIX, member(channel.field(), channel.components().length(),
                channel.encoding()));
        defines.put(prefix + DECODE_SUFFIX, decodeFunction(channel));
        defines.put(prefix + ENCODE_SUFFIX, encodeFunction(channel));
        if (channel.field() == LumenSurfaceField.NORMAL && channel.isViewSpace()) {
            defines.put(VIEW_SPACE_NORMAL_DEFINE, IDENTITY);
        }
    }

    private static String sourceExpression(LumenFragmentOutputs.Output output, String components) {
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
        int available = LumenGlslTypes.componentCount(type);
        for (int i = 0; i < components.length(); i++) {
            if (TARGET_COMPONENTS.indexOf(components.charAt(i)) >= available) {
                return null;
            }
        }
        return output.name() + "." + components;
    }

    private static String member(LumenSurfaceField field, int storedComponents, LumenSurfaceEncoding encoding) {
        String name = memberName(field);
        boolean decodesToWholeMember = field.componentCount() == 1 || encoding != LumenSurfaceEncoding.RAW
                || storedComponents == field.componentCount();
        return decodesToWholeMember ? name : name + "." + MEMBER_COMPONENTS.substring(0, storedComponents);
    }

    private static String memberName(LumenSurfaceField field) {
        return switch (field) {
            case ALBEDO -> "albedo";
            case NORMAL -> "normal";
            case SPECULAR -> "specular";
            case EMISSION -> "emission";
            case MATERIAL_ID -> "materialId";
            case LIGHTMAP -> "lightmap";
        };
    }

    private static String decodeFunction(LumenGbufferChannel channel) {
        return switch (channel.encoding()) {
            case RAW -> channel.field() == LumenSurfaceField.MATERIAL_ID ? "lumen_surfaceDecodeRawId" : IDENTITY;
            case SIGNED_UNORM -> "lumen_surfaceDecodeSigned";
            case OCTAHEDRAL -> "lumen_surfaceDecodeOctahedral";
            case SPHEREMAP -> "lumen_surfaceDecodeSpheremap";
            case UNORM8_ID -> "lumen_surfaceDecodeUnorm8Id";
        };
    }

    private static String encodeFunction(LumenGbufferChannel channel) {
        return switch (channel.encoding()) {
            case RAW -> channel.field() == LumenSurfaceField.MATERIAL_ID ? "lumen_surfaceEncodeRawId" : IDENTITY;
            case SIGNED_UNORM -> "lumen_surfaceEncodeSigned";
            case OCTAHEDRAL -> "lumen_surfaceEncodeOctahedral";
            case SPHEREMAP -> "lumen_surfaceEncodeSpheremap";
            case UNORM8_ID -> "lumen_surfaceEncodeUnorm8Id";
        };
    }
}
