package dev.elifian.avel.common.gui.menu;

import com.mojang.blaze3d.platform.NativeImage;
import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.AvelShaderResources;
import dev.elifian.avel.common.api.menu.AvelMenuLayer;
import dev.elifian.avel.common.pack.load.manifest.AvelMenuLayers;
import dev.elifian.avel.common.runtime.program.AvelPipelineBuild;
import dev.elifian.avel.common.runtime.texture.AvelPackTextures;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpu;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBindings;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBlend;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuCompare;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuHostState;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipelineDescriptor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderPass;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderState;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderTarget;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuSampler;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuShaderSource;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.resources.Resource;
import org.jetbrains.annotations.Nullable;

final class AvelMenuGpuLayers {
    private static final String VERTEX_SHADER = "runtime/menu/layer.vsh";
    private static final String COMPOSITE_SHADER = "runtime/menu/layer.fsh";
    private static final long UNUSED_RELEASE_MILLIS = 30_000L;
    private static final int SOURCE_UNIT = 0;
    private static final int SINGLE_LEVEL = 1;
    private static final int BLEND_ALPHA = 0;
    private static final int BLEND_ADD = 1;
    private static final int BLEND_MULTIPLY = 2;
    private static final int WHITE = 0xFFFFFFFF;
    private static final ChaosGpuBlend ADD = new ChaosGpuBlend(ChaosGpuBlend.Factor.ONE, ChaosGpuBlend.Factor.ONE, ChaosGpuBlend.Factor.ZERO, ChaosGpuBlend.Factor.ONE);
    private static final ChaosGpuBlend MULTIPLY = new ChaosGpuBlend(ChaosGpuBlend.Factor.DST_COLOR, ChaosGpuBlend.Factor.ZERO, ChaosGpuBlend.Factor.ZERO, ChaosGpuBlend.Factor.ONE);

    private final ChaosGpuBindings bindings = new ChaosGpuBindings();
    private final ChaosGpuHostState hostState = new ChaosGpuHostState();
    private final ChaosGpuRenderState state = ChaosGpuRenderState.create()
            .depthWrite(false)
            .colorWrite(true)
            .depthTest(ChaosGpuCompare.ALWAYS)
            .cullMode(ChaosGpuRenderState.CullMode.NONE)
            .noScissor();
    private final Map<String, Used<ShaderLayer>> shaders = new HashMap<>();
    private final Map<AvelMenuLayer, Used<Image>> images = new IdentityHashMap<>();
    private final Set<String> failedShaders = new HashSet<>();
    private final Map<String, AvelPipelineBuild> builds = new HashMap<>();
    private final Set<AvelMenuLayer> failedImages = Collections.newSetFromMap(new IdentityHashMap<>());
    private ChaosGpuExecutor executor;
    private String vertexSource;
    private ChaosGpuPipeline composite;
    private ChaosGpuTexture shaderOutput;
    private ChaosGpuRenderTarget shaderTarget;

    void draw(AvelMenuLayer layer, float opacity, AvelMenuFrame frame) {
        if (!this.prepare()) return;
        switch (layer.kind()) {
            case COLOR -> this.composite(layer, opacity, frame, null, 0.0f, 0.0f, 0.0f, 0.0f);
            case TEXTURE -> this.drawTexture(layer, opacity, frame);
            case SHADER -> this.drawShader(layer, opacity, frame);
            default -> throw new IllegalArgumentException("Not a GPU layer: " + layer.kind());
        }
    }

    void releaseUnused(long nowMillis) {
        Iterator<Used<ShaderLayer>> pipelines = this.shaders.values().iterator();
        while (pipelines.hasNext()) {
            Used<ShaderLayer> used = pipelines.next();
            if (nowMillis - used.lastUsedMillis > UNUSED_RELEASE_MILLIS) {
                used.value.pipeline().close();
                pipelines.remove();
            }
        }
        Iterator<Used<Image>> textures = this.images.values().iterator();
        while (textures.hasNext()) {
            Used<Image> used = textures.next();
            if (nowMillis - used.lastUsedMillis > UNUSED_RELEASE_MILLIS) {
                used.value.texture().close();
                textures.remove();
            }
        }
    }

