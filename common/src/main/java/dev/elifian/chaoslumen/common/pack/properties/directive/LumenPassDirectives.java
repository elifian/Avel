package dev.elifian.chaoslumen.common.pack.properties.directive;

import dev.elifian.chaoslumen.common.pack.program.LumenProgramKind;
import dev.elifian.chaoslumen.common.pack.properties.LumenPackProperties;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

public final class LumenPassDirectives {
    public static final LumenPassDirectives NONE = new LumenPassDirectives(Map.of(), Map.of(), Map.of(), Map.of(),
            Map.of(), Map.of());
    public static final int MAX_BUFFER_OBJECT = 8;
    private static final int NO_ATTACHMENT = -1;

    public enum Factor {
        ZERO,
        ONE,
        SRC_COLOR,
        ONE_MINUS_SRC_COLOR,
        DST_COLOR,
        ONE_MINUS_DST_COLOR,
        SRC_ALPHA,
        ONE_MINUS_SRC_ALPHA,
        DST_ALPHA,
        ONE_MINUS_DST_ALPHA,
        SRC_ALPHA_SATURATE
    }

    public record Blend(Factor srcRgb, Factor dstRgb, Factor srcAlpha, Factor dstAlpha) {
        public static final Blend OFF = new Blend(null, null, null, null);
        public static final Blend SPIDER_EYES = new Blend(Factor.SRC_ALPHA, Factor.ONE, Factor.ZERO, Factor.ONE);

        public boolean isEnabled() {
            return this.srcRgb != null;
        }
    }

    public record Scale(float scale, float x, float y) {
    }

    public record BufferObject(int index, long size, boolean isRelative, float scaleX, float scaleY) {
        private static final long MINIMUM_RELATIVE_BYTES = 1L;

        public long bytes(int width, int height) {
            if (!this.isRelative) {
                return this.size;
            }
            long scaledWidth = (long) (width * this.scaleX);
            long scaledHeight = (long) (height * this.scaleY);
            return Math.max(MINIMUM_RELATIVE_BYTES, scaledWidth * scaledHeight * this.size);
        }
    }

    public record IndirectDispatch(int buffer, long offset) {
    }

    private final Map<String, Blend> blends;
    private final Map<String, Map<Integer, Blend>> bufferBlends;
    private final Map<String, Map<Integer, Boolean>> flips;
    private final Map<String, Scale> scales;
    private final Map<Integer, BufferObject> bufferObjects;
    private final Map<String, IndirectDispatch> indirectDispatches;

    LumenPassDirectives(Map<String, Blend> blends, Map<String, Map<Integer, Blend>> bufferBlends,
            Map<String, Map<Integer, Boolean>> flips, Map<String, Scale> scales,
            Map<Integer, BufferObject> bufferObjects, Map<String, IndirectDispatch> indirectDispatches) {
        this.blends = blends;
        this.bufferBlends = bufferBlends;
        this.flips = flips;
        this.scales = scales;
        this.bufferObjects = bufferObjects;
        this.indirectDispatches = indirectDispatches;
    }

    public static LumenPassDirectives parse(LumenPackProperties properties, List<String> problems) {
        return LumenPassDirectivesParser.parse(properties, problems);
    }

    public static int bufferIndex(String name) {
        return LumenBufferNames.passDirectiveBufferIndex(name);
    }

    public Blend blend(String program) {
        return this.blends.get(program);
    }

    public Map<Integer, Blend> bufferBlends(String program) {
        return this.bufferBlends.getOrDefault(program, Map.of());
    }

    public Map<Integer, Boolean> flips(String pass) {
        return this.flips.getOrDefault(pass, Map.of());
    }

    public Scale scale(String program) {
        return this.scales.get(program);
    }

    public Map<Integer, BufferObject> bufferObjects() {
        return this.bufferObjects;
    }

    public IndirectDispatch indirectDispatch(String program) {
        return this.indirectDispatches.get(program);
    }

    public Blend programBlend(String program, LumenProgramKind kind) {
        Blend blend = this.blends.get(program);
        if (blend != null) {
            return blend;
        }
        if (kind.isShadow()) {
            return Blend.OFF;
        }
        return kind == LumenProgramKind.GBUFFERS_SPIDEREYES ? Blend.SPIDER_EYES : null;
    }

    public Blend[] attachmentBlends(String program, int[] drawBuffers) {
        Blend[] attachments = null;
        for (Map.Entry<Integer, Blend> bufferBlend : bufferBlends(program).entrySet()) {
            int attachment = firstAttachmentWriting(drawBuffers, bufferBlend.getKey());
            if (attachment == NO_ATTACHMENT) {
                continue;
            }
            if (attachments == null) {
                attachments = new Blend[drawBuffers.length];
            }
            attachments[attachment] = bufferBlend.getValue();
        }
        return attachments;
    }

    public int[] passFlips(String pass, int[] drawBuffers) {
        Map<Integer, Boolean> explicitFlips = flips(pass);
        int count = 0;
        int[] flippedBuffers = new int[drawBuffers.length + explicitFlips.size()];
        for (int buffer : drawBuffers) {
            if (!isFlipDisabled(explicitFlips, buffer)) {
                flippedBuffers[count++] = buffer;
            }
        }
        for (Map.Entry<Integer, Boolean> explicitFlip : explicitFlips.entrySet()) {
            if (explicitFlip.getValue()) {
                flippedBuffers[count++] = explicitFlip.getKey();
            }
        }
        return count == flippedBuffers.length ? flippedBuffers : Arrays.copyOf(flippedBuffers, count);
    }

    private static int firstAttachmentWriting(int[] drawBuffers, int buffer) {
        for (int attachment = 0; attachment < drawBuffers.length; attachment++) {
            if (drawBuffers[attachment] == buffer) {
                return attachment;
            }
        }
        return NO_ATTACHMENT;
    }

    private static boolean isFlipDisabled(Map<Integer, Boolean> explicitFlips, int buffer) {
        return Boolean.FALSE.equals(explicitFlips.get(buffer));
    }
}
