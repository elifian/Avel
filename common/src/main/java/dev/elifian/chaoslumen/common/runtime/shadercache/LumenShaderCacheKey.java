package dev.elifian.chaoslumen.common.runtime.shadercache;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipelineDescriptor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuShaderSource;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Map;
import java.util.TreeMap;

public final class LumenShaderCacheKey {
    private static final String DIGEST_ALGORITHM = "SHA-256";
    private static final int ABSENT_STAGE = -1;

    private final MessageDigest digest;

    private LumenShaderCacheKey() {
        try {
            this.digest = MessageDigest.getInstance(DIGEST_ALGORITHM);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    public static String of(ChaosGpuPipelineDescriptor descriptor, String device) {
        LumenShaderCacheKey key = new LumenShaderCacheKey();
        key.addText(device);
        key.addStage(descriptor.compute());
        key.addStage(descriptor.vertex());
        key.addStage(descriptor.geometry());
        key.addStage(descriptor.fragment());
        key.addLocations(descriptor.attributeLocations());
        key.addLocations(descriptor.fragmentOutputs());
        key.addNumber(descriptor.feedbackVaryings().size());
        descriptor.feedbackVaryings().forEach(key::addText);
        return HexFormat.of().formatHex(key.digest.digest());
    }

    private void addStage(ChaosGpuShaderSource stage) {
        if (stage == null) {
            addNumber(ABSENT_STAGE);
        } else {
            addText(stage.text());
        }
    }

    private void addLocations(Map<String, Integer> locations) {
        Map<String, Integer> sortedByName = new TreeMap<>(locations);
        addNumber(sortedByName.size());
        sortedByName.forEach((name, location) -> {
            addText(name);
            addNumber(location);
        });
    }

    private void addText(String text) {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        addNumber(bytes.length);
        this.digest.update(bytes);
    }

    private void addNumber(int number) {
        this.digest.update((byte) (number >>> 24));
        this.digest.update((byte) (number >>> 16));
        this.digest.update((byte) (number >>> 8));
        this.digest.update((byte) number);
    }
}
