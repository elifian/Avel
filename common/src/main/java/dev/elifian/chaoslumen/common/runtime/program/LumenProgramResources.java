package dev.elifian.chaoslumen.common.runtime.program;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBindings;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPass;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.chaoslumen.common.mixin.render.client.texture.LightTextureAccessor;
import dev.elifian.chaoslumen.common.runtime.effect.LumenScreenCopy;
import dev.elifian.chaoslumen.common.runtime.effect.LumenSkyOverride;
import dev.elifian.chaoslumen.common.runtime.frame.LumenFrameState;
import dev.elifian.chaoslumen.common.runtime.program.LumenSamplerSource.CallerBound;
import dev.elifian.chaoslumen.common.runtime.program.LumenSamplerSource.ColorBuffer;
import dev.elifian.chaoslumen.common.runtime.program.LumenSamplerSource.CustomTexture;
import dev.elifian.chaoslumen.common.runtime.program.LumenSamplerSource.DepthBuffer;
import dev.elifian.chaoslumen.common.runtime.program.LumenSamplerSource.Fixed;
import dev.elifian.chaoslumen.common.runtime.program.LumenSamplerSource.ModTarget;
import dev.elifian.chaoslumen.common.runtime.program.LumenSamplerSource.ProviderBuffer;
import dev.elifian.chaoslumen.common.runtime.program.LumenSamplerSource.ProviderTexture;
import dev.elifian.chaoslumen.common.runtime.program.LumenSamplerSource.SampledImage;
import dev.elifian.chaoslumen.common.runtime.program.LumenSamplerSource.SceneDepth;
import dev.elifian.chaoslumen.common.runtime.program.LumenSamplerSource.ShaderTexture;
import dev.elifian.chaoslumen.common.runtime.program.LumenSamplerSource.ShadowColor;
import dev.elifian.chaoslumen.common.runtime.program.LumenSamplerSource.ShadowDepth;
import dev.elifian.chaoslumen.common.runtime.program.LumenSamplerSource.ShadowHardwareDepth;
import dev.elifian.chaoslumen.common.runtime.program.LumenSamplerSource.TextureShape;
import dev.elifian.chaoslumen.common.runtime.program.LumenSamplerSource.WritableImage;
import dev.elifian.chaoslumen.common.runtime.texture.LumenImage;
import dev.elifian.chaoslumen.common.runtime.texture.LumenPbrTextures;
import dev.elifian.chaoslumen.common.runtime.texture.LumenStorageBuffers;
import dev.elifian.chaoslumen.common.runtime.texture.target.LumenTargets;
import dev.elifian.chaoslumen.common.runtime.uniform.LumenCustomUniforms;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;

public final class LumenProgramResources {
    private static final int FIRST_MIP_LEVEL = 0;
    private static final boolean IS_WRITABLE = true;

    private final ChaosGpuExecutor executor;
    private final LumenTargets targets;
    private final LumenPbrTextures pbrTextures;
    private final LumenCustomUniforms customUniforms;
    private final LumenStorageBuffers storageBuffers;
    private final LumenUniformBlocks uniformBlocks;
    private final LumenFrameState frameState;
    private final LumenSkyOverride skyOverride;
    private final LumenScreenCopy screenCopy;
    private final LumenSamplerResolver samplerResolver;
    private final ChaosGpuBindings bindings = new ChaosGpuBindings();
    private int nextTextureUnit;
    private int nextImageUnit;
    private int colorBuffersWrittenInChain;

    public LumenProgramResources(ChaosGpuExecutor executor, LumenTargets targets, LumenPbrTextures pbrTextures,
            LumenCustomUniforms customUniforms, LumenStorageBuffers storageBuffers, LumenUniformBlocks uniformBlocks,
            LumenFrameState frameState, LumenSkyOverride skyOverride, LumenScreenCopy screenCopy) {
        this.executor = executor;
        this.targets = targets;
        this.pbrTextures = pbrTextures;
        this.customUniforms = customUniforms;
        this.storageBuffers = storageBuffers;
        this.uniformBlocks = uniformBlocks;
        this.frameState = frameState;
        this.skyOverride = skyOverride;
        this.screenCopy = screenCopy;
        this.samplerResolver = new LumenSamplerResolver(targets, customUniforms);
    }

