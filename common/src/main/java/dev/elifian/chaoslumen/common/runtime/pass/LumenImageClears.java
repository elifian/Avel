package dev.elifian.chaoslumen.common.runtime.pass;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBarrier;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBindings;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuComputePass;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipelineDescriptor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuShaderSource;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat;
import dev.elifian.chaoslumen.common.ChaosLumen;
import dev.elifian.chaoslumen.common.glsl.resource.LumenShaderResources;
import dev.elifian.chaoslumen.common.runtime.texture.LumenImage;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

public final class LumenImageClears {
    private static final String CLEAR_SHADER = "runtime/clear_image.csh";
    private static final int WORK_GROUP_SIZE = 8;
    private static final int IMAGE_UNIT = 0;
    private static final int FIRST_MIP_LEVEL = 0;
    private static final boolean IS_WRITABLE = true;
    private static final String PACKED_RGB_WITH_ALPHA = "RGB10_A2";

    private final ChaosGpuExecutor executor;
    private final List<LumenImage> clearedImages;
    private final Consumer<String> problemReporter;
    private final Map<ClearShaderKey, ChaosGpuPipeline> pipelinesByKey = new HashMap<>();
    private final ChaosGpuBindings bindings = new ChaosGpuBindings();

    LumenImageClears(ChaosGpuExecutor executor, List<LumenImage> clearedImages, Consumer<String> problemReporter) {
        this.executor = executor;
        this.clearedImages = List.copyOf(clearedImages);
        this.problemReporter = problemReporter;
    }

    public void clearImages() {
        if (this.clearedImages.isEmpty()) {
            return;
        }
        for (LumenImage image : this.clearedImages) {
            ChaosGpuPipeline pipeline = clearPipeline(image);
            if (pipeline != null) {
                dispatchClear(image, pipeline);
            }
        }
        this.executor.barrier(ChaosGpuBarrier.SHADER_IMAGE_ACCESS | ChaosGpuBarrier.TEXTURE_FETCH);
    }

    void close() {
        for (ChaosGpuPipeline pipeline : this.pipelinesByKey.values()) {
            if (pipeline != null) {
                pipeline.close();
            }
        }
        this.pipelinesByKey.clear();
    }

    private void dispatchClear(LumenImage image, ChaosGpuPipeline pipeline) {
        ChaosGpuTexture texture = image.texture();
        ChaosGpuComputePass pass = this.executor.beginComputePass("lumen clear " + image.name());
        try {
            pass.setPipeline(pipeline);
            pass.bind(this.bindings.clear().image(IMAGE_UNIT, texture, FIRST_MIP_LEVEL, IS_WRITABLE, image.format()));
            pass.dispatch(workGroupsCovering(texture.width()), workGroupsCovering(texture.height()), 1);
        } finally {
            pass.close();
        }
    }

    private ChaosGpuPipeline clearPipeline(LumenImage image) {
        ClearShaderKey key = new ClearShaderKey(image.format(), image.is3D());
        if (this.pipelinesByKey.containsKey(key)) {
            return this.pipelinesByKey.get(key);
        }
        ChaosGpuPipeline pipeline = null;
        if (isImageStoreFormat(image.format())) {
            pipeline = compileClearPipeline(image, key);
        } else {
            this.problemReporter.accept("Image " + image.name() + " has format " + image.format().name()
                    + ", which cannot be cleared as an image");
        }
        this.pipelinesByKey.put(key, pipeline);
        return pipeline;
    }

    private ChaosGpuPipeline compileClearPipeline(LumenImage image, ClearShaderKey key) {
        String label = "lumen clear " + key.label();
        String source = LumenShaderResources.withDefines(LumenShaderResources.load(CLEAR_SHADER), key.defines());
        try {
            return this.executor.createPipeline(ChaosGpuPipelineDescriptor.compute(label,
                    ChaosGpuShaderSource.raw(label, source)));
        } catch (RuntimeException exception) {
            ChaosLumen.LOGGER.error("Cannot build {}", label, exception);
            this.problemReporter.accept("Cannot clear image " + image.name() + ": " + exception.getMessage());
            return null;
        }
    }

    private static boolean isImageStoreFormat(ChaosGpuTextureFormat format) {
        String name = format.name();
        boolean isThreeChannel = name.startsWith("RGB") && !name.startsWith("RGBA")
                && !name.equals(PACKED_RGB_WITH_ALPHA);
        return !isThreeChannel && !format.isDepth();
    }

    private static int workGroupsCovering(int texels) {
        return (texels + WORK_GROUP_SIZE - 1) / WORK_GROUP_SIZE;
    }

    private record ClearShaderKey(ChaosGpuTextureFormat format, boolean is3D) {
        String label() {
            return this.format.name() + (this.is3D ? ":3d" : ":2d");
        }

        Map<String, String> defines() {
            Map<String, String> defines = new HashMap<>();
            defines.put("IMAGE_FORMAT", this.format.name().toLowerCase(Locale.ROOT));
            defines.put("IMAGE_TYPE", imageTypePrefix() + (this.is3D ? "image3D" : "image2D"));
            defines.put("ZERO_VALUE", zeroValue());
            if (this.is3D) {
                defines.put("IMAGE_IS_3D", "1");
            }
            return defines;
        }

        private String imageTypePrefix() {
            if (!this.format.isInteger()) {
                return "";
            }
            return isUnsignedInteger() ? "u" : "i";
        }

        private String zeroValue() {
            if (!this.format.isInteger()) {
                return "vec4(0.0)";
            }
            return isUnsignedInteger() ? "uvec4(0u)" : "ivec4(0)";
        }

        private boolean isUnsignedInteger() {
            return this.format.name().endsWith("UI");
        }
    }
}