    private boolean prepare() {
        ChaosGpuExecutor current = ChaosGpu.executor();
        if (current != this.executor) {
            this.executor = current;
            this.shaders.clear();
            this.images.clear();
            for (AvelPipelineBuild build : this.builds.values()) build.cancel();
            this.builds.clear();
            this.composite = null;
            this.shaderOutput = null;
            this.shaderTarget = null;
        }
        if (this.composite == null && !this.failedShaders.contains(COMPOSITE_SHADER)) {
            if (this.vertexSource == null) this.vertexSource = AvelShaderResources.load(VERTEX_SHADER);
            this.composite = this.pipeline(COMPOSITE_SHADER, COMPOSITE_SHADER, () -> AvelShaderResources.load(COMPOSITE_SHADER));
        }
        return this.composite != null;
    }

    private void drawTexture(AvelMenuLayer layer, float opacity, AvelMenuFrame frame) {
        Image image = this.image(layer, frame.nowMillis());
        if (image == null) return;
        float scaleX;
        float scaleY;
        switch (layer.fit()) {
            case COVER -> {
                float cover = Math.max((float) frame.width() / image.width, (float) frame.height() / image.height);
                scaleX = frame.width() / cover / image.width;
                scaleY = frame.height() / cover / image.height;
            }
            case TILE -> {
                scaleX = frame.width() / (image.width * frame.guiScale());
                scaleY = frame.height() / (image.height * frame.guiScale());
            }
            default -> {
                scaleX = 1.0f;
                scaleY = 1.0f;
            }
        }
        float offsetX = layer.fit() == AvelMenuLayer.Fit.TILE ? 0.0f : 0.5f - 0.5f * scaleX;
        float offsetY = layer.fit() == AvelMenuLayer.Fit.TILE ? scaleY : 0.5f + 0.5f * scaleY;
        this.composite(layer, opacity, frame, image.texture, scaleX, -scaleY, offsetX, offsetY);
    }

    private void drawShader(AvelMenuLayer layer, float opacity, AvelMenuFrame frame) {
        Used<ShaderLayer> used = this.shaders.get(layer.shaderSource());
        if (used == null) {
            if (this.failedShaders.contains(layer.shaderSource())) return;
            ChaosGpuPipeline pipeline = this.pipeline(layer.label(), layer.shaderSource(), layer::shaderSource);
            if (pipeline == null) return;
            used = new Used<>(new ShaderLayer(pipeline, optionUniforms(pipeline, layer.shaderSource(), AvelMenuLayers.OPTION_PREFIX), optionUniforms(pipeline, layer.shaderSource(), AvelMenuLayers.HOVER_PREFIX)));
            this.shaders.put(layer.shaderSource(), used);
        }
        used.lastUsedMillis = frame.nowMillis();
        ChaosGpuPipeline pipeline = used.value.pipeline();
        this.ensureShaderTarget(frame.width(), frame.height());
        this.executor.captureHostState(this.hostState, ChaosGpuHostState.ALL);
        ChaosGpuRenderPass pass = this.executor.beginRenderPass("avel menu " + layer.label());
        //#if MC < 26.3
        pass.retainRenderTarget();
        //#endif
        try {
            pass.setPipeline(pipeline);
            pass.setRenderTarget(this.shaderTarget);
            pass.setRenderState(this.clipped(frame).blend(ChaosGpuBlend.OFF).viewport(0, 0, frame.width(), frame.height()));
            pass.uniformFloat(pipeline.uniform("menuTime"), frame.seconds());
            pass.uniformFloat2(pipeline.uniform("menuResolution"), frame.width(), frame.height());
            pass.uniformFloat2(pipeline.uniform("menuMouse"), frame.mouseX(), frame.mouseY());
            int accent = frame.accentArgb();
            pass.uniformFloat4(pipeline.uniform("menuAccent"), channel(accent, 16), channel(accent, 8), channel(accent, 0), channel(accent, 24));
            for (OptionUniform option : used.value.options()) {
                pass.uniformFloat(option.location(), (float) frame.optionNumbers().applyAsDouble(option.name()));
            }
            for (OptionUniform hover : used.value.hovers()) {
                pass.uniformFloat(hover.location(), (float) frame.optionHovers().applyAsDouble(hover.name()));
            }
            pass.drawFullscreen();
        } finally {
            pass.close();
            this.executor.restoreHostState(this.hostState);
        }
        this.composite(layer, opacity, frame, this.shaderOutput, 1.0f, 1.0f, 0.0f, 0.0f);
    }