    public void bind(ChaosGpuPass pass, LumenProgram program, LumenProgram.Variant variant) {
        bindSamplersAndStorage(pass, program, variant);
        this.uniformBlocks.bindTo(pass, variant.usesCustomBlock());
    }

    public void bindForAsync(ChaosGpuPass pass, LumenProgram program, LumenProgram.Variant variant) {
        bindSamplersAndStorage(pass, program, variant);
        this.uniformBlocks.bindCopiesTo(pass, program.stem(), variant.usesCustomBlock());
    }

    public boolean bindsOnlyImages(LumenProgram program, LumenProgram.Variant variant) {
        List<LumenSamplerSource> sources = this.samplerResolver.sources(program, variant,
                this.colorBuffersWrittenInChain, this.frameState.isBindingForeignGeometry());
        List<LumenProgram.SamplerUniform> samplers = variant.samplerUniforms();
        for (int i = 0; i < samplers.size(); i++) {
            LumenSamplerSource source = sources.get(i);
            boolean isImage = source instanceof WritableImage || source instanceof SampledImage;
            if (samplers.get(i).isActive() && !isImage) {
                return false;
            }
        }
        return true;
    }

    private void bindSamplersAndStorage(ChaosGpuPass pass, LumenProgram program, LumenProgram.Variant variant) {
        bindSamplers(pass, variant, this.samplerResolver.sources(program, variant, this.colorBuffersWrittenInChain,
                this.frameState.isBindingForeignGeometry()));
        if (this.storageBuffers != null) {
            this.storageBuffers.bind(this.bindings);
        }
        pass.bind(this.bindings);
    }

    public void markColorBufferWritten(int buffer) {
        this.colorBuffersWrittenInChain |= 1 << buffer;
    }

    public void forgetWrittenColorBuffers() {
        this.colorBuffersWrittenInChain = 0;
    }

    private void bindSamplers(ChaosGpuPass pass, LumenProgram.Variant variant, List<LumenSamplerSource> sources) {
        this.bindings.clear();
        this.nextTextureUnit = 0;
        this.nextImageUnit = 0;
        List<LumenProgram.SamplerUniform> samplers = variant.samplerUniforms();
        for (int i = 0; i < samplers.size(); i++) {
            LumenProgram.SamplerUniform sampler = samplers.get(i);
            LumenSamplerSource source = sources.get(i);
            if (!sampler.isActive() || source == CallerBound.CHAOSLIB) {
                continue;
            }
            int unit = bindSampler(source, sampler.binding());
            if (variant.replaceSamplerUnit(i, unit)) {
                pass.uniformInt(sampler.location(), unit);
            }
        }
    }

    private int bindSampler(LumenSamplerSource source, int binding) {
        if (source instanceof WritableImage writable) {
            return bindWritableImage(writable.image(), binding);
        }
        if (source instanceof ProviderBuffer providerBuffer) {
            return bindProviderBuffer(providerBuffer.samplerName(), binding);
        }
        int unit = textureUnit(binding);
        ChaosGpuTexture texture = sampledTexture(source);
        switch (textureShape(source)) {
            case ONE_DIMENSIONAL -> this.bindings.texture1D(unit, texture);
            case THREE_DIMENSIONAL -> this.bindings.texture3D(unit, texture);
            case TWO_DIMENSIONAL -> this.bindings.texture2D(unit, texture);
        }
        return unit;
    }

    private int textureUnit(int binding) {
        return binding == LumenProgram.SamplerUniform.NO_BINDING ? this.nextTextureUnit++ : binding;
    }

    private int bindWritableImage(LumenImage image, int binding) {
        int imageUnit = binding == LumenProgram.SamplerUniform.NO_BINDING ? this.nextImageUnit++ : binding;
        this.bindings.image(imageUnit, image.texture(), FIRST_MIP_LEVEL, IS_WRITABLE, image.format());
        return imageUnit;
    }

    private int bindProviderBuffer(String samplerName, int binding) {
        int unit = textureUnit(binding);
        int textureId = this.customUniforms.samplerTexture(samplerName);
        if (textureId > 0) {
            this.bindings.textureBuffer(unit, this.targets.minecraftTexture(textureId));
        }
        return unit;
    }

