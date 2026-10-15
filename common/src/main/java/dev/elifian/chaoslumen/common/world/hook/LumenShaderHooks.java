package dev.elifian.chaoslumen.common.world.hook;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.elifian.chaoslumen.common.world.LumenRuntime;
import dev.elifian.chaoslumen.common.world.LumenWorld;
import java.util.Map;
import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;

public final class LumenShaderHooks {
    public static final int NO_SCENE_DEPTH = 0;
    private static ShaderInstance replacedShader;
    private static VertexFormat boundVertexFormat;
    private static VertexBuffer boundStaticBuffer;
    private static boolean isForeignProgramBound;

    private LumenShaderHooks() {
    }

    public static boolean bindPackProgramInstead(ShaderInstance shader) {
        LumenRuntime runtime = LumenWorld.runtime();
        releaseReplacedShader(runtime);
        if (!LumenFrameHooks.isInFrame()) {
            return false;
        }
        if (!runtime.applyVanillaShader(shader)) {
            runtime.jitterKeptVanillaShader(shader);
            return false;
        }
        replacedShader = shader;
        isForeignProgramBound = false;
        return true;
    }

    public static String replacedShaderName() {
        ShaderInstance shader = replacedShader;
        return shader == null ? null : shader.getName();
    }

    public static void onShaderCleared(ShaderInstance shader) {
        if (shader == replacedShader) {
            releaseReplacedShader(LumenWorld.runtime());
        }
    }

    public static boolean interceptUniformUpload(Uniform uniform) {
        return replacedShader != null && LumenWorld.runtime().interceptVanillaUniform(uniform);
    }

    public static void onVertexBufferBound(VertexBuffer buffer, VertexFormat format, boolean isStatic) {
        boundVertexFormat = format;
        boundStaticBuffer = isStatic ? buffer : null;
    }

    public static void onVertexBufferUnbound() {
        boundStaticBuffer = null;
    }

    public static VertexFormat boundVertexFormat() {
        return boundVertexFormat;
    }

    public static void onProgramBound() {
        if (replacedShader != null) {
            isForeignProgramBound = true;
        }
    }

    public static void beforeDraw() {
        ShaderInstance shader = replacedShader;
        if (shader == null || isForeignProgramBound) {
            return;
        }
        LumenRuntime runtime = LumenWorld.runtime();
        if (!runtime.vanillaShaderMatches(boundVertexFormat)) {
            bindPackProgramInstead(shader);
            if (replacedShader == null) {
                return;
            }
        }
        runtime.uploadInterceptedUniforms(boundStaticBuffer);
    }

    public static void onTargetBound(RenderTarget target) {
        boolean isMainTarget = target == Minecraft.getInstance().getMainRenderTarget();
        if (isMainTarget && LumenFrameHooks.isInFrame()) {
            LumenWorld.runtime().redirectMainTarget();
        }
    }

    public static int sceneDepthFor(RenderTarget target) {
        boolean isMainTarget = target == Minecraft.getInstance().getMainRenderTarget();
        return isMainTarget && LumenFrameHooks.isInFrame() ? LumenWorld.runtime().sceneDepthTexture() : NO_SCENE_DEPTH;
    }

    public static void afterDefaultUniforms(ShaderInstance shader) {
        if (LumenFrameHooks.isInFrame()) {
            LumenRuntime runtime = LumenWorld.runtime();
            if (shader.getClass() != ShaderInstance.class) {
                runtime.jitterKeptVanillaShader(shader);
            }
            runtime.fitScreenSizeToTargets(shader);
        }
    }

    private static void releaseReplacedShader(LumenRuntime runtime) {
        if (replacedShader != null) {
            replacedShader = null;
            runtime.releaseVanillaShader();
        }
    }

    private static final String[] DEFAULT_SAMPLER_NAMES = new String[12];

    static {
        for (int unit = 0; unit < DEFAULT_SAMPLER_NAMES.length; unit++) {
            DEFAULT_SAMPLER_NAMES[unit] = "Sampler" + unit;
        }
    }

    public static boolean syncDefaultSamplers(ShaderInstance shader, Map<String, Object> samplerMap) {
        boolean overridesSetSampler = shader.getClass() != ShaderInstance.class;
        boolean changed = false;
        for (int unit = 0; unit < DEFAULT_SAMPLER_NAMES.length; unit++) {
            String name = DEFAULT_SAMPLER_NAMES[unit];
            int texture = RenderSystem.getShaderTexture(unit);
            if (overridesSetSampler) {
                shader.setSampler(name, texture);
            } else if (!(samplerMap.get(name) instanceof Integer bound && bound == texture)) {
                samplerMap.put(name, texture);
                changed = true;
            }
        }
        return changed;
    }
}
