package dev.elifian.avel.common.pack.properties.directive;

import dev.elifian.avel.common.pack.program.AvelShaderStage;
import dev.elifian.avel.common.pack.properties.macro.AvelLiterals;
import java.util.BitSet;
import java.util.HashMap;
import java.util.Map;

public final class AvelDirectiveParser {
    private static final String MIPMAP_ENABLED_SUFFIX = "MipmapEnabled";
    private static final int COLOR_BUFFER_COUNT = 16;

    private AvelDirectiveParser() {
    }

    public static AvelProgramDirectives parse(Map<AvelShaderStage, String> stages) {
        String fragment = stages.get(AvelShaderStage.FRAGMENT);
        int[] drawBuffers = fragment == null ? null : AvelDrawBufferComments.lastDeclaredDrawBuffers(fragment);
        int[] mipmappedBuffers = fragment == null ? null : mipmappedBuffers(fragment);
        String compute = stages.get(AvelShaderStage.COMPUTE);
        if (compute == null) {
            return withoutComputeLayout(drawBuffers, mipmappedBuffers);
        }
        AvelComputeLayout layout = AvelComputeLayout.parse(compute);
        return new AvelProgramDirectives(drawBuffers, layout.workGroups(), layout.workGroupsRender(),
                layout.localSize(), mipmappedBuffers, null, null, false);
    }

    public static void collectConstants(String text, Map<String, String> into) {
        AvelConstDeclarations.collect(text, into);
    }

    static int[] mipmappedBuffers(String text) {
        Map<String, String> constants = new HashMap<>();
        collectConstants(text, constants);
        BitSet mipmappedBuffers = new BitSet(COLOR_BUFFER_COUNT);
        for (Map.Entry<String, String> constant : constants.entrySet()) {
            int buffer = mipmapEnabledBuffer(constant.getKey(), constant.getValue());
            if (isColorBuffer(buffer)) {
                mipmappedBuffers.set(buffer);
            }
        }
        return mipmappedBuffers.isEmpty() ? null : mipmappedBuffers.stream().toArray();
    }

    private static AvelProgramDirectives withoutComputeLayout(int[] drawBuffers, int[] mipmappedBuffers) {
        if (drawBuffers == null && mipmappedBuffers == null) {
            return AvelProgramDirectives.NONE;
        }
        return new AvelProgramDirectives(drawBuffers, null, null, null, mipmappedBuffers, null, null, false);
    }

    private static int mipmapEnabledBuffer(String constantName, String value) {
        if (!constantName.endsWith(MIPMAP_ENABLED_SUFFIX) || !AvelLiterals.isTrue(value)) {
            return AvelBufferNames.UNKNOWN_BUFFER;
        }
        String bufferName = constantName.substring(0, constantName.length() - MIPMAP_ENABLED_SUFFIX.length());
        return AvelBufferNames.mipmapDirectiveBufferIndex(bufferName);
    }

    private static boolean isColorBuffer(int buffer) {
        return buffer >= 0 && buffer < COLOR_BUFFER_COUNT;
    }
}