    private static TextureShape textureShape(LumenSamplerSource source) {
        if (source instanceof CustomTexture custom) {
            return custom.shape();
        }
        if (source instanceof SampledImage sampled && sampled.image().is3D()) {
            return TextureShape.THREE_DIMENSIONAL;
        }
        return TextureShape.TWO_DIMENSIONAL;
    }

    private ChaosGpuTexture sampledTexture(LumenSamplerSource source) {
        if (source instanceof Fixed fixed) {
            return fixedTexture(fixed);
        }
        if (source instanceof ColorBuffer color) {
            return this.targets.colorBuffer(color.index()).readTexture();
        }
        if (source instanceof DepthBuffer depth) {
            return depthTextureOrWhite(depth.index());
        }
        if (source instanceof SceneDepth scene) {
            ChaosGpuTexture merged = this.targets.mergedSceneDepth(scene.index());
            return merged != null ? merged : depthTextureOrWhite(scene.index());
        }
        if (source instanceof ShadowDepth shadow) {
            return this.targets.shadowDepthTexture(shadow.index());
        }
        if (source instanceof ShadowHardwareDepth shadow) {
            return this.targets.shadowHardwareDepthTexture(shadow.index());
        }
        if (source instanceof ShadowColor shadow) {
            return this.targets.shadowColorTexture(shadow.index());
        }
        if (source instanceof ShaderTexture shaderTexture) {
            return this.targets.minecraftTexture(RenderSystem.getShaderTexture(shaderTexture.index()));
        }
        return declaredTexture(source);
    }

    private ChaosGpuTexture declaredTexture(LumenSamplerSource source) {
        if (source instanceof SampledImage sampled) {
            return sampled.image().texture();
        }
        if (source instanceof CustomTexture custom) {
            return custom.texture();
        }
        if (source instanceof ProviderTexture provider) {
            return this.targets.minecraftTexture(this.customUniforms.samplerTexture(provider.samplerName()));
        }
        if (source instanceof ModTarget modTarget) {
            return this.targets.modTarget(modTarget.name());
        }
        return this.targets.blackTexture();
    }

    private ChaosGpuTexture depthTextureOrWhite(int index) {
        ChaosGpuTexture depth = this.targets.depthTexture(index);
        return depth == null ? this.targets.whiteTexture() : depth;
    }

    private ChaosGpuTexture fixedTexture(Fixed fixed) {
        return switch (fixed) {
            case ALBEDO -> albedoTexture();
            case LIGHTMAP -> lightmapTexture();
            case NORMALS -> this.frameState.isBindingForeignGeometry()
                    ? this.targets.defaultNormalsTexture()
                    : this.pbrTextures.normals(albedoTextureId());
            case SPECULAR -> this.frameState.isBindingForeignGeometry()
                    ? this.targets.blackTexture()
                    : this.pbrTextures.specular(albedoTextureId());
            case NOISE -> this.targets.noiseTexture();
            case SKY_OVERRIDE -> this.skyOverride.sampledTexture();
            case SCREEN -> this.screenCopy.sampledTexture();
            case GEOMETRY_DEPTH -> this.targets.drawnGeometryDepth();
            case GEOMETRY_OPAQUE_DEPTH -> this.targets.drawnGeometryOpaqueDepth();
            case BLACK -> this.targets.blackTexture();
        };
    }

    private ChaosGpuTexture lightmapTexture() {
        LightTexture lightTexture = Minecraft.getInstance().gameRenderer.lightTexture();
        return this.targets.minecraftTexture(((LightTextureAccessor) lightTexture).chaoslumen$lightTexture().getId());
    }

    private ChaosGpuTexture albedoTexture() {
        if (this.frameState.isBindingVanillaShader()) {
            return this.frameState.isVanillaShaderTextured()
                    ? this.targets.minecraftTexture(RenderSystem.getShaderTexture(0)) : this.targets.whiteTexture();
        }
        if (this.frameState.isBindingForeignGeometry()) {
            return this.frameState.isForeignSurfaceDetail() ? this.targets.surfaceDetailTexture()
                    : this.targets.whiteTexture();
        }
        return this.executor.minecraftTexture(TextureAtlas.LOCATION_BLOCKS);
    }

    private int albedoTextureId() {
        if (this.frameState.isBindingVanillaShader()) {
            return RenderSystem.getShaderTexture(0);
        }
        return Minecraft.getInstance().getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS).getId();
    }
}
