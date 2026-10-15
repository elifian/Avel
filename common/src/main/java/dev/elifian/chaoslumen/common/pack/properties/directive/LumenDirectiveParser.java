package dev.elifian.chaoslumen.common.pack.properties.directive;

import dev.elifian.chaoslumen.common.pack.program.LumenShaderStage;
import dev.elifian.chaoslumen.common.pack.properties.macro.LumenLiterals;
import java.util.BitSet;
import java.util.HashMap;
import java.util.Map;

public final class LumenDirectiveParser {
    private static final String MIPMAP_ENABLED_SUFFIX = "MipmapEnabled";
    private static final int COLOR_BUFFER_COUNT = 16;

    private LumenDirectiveParser() {
    }

    public static LumenProgramDirectives parse(Map<LumenShaderStage, String> stages) {
        String fragment = stages.get(LumenShaderStage.FRAGMENT);
        int[] drawBuffers = fragment == null ? null : LumenDrawBufferComments.lastDeclaredDrawBuffers(fragment);
        int[] mipmappedBuffers = fragment == null ? null : mipmappedBuffers(fragment);
        String compute = stages.get(LumenShaderStage.COMPUTE);
        if (compute == null) {
            return withoutComputeLayout(drawBuffers, mipmappedBuffers);
        }
        LumenComputeLayout layout = LumenComputeLayout.parse(compute);
        return new LumenProgramDirectives(drawBuffers, layout.workGroups(), layout.workGroupsRender(),
                layout.localSize(), mipmappedBuffers, null, null, false);
    }

    public static void collectConstants(String text, Map<String, String> into) {
        LumenConstDeclarations.collect(text, into);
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

    private static LumenProgramDirectives withoutComputeLayout(int[] drawBuffers, int[] mipmappedBuffers) {
        if (drawBuffers == null && mipmappedBuffers == null) {
            return LumenProgramDirectives.NONE;
        }
        return new LumenProgramDirectives(drawBuffers, null, null, null, mipmappedBuffers, null, null, false);
    }

    private static int mipmapEnabledBuffer(String constantName, String value) {
        if (!constantName.endsWith(MIPMAP_ENABLED_SUFFIX) || !LumenLiterals.isTrue(value)) {
            return LumenBufferNames.UNKNOWN_BUFFER;
        }
        String bufferName = constantName.substring(0, constantName.length() - MIPMAP_ENABLED_SUFFIX.length());
        return LumenBufferNames.mipmapDirectiveBufferIndex(bufferName);
    }

    private static boolean isColorBuffer(int buffer) {
        return buffer >= 0 && buffer < COLOR_BUFFER_COUNT;
    }
}
