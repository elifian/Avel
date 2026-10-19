//#file-if MC < 26.3
package dev.elifian.avel.common.mixin.render.client.gl;

import dev.elifian.avel.common.runtime.draw.AvelVanillaShader;
import dev.elifian.avel.common.world.hook.AvelShaderHooks;
import net.minecraft.client.renderer.ShaderInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//#if MC >= 1.21.1
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import java.util.Map;
import org.spongepowered.asm.mixin.Final;
//#endif

@Mixin(ShaderInstance.class)
public abstract class ShaderInstanceMixin implements AvelVanillaShader.Holder {
    private static final int NO_BOUND_PROGRAM = -1;
    //#if MC >= 1.21.1
    @Shadow
    @Final
    private Map<String, Object> samplerMap;

    @Shadow
    public abstract void markDirty();
    //#endif

    @Shadow
    private static int lastProgramId;

    @Unique
    private AvelVanillaShader avel$vanillaShader;

    @Inject(method = "apply", at = @At("HEAD"), cancellable = true)
    private void avel$bindPackProgramInstead(CallbackInfo ci) {
        if (AvelShaderHooks.bindPackProgramInstead((ShaderInstance) (Object) this)) {
            lastProgramId = NO_BOUND_PROGRAM;
            ci.cancel();
        }
    }

    @Inject(method = "clear", at = @At("HEAD"))
    private void avel$releasePackProgram(CallbackInfo ci) {
        AvelShaderHooks.onShaderCleared((ShaderInstance) (Object) this);
    }

    //#if MC >= 1.21.1
    @Inject(method = "setDefaultUniforms", at = @At("HEAD"))
    private void avel$bindDefaultSamplersWithoutGarbage(CallbackInfo ci) {
        if (AvelShaderHooks.syncDefaultSamplers((ShaderInstance) (Object) this, this.samplerMap)) {
            this.markDirty();
        }
    }

    @Inject(method = "setDefaultUniforms", at = @At("TAIL"))
    private void avel$fitScreenSizeToPackTargets(CallbackInfo ci) {
        AvelShaderHooks.afterDefaultUniforms((ShaderInstance) (Object) this);
    }

    @ModifyExpressionValue(method = "setDefaultUniforms", at = @At(value = "CONSTANT", args = "intValue=12"))
    private int avel$skipVanillaSamplerLoop(int samplerCount) {
        return 0;
    }
    //#endif

    @Override
    public AvelVanillaShader avel$vanillaShader() {
        return this.avel$vanillaShader;
    }

    @Override
    public void avel$setVanillaShader(AvelVanillaShader shader) {
        this.avel$vanillaShader = shader;
    }
}
