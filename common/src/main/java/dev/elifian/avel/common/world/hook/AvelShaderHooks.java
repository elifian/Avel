//#file-if MC < 26.3
package dev.elifian.avel.common.world.hook;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.elifian.avel.common.debug.AvelGlDebug;
import dev.elifian.avel.common.runtime.host.AvelRuntime;
import dev.elifian.avel.common.runtime.host.AvelWorld;
import dev.elifian.avel.common.runtime.host.AvelWorldFrame;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
//#if MC >= 1.21.1
import dev.elifian.avel.common.runtime.frame.AvelWorldScaler;
//#endif

public final class AvelShaderHooks {
    private static ShaderInstance replacedShader;
    private static VertexFormat boundVertexFormat;
    private static VertexBuffer boundStaticBuffer;
    private static boolean isForeignProgramBound;

    private AvelShaderHooks() {
    }

    public static boolean bindPackProgramInstead(ShaderInstance shader) {
        AvelRuntime runtime = AvelWorld.runtime();
        releaseReplacedShader(runtime);
        if (!AvelWorldFrame.isInFrame()) return false;
        if (!runtime.applyVanillaShader(shader, boundVertexFormat)) {
            runtime.jitterKeptVanillaShader(shader);
            return false;
        }
        replacedShader = shader;
        AvelGlDebug.setReplacedShader(shader);
        isForeignProgramBound = false;
        return true;
    }

    public static void onShaderCleared(ShaderInstance shader) {
        if (shader == replacedShader) releaseReplacedShader(AvelWorld.runtime());
    }

    public static boolean interceptUniformUpload(Uniform uniform) {
        return replacedShader != null && AvelWorld.runtime().interceptVanillaUniform(uniform);
    }

    public static void onVertexBufferBound(VertexBuffer buffer, VertexFormat format, boolean isStatic) {
        boundVertexFormat = format;
        boundStaticBuffer = isStatic ? buffer : null;
    }

    public static void onVertexBufferUnbound() {
        boundStaticBuffer = null;
    }

    public static void onProgramBound() {
        if (replacedShader != null) isForeignProgramBound = true;
    }

    public static void beforeDraw() {
        ShaderInstance shader = replacedShader;
        if (shader == null || isForeignProgramBound) return;
        AvelRuntime runtime = AvelWorld.runtime();
        if (!runtime.vanillaShaderMatches(boundVertexFormat)) {
            bindPackProgramInstead(shader);
            if (replacedShader == null) return;
        }
        runtime.uploadInterceptedUniforms(boundStaticBuffer);
    }

    public static boolean redirectTarget(RenderTarget target) {
        boolean isMainTarget = target == Minecraft.getInstance().getMainRenderTarget();
        return isMainTarget && AvelWorldFrame.isInFrame() && AvelWorld.runtime().redirectMainTarget();
    }

    /** Mods that bind the main target by framebuffer id (Lodestone after its depth copy) bypass {@code bindWrite}. */
    public static boolean redirectFramebuffer(int framebuffer) {
        if (!AvelWorldFrame.isInFrame()) return false;
        return framebuffer == Minecraft.getInstance().getMainRenderTarget().frameBufferId && AvelWorld.runtime().redirectMainTarget();
    }

    public static int sceneDepthFor(RenderTarget target) {
        boolean isMainTarget = target == Minecraft.getInstance().getMainRenderTarget();
        return isMainTarget && AvelWorldFrame.isInFrame() ? AvelWorld.runtime().sceneDepthTexture() : AvelRuntime.NO_SCENE_DEPTH;
    }

    public static void afterDefaultUniforms(ShaderInstance shader) {
        if (AvelWorldFrame.isInFrame()) {
            AvelRuntime runtime = AvelWorld.runtime();
            if (shader.getClass() != ShaderInstance.class) runtime.jitterKeptVanillaShader(shader);
            runtime.fitScreenSizeToTargets(shader);
        }
//#if MC >= 1.21.1
        AvelWorldScaler.get().fitScreenSize(shader);
//#endif
    }

    private static void releaseReplacedShader(AvelRuntime runtime) {
        if (replacedShader != null) {
            replacedShader = null;
            AvelGlDebug.setReplacedShader(null);
            runtime.releaseVanillaShader();
        }
    }

    private static final String[] DEFAULT_SAMPLER_NAMES = new String[12];

    static {
        for (int unit = 0; unit < DEFAULT_SAMPLER_NAMES.length; unit++) DEFAULT_SAMPLER_NAMES[unit] = "Sampler" + unit;
    }

    public static int[] declaredDefaultSamplerUnits(List<String> samplerNames) {
        int[] units = new int[DEFAULT_SAMPLER_NAMES.length];
        int count = 0;
        for (int unit = 0; unit < DEFAULT_SAMPLER_NAMES.length; unit++) {
            if (samplerNames.contains(DEFAULT_SAMPLER_NAMES[unit])) units[count++] = unit;
        }
        return Arrays.copyOf(units, count);
    }

    public static boolean syncDefaultSamplers(ShaderInstance shader, Map<String, Object> samplerMap, int[] declaredUnits) {
        if (shader.getClass() != ShaderInstance.class) {
            for (int unit = 0; unit < DEFAULT_SAMPLER_NAMES.length; unit++) {
                shader.setSampler(DEFAULT_SAMPLER_NAMES[unit], RenderSystem.getShaderTexture(unit));
            }
            return false;
        }
        boolean changed = false;
        for (int unit : declaredUnits) {
            String name = DEFAULT_SAMPLER_NAMES[unit];
            int texture = RenderSystem.getShaderTexture(unit);
            if (!(samplerMap.get(name) instanceof Integer bound && bound == texture)) {
                samplerMap.put(name, texture);
                changed = true;
            }
        }
        return changed;
    }
}
