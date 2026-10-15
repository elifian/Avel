package dev.elifian.chaoslumen.common.mixin.render.client.geometry;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.elifian.chaoslumen.common.world.render.LumenParticleQueues;
import dev.elifian.chaoslumen.common.world.render.LumenParticles;
import java.util.Map;
import java.util.Queue;
//#if MC >= 1.21.1
import java.util.function.Predicate;
//#endif
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.particle.ParticleRenderType;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Group;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ParticleEngine.class)
public abstract class ParticleEngineMixin implements LumenParticleQueues {
//#if MC >= 1.21.1
    private static final String VANILLA_RENDER =
            "render(Lnet/minecraft/client/renderer/LightTexture;Lnet/minecraft/client/Camera;F)V";
    private static final String LOADER_RENDER =
            "render(Lnet/minecraft/client/renderer/LightTexture;Lnet/minecraft/client/Camera;"
            + "FLnet/minecraft/client/renderer/culling/Frustum;Ljava/util/function/Predicate;)V";
//#else
    //$$ private static final String VANILLA_RENDER =
            //$$ "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/"
            //$$ + "MultiBufferSource$BufferSource;Lnet/minecraft/client/renderer/LightTexture;"
            //$$ + "Lnet/minecraft/client/Camera;F)V";
    //$$ private static final String LOADER_RENDER =
            //$$ "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/"
            //$$ + "MultiBufferSource$BufferSource;Lnet/minecraft/client/renderer/LightTexture;"
            //$$ + "Lnet/minecraft/client/Camera;FLnet/minecraft/client/renderer/culling/Frustum;)V";
//#endif
    private static final String MAP_GET = "Ljava/util/Map;get(Ljava/lang/Object;)Ljava/lang/Object;";

    @Shadow
    @Final
    private Map<ParticleRenderType, Queue<Particle>> particles;

    @Override
    public Map<ParticleRenderType, Queue<Particle>> chaoslumen$particlesByRenderType() {
        return this.particles;
    }

    @Group(name = "chaoslumen$selectParticleQueue", min = 1)
    @WrapOperation(method = VANILLA_RENDER, at = @At(value = "INVOKE", target = MAP_GET), require = 0)
    private Object chaoslumen$selectParticleQueue(Map<?, ?> queues, Object renderType, Operation<Object> original) {
        return LumenParticles.shouldDrawQueue(renderType)
                ? LumenParticles.beginQueue(renderType, original.call(queues, renderType)) : null;
    }

    @Group(name = "chaoslumen$selectParticleQueue", min = 1)
    @WrapOperation(method = LOADER_RENDER, at = @At(value = "INVOKE", target = MAP_GET), require = 0, remap = false)
    private Object chaoslumen$selectLoaderParticleQueue(Map<?, ?> queues, Object renderType,
            Operation<Object> original) {
        return LumenParticles.shouldDrawQueue(renderType)
                ? LumenParticles.beginQueue(renderType, original.call(queues, renderType)) : null;
    }

//#if MC >= 1.21.1
    @WrapOperation(method = LOADER_RENDER, at = @At(value = "INVOKE",
            target = "Ljava/util/function/Predicate;test(Ljava/lang/Object;)Z"), require = 0, remap = false)
    private boolean chaoslumen$selectLoaderParticleType(Predicate<?> callersFilter, Object renderType,
            Operation<Boolean> original) {
        return LumenParticles.shouldDrawType(renderType, original.call(callersFilter, renderType));
    }
//#endif

    @Inject(method = VANILLA_RENDER, at = @At("TAIL"))
    private void chaoslumen$endParticleSelection(CallbackInfo ci) {
        LumenParticles.endRenderCall();
    }

    @Inject(method = LOADER_RENDER, at = @At("TAIL"), require = 0, remap = false)
    private void chaoslumen$endLoaderParticleSelection(CallbackInfo ci) {
        LumenParticles.endRenderCall();
    }
}
