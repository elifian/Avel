//#file-if MC < 26.3
package dev.elifian.avel.common.mixin.render.client.gl;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.elifian.avel.common.runtime.coreshader.AvelCoreProgram;
import dev.elifian.avel.common.runtime.draw.AvelVanillaShader;
import dev.elifian.avel.common.world.hook.AvelCoreShaderHooks;
import dev.elifian.avel.common.world.hook.AvelShaderHooks;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceProvider;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//#if MC >= 1.21.1
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import java.util.Map;
//#endif

@Mixin(ShaderInstance.class)
public abstract class ShaderInstanceMixin implements AvelVanillaShader.Holder {
    private static final int NO_BOUND_PROGRAM = -1;

    @Shadow
    private static int lastProgramId;

    @Shadow
    @Final
    private VertexFormat vertexFormat;

    @Shadow
    @Final
    private List<Uniform> uniforms;

    @Shadow
    @Final
    private List<String> samplerNames;

    @Unique
    private AvelVanillaShader avel$vanillaShader;

    @Unique
    private AvelCoreProgram avel$coreShader;

    @WrapOperation(method = {"<init>(Lnet/minecraft/server/packs/resources/ResourceProvider;Lnet/minecraft/resources/ResourceLocation;Lcom/mojang/blaze3d/vertex/VertexFormat;)V", "<init>(Lnet/minecraft/server/packs/resources/ResourceProvider;Ljava/lang/String;Lcom/mojang/blaze3d/vertex/VertexFormat;)V"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/server/packs/resources/ResourceProvider;openAsReader(Lnet/minecraft/resources/ResourceLocation;)Ljava/io/BufferedReader;"))
    private BufferedReader avel$compileAvslCoreShader(ResourceProvider provider, ResourceLocation definition, Operation<BufferedReader> original) throws IOException {
        AvelCoreShaderHooks.Compiled compiled = AvelCoreShaderHooks.compile(provider, definition, this.vertexFormat);
        if (compiled == null) return original.call(provider, definition);
        this.avel$coreShader = compiled.program();
        return new BufferedReader(new StringReader(compiled.definition()));
    }

    @Inject(method = "apply", at = @At("HEAD"), cancellable = true)
    private void avel$bindPackProgramInstead(CallbackInfo ci) {
        if (this.avel$coreShader != null) {
            AvelCoreShaderHooks.applyUniforms((ShaderInstance) (Object) this, this.avel$coreShader);
        }
        if (AvelShaderHooks.bindPackProgramInstead((ShaderInstance) (Object) this)) {
            lastProgramId = NO_BOUND_PROGRAM;
            ci.cancel();
        }
    }

    @Inject(method = "clear", at = @At("HEAD"))
    private void avel$releasePackProgram(CallbackInfo ci) {
        AvelShaderHooks.onShaderCleared((ShaderInstance) (Object) this);
    }

    @Override
    public AvelVanillaShader avel$vanillaShader() {
        return this.avel$vanillaShader;
    }

    @Override
    public void avel$setVanillaShader(AvelVanillaShader shader) {
        this.avel$vanillaShader = shader;
    }

    @Override
    public AvelCoreProgram avel$coreShader() {
        return this.avel$coreShader;
    }

    @Override
    public List<String> avel$declaredBindings() {
        List<String> bindings = new ArrayList<>(this.samplerNames);
        for (Uniform uniform : this.uniforms) bindings.add(uniform.getName());
        return bindings;
    }

    //#if MC >= 1.21.1
    @Shadow
    @Final
    private Map<String, Object> samplerMap;

    @Unique
    private int[] avel$declaredDefaultSamplerUnits;

    @Shadow
    public abstract void markDirty();

    @Inject(method = "setDefaultUniforms", at = @At("HEAD"))
    private void avel$bindDefaultSamplersWithoutGarbage(CallbackInfo ci) {
        if (this.avel$declaredDefaultSamplerUnits == null) {
            this.avel$declaredDefaultSamplerUnits = AvelShaderHooks.declaredDefaultSamplerUnits(this.samplerNames);
        }
        if (AvelShaderHooks.syncDefaultSamplers((ShaderInstance) (Object) this, this.samplerMap, this.avel$declaredDefaultSamplerUnits)) {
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
}