    /** Draws texture unblended into a rectangle of the main target, in pixels from its bottom left corner. */
    void drawPreview(ChaosGpuTexture texture, int x, int y, int width, int height) {
        if (!this.prepare()) return;
        ChaosGpuRenderState state = this.state.noScissor().blend(ChaosGpuBlend.OFF).viewport(x, y, width, height);
        this.composite("avel texture preview", state, texture, WHITE, WHITE, 1.0f, 1.0f, 0.0f, 0.0f, 1.0f, BLEND_ALPHA);
    }

    private void composite(AvelMenuLayer layer, float opacity, AvelMenuFrame frame, ChaosGpuTexture source, float scaleX, float scaleY, float offsetX, float offsetY) {
        int top = source == null ? layer.topArgb() : WHITE;
        int bottom = source == null ? layer.bottomArgb() : WHITE;
        ChaosGpuRenderState state = this.clipped(frame).blend(blend(layer.blend())).viewport(0, 0, frame.width(), frame.height());
        this.composite("avel menu composite " + layer.label(), state, source, top, bottom, scaleX, scaleY, offsetX, offsetY, opacity, blendMode(layer.blend()));
    }

    private void composite(String label, ChaosGpuRenderState state, ChaosGpuTexture source, int top, int bottom, float scaleX, float scaleY, float offsetX, float offsetY, float opacity, int blendMode) {
        ChaosGpuPipeline pipeline = this.composite;
        this.executor.captureHostState(this.hostState, ChaosGpuHostState.ALL);
        ChaosGpuRenderPass pass = this.executor.beginRenderPass(label);
        //#if MC < 26.3
        pass.retainRenderTarget();
        //#endif
        try {
            pass.setPipeline(pipeline);
            pass.setRenderTarget(this.executor.mainRenderTarget());
            pass.setRenderState(state);
            if (source != null) {
                pass.bind(this.bindings.clear().texture2D(SOURCE_UNIT, source));
                pass.uniformInt(pipeline.uniform("menuSource"), SOURCE_UNIT);
            }
            pass.uniformInt(pipeline.uniform("menuSampled"), source == null ? 0 : 1);
            pass.uniformFloat4(pipeline.uniform("menuTop"), channel(top, 16), channel(top, 8), channel(top, 0), channel(top, 24));
            pass.uniformFloat4(pipeline.uniform("menuBottom"), channel(bottom, 16), channel(bottom, 8), channel(bottom, 0), channel(bottom, 24));
            pass.uniformFloat4(pipeline.uniform("menuUv"), scaleX, scaleY, offsetX, offsetY);
            pass.uniformFloat(pipeline.uniform("menuOpacity"), opacity);
            pass.uniformInt(pipeline.uniform("menuBlend"), blendMode);
            pass.drawFullscreen();
        } finally {
            pass.close();
            this.executor.restoreHostState(this.hostState);
        }
    }

    private ChaosGpuRenderState clipped(AvelMenuFrame frame) {
        if (frame.clipWidth() < frame.width()) return this.state.scissor(0, 0, frame.clipWidth(), frame.height());
        return this.state.noScissor();
    }

    private Image image(AvelMenuLayer layer, long nowMillis) {
        Used<Image> used = this.images.get(layer);
        if (used == null) {
            if (this.failedImages.contains(layer)) return null;
            Image image = this.upload(layer);
            if (image == null) return null;
            used = new Used<>(image);
            this.images.put(layer, used);
        }
        used.lastUsedMillis = nowMillis;
        return used.value;
    }

