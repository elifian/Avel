package dev.elifian.chaoslumen.common.mixin.render.client;

import dev.elifian.chaoslumen.common.runtime.LumenVanillaShader;
import dev.elifian.chaoslumen.common.world.LumenShaderHooks;
import net.minecraft.client.renderer.ShaderInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//#if MC >= 1.21.1
import java.util.Map;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
//#endif

@Mixin(ShaderInstance.class)
public abstract class ShaderInstanceMixin implements LumenVanillaShader.Holder {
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
    private LumenVanillaShader chaoslumen$vanillaShader;

    @Inject(method = "apply", at = @At("HEAD"), cancellable = true)
    private void chaoslumen$bindPackProgramInstead(CallbackInfo ci) {
        if (LumenShaderHooks.bindPackProgramInstead((ShaderInstance) (Object) this)) {
            lastProgramId = NO_BOUND_PROGRAM;
            ci.cancel();
        }
    }

    @Inject(method = "clear", at = @At("HEAD"))
    private void chaoslumen$releasePackProgram(CallbackInfo ci) {
        LumenShaderHooks.onShaderCleared((ShaderInstance) (Object) this);
    }

    //#if MC >= 1.21.1
    @Inject(method = "setDefaultUniforms", at = @At("HEAD"))
    private void chaoslumen$bindDefaultSamplersWithoutGarbage(CallbackInfo ci) {
        if (LumenShaderHooks.syncDefaultSamplers(this.samplerMap)) {
            this.markDirty();
        }
    }

    @ModifyConstant(method = "setDefaultUniforms", constant = @Constant(intValue = 12))
    private int chaoslumen$skipVanillaSamplerLoop(int samplerCount) {
        return 0;
    }
    //#endif

    @Override
    public LumenVanillaShader chaoslumen$vanillaShader() {
        return this.chaoslumen$vanillaShader;
    }

    @Override
    public void chaoslumen$setVanillaShader(LumenVanillaShader shader) {
        this.chaoslumen$vanillaShader = shader;
    }
}
