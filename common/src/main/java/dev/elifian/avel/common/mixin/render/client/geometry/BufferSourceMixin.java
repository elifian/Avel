package dev.elifian.avel.common.mixin.render.client.geometry;

import dev.elifian.avel.common.runtime.material.id.AvelMaterialIds;
import dev.elifian.avel.common.world.render.AvelEntityBatching;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//#if MC >= 1.21.1
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import java.util.SequencedMap;
//#else
//$$ import com.mojang.blaze3d.vertex.BufferBuilder;
//#endif

@Mixin(MultiBufferSource.BufferSource.class)
public abstract class BufferSourceMixin implements AvelEntityBatching.Batching {
//#if MC >= 1.21.1
    @Shadow
    @Final
    protected SequencedMap<RenderType, ByteBufferBuilder> fixedBuffers;
    @Unique
    private final Map<RenderType, ByteBufferBuilder> avel$batchBuffers = new HashMap<>();
//#else
    //$$ @Shadow
    //$$ @Final
    //$$ protected Map<RenderType, BufferBuilder> fixedBuffers;
    //$$ @Unique
    //$$ private final Map<RenderType, BufferBuilder> avel$batchBuffers = new HashMap<>();
//#endif
    @Unique
    private final List<RenderType> avel$batchedTypes = new ArrayList<>();

    @Shadow
    public abstract void endBatch(RenderType renderType);

    @Inject(method = "getBuffer", at = @At("HEAD"))
    private void avel$flushGeometryQueuedUnderOtherIds(RenderType renderType, CallbackInfoReturnable<?> cir) {
        AvelMaterialIds.emit((MultiBufferSource.BufferSource) (Object) this);
        AvelMaterialIds.beginBatch();
        if (AvelEntityBatching.isActive() && !this.fixedBuffers.containsKey(renderType)
                && (Object) this == Minecraft.getInstance().renderBuffers().bufferSource()) {
//#if MC >= 1.21.1
            this.fixedBuffers.put(renderType, this.avel$batchBuffers.computeIfAbsent(renderType,
                    type -> new ByteBufferBuilder(type.bufferSize())));
//#else
            //$$ this.fixedBuffers.put(renderType, this.avel$batchBuffers.computeIfAbsent(renderType,
                    //$$ type -> new BufferBuilder(type.bufferSize())));
//#endif
            this.avel$batchedTypes.add(renderType);
        }
    }

    @Inject(method = "getBuffer", at = @At("RETURN"))
    private void avel$endImplicitBatchDraw(RenderType renderType, CallbackInfoReturnable<?> cir) {
        AvelMaterialIds.endBatch();
    }

    @Inject(method = "endBatch(Lnet/minecraft/client/renderer/RenderType;)V", at = @At("HEAD"))
    private void avel$beginQueuedBatchDraw(RenderType renderType, CallbackInfo ci) {
        AvelMaterialIds.beginBatch();
    }

    @Inject(method = "endBatch(Lnet/minecraft/client/renderer/RenderType;)V", at = @At("RETURN"))
    private void avel$endQueuedBatchDraw(RenderType renderType, CallbackInfo ci) {
        AvelMaterialIds.endBatch();
    }

    @Override
    public void avel$flushBatchedTypes() {
        for (RenderType type : this.avel$batchedTypes) {
            endBatch(type);
            this.fixedBuffers.remove(type);
        }
        this.avel$batchedTypes.clear();
    }
}