    private Image upload(AvelMenuLayer layer) {
        try (InputStream stream = this.open(layer); NativeImage decoded = NativeImage.read(stream)) {
            int width = decoded.getWidth();
            int height = decoded.getHeight();
            ChaosGpuTexture texture = this.executor.createTexture2D("avel menu " + layer.label(), ChaosGpuTextureFormat.RGBA8, width, height, SINGLE_LEVEL);
            this.executor.writeTexture2D(texture, 0, 0, width, height, ChaosGpuTextureFormat.RGBA8, AvelPackTextures.rgbaPixels(decoded));
            boolean isTiled = layer.fit() == AvelMenuLayer.Fit.TILE;
            this.executor.setSampler(texture, isTiled ? ChaosGpuSampler.NEAREST_REPEAT : ChaosGpuSampler.LINEAR_CLAMP);
            return new Image(texture, decoded.getWidth(), decoded.getHeight());
        } catch (IOException | RuntimeException exception) {
            this.failedImages.add(layer);
            Avel.LOGGER.error("Cannot load menu image {}", layer.label(), exception);
            return null;
        }
    }

    private InputStream open(AvelMenuLayer layer) throws IOException {
        if (layer.texture() == null) return new ByteArrayInputStream(layer.image());
        Optional<Resource> resource = Minecraft.getInstance().getResourceManager().getResource(layer.texture());
        if (resource.isEmpty()) throw new IOException("missing resource " + layer.texture());
        return resource.get().open();
    }

    /** The pipeline of a fragment shader once it has linked; null while it builds, the layer draws nothing until then. */
    private @Nullable ChaosGpuPipeline pipeline(String label, String failureKey, Supplier<String> fragmentSource) {
        AvelPipelineBuild build = this.builds.get(failureKey);
        if (build == null) {
            build = new AvelPipelineBuild(this.executor, ChaosGpuPipelineDescriptor.draw("avel menu " + label, ChaosGpuShaderSource.raw("avel menu vertex", this.vertexSource), ChaosGpuShaderSource.raw(label, fragmentSource.get())));
            this.builds.put(failureKey, build);
        }
        if (!build.isReady()) return null;
        this.builds.remove(failureKey);
        try {
            return build.finish()[0];
        } catch (RuntimeException exception) {
            this.failedShaders.add(failureKey);
            Avel.LOGGER.error("Cannot compile menu shader {}: {}", label, AvelMenuLayers.annotate(String.valueOf(exception.getMessage()), fragmentSource.get()), exception);
            return null;
        }
    }

    private void ensureShaderTarget(int width, int height) {
        if (this.shaderOutput != null && this.shaderOutput.width() == width && this.shaderOutput.height() == height) {
            return;
        }
        if (this.shaderOutput != null) {
            this.shaderTarget.close();
            this.shaderOutput.close();
        }
        this.shaderOutput = this.executor.createTexture2D("avel menu shader output", ChaosGpuTextureFormat.RGBA8, width, height, SINGLE_LEVEL);
        this.executor.setSampler(this.shaderOutput, ChaosGpuSampler.NEAREST_CLAMP);
        this.shaderTarget = this.executor.createRenderTarget("avel menu shader output", new ChaosGpuTexture[] {this.shaderOutput}, null);
    }

    private static ChaosGpuBlend blend(AvelMenuLayer.Blend blend) {
        return switch (blend) {
            case ALPHA -> ChaosGpuBlend.ALPHA;
            case ADD -> ADD;
            case MULTIPLY -> MULTIPLY;
        };
    }

    private static int blendMode(AvelMenuLayer.Blend blend) {
        return switch (blend) {
            case ALPHA -> BLEND_ALPHA;
            case ADD -> BLEND_ADD;
            case MULTIPLY -> BLEND_MULTIPLY;
        };
    }

    private static List<OptionUniform> optionUniforms(ChaosGpuPipeline pipeline, String source, String prefix) {
        List<OptionUniform> options = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        Matcher matcher = Pattern.compile("\\b" + prefix + "(\\w+)").matcher(source);
        while (matcher.find()) {
            String name = matcher.group(1);
            if (seen.add(name)) options.add(new OptionUniform(name, pipeline.uniform(prefix + name)));
        }
        return options;
    }

    private static float channel(int argb, int shift) {
        return (argb >>> shift & 0xFF) / 255.0f;
    }

    private record Image(ChaosGpuTexture texture, int width, int height) {
    }

    private record ShaderLayer(ChaosGpuPipeline pipeline, List<OptionUniform> options, List<OptionUniform> hovers) {
    }

    private record OptionUniform(String name, int location) {
    }

    private static final class Used<T> {
        final T value;
        long lastUsedMillis;

        Used(T value) {
            this.value = value;
        }
    }
}
