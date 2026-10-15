package dev.elifian.chaoslumen.common.mixin.render.client.geometry;

import dev.elifian.chaoslumen.common.runtime.material.id.LumenMaterialIds;
import dev.elifian.chaoslumen.common.world.render.LumenEntityBatching;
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
public abstract class BufferSourceMixin implements LumenEntityBatching.Batching {
//#if MC >= 1.21.1
    @Shadow
    @Final
    protected SequencedMap<RenderType, ByteBufferBuilder> fixedBuffers;
    @Unique
    private final Map<RenderType, ByteBufferBuilder> chaoslumen$batchBuffers = new HashMap<>();
//#else
    //$$ @Shadow
    //$$ @Final
    //$$ protected Map<RenderType, BufferBuilder> fixedBuffers;
    //$$ @Unique
    //$$ private final Map<RenderType, BufferBuilder> chaoslumen$batchBuffers = new HashMap<>();
//#endif
    @Unique
    private final List<RenderType> chaoslumen$batchedTypes = new ArrayList<>();

    @Shadow
    public abstract void endBatch(RenderType renderType);

    @Inject(method = "getBuffer", at = @At("HEAD"))
    private void chaoslumen$flushGeometryQueuedUnderOtherIds(RenderType renderType, CallbackInfoReturnable<?> cir) {
        LumenMaterialIds.emit((MultiBufferSource.BufferSource) (Object) this);
        LumenMaterialIds.beginBatch();
        if (LumenEntityBatching.isActive() && !this.fixedBuffers.containsKey(renderType)
                && (Object) this == Minecraft.getInstance().renderBuffers().bufferSource()) {
//#if MC >= 1.21.1
            this.fixedBuffers.put(renderType, this.chaoslumen$batchBuffers.computeIfAbsent(renderType,
                    type -> new ByteBufferBuilder(type.bufferSize())));
//#else
            //$$ this.fixedBuffers.put(renderType, this.chaoslumen$batchBuffers.computeIfAbsent(renderType,
                    //$$ type -> new BufferBuilder(type.bufferSize())));
//#endif
            this.chaoslumen$batchedTypes.add(renderType);
        }
    }

    @Inject(method = "getBuffer", at = @At("RETURN"))
    private void chaoslumen$endImplicitBatchDraw(RenderType renderType, CallbackInfoReturnable<?> cir) {
        LumenMaterialIds.endBatch();
    }

    @Inject(method = "endBatch(Lnet/minecraft/client/renderer/RenderType;)V", at = @At("HEAD"))
    private void chaoslumen$beginQueuedBatchDraw(RenderType renderType, CallbackInfo ci) {
        LumenMaterialIds.beginBatch();
    }

    @Inject(method = "endBatch(Lnet/minecraft/client/renderer/RenderType;)V", at = @At("RETURN"))
    private void chaoslumen$endQueuedBatchDraw(RenderType renderType, CallbackInfo ci) {
        LumenMaterialIds.endBatch();
    }

    @Override
    public void chaoslumen$flushBatchedTypes() {
        for (RenderType type : this.chaoslumen$batchedTypes) {
            endBatch(type);
            this.fixedBuffers.remove(type);
        }
        this.chaoslumen$batchedTypes.clear();
    }
}
