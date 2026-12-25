//#file-if MC >= 26.3
package dev.elifian.avel.common.mixin.compat.distanthorizons;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.blaze3d.systems.RenderSystem;
import com.seibel.distanthorizons.api.enums.rendering.EDhApiTerrainVertexFormat;
import dev.elifian.avel.common.compat.distanthorizons.AvelDhVertexBuffer;
import java.nio.ByteBuffer;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "com.seibel.distanthorizons.common.render.blaze.wrappers.buffer.BlazeVertexBufferWrapper", remap = false)
abstract class BlazeVertexBufferWrapperMixin implements AvelDhVertexBuffer {
    @Unique
    private static final int INDICES_PER_QUAD = 6;
    @Unique
    private static final int VERTICES_PER_QUAD = 4;

    @Shadow
    public int vertexCount;
    @Shadow
    public int indexCount;
    @Shadow
    public boolean uploaded;

    @Unique
    private @Nullable GpuBuffer avel$vertices;

    @Override
    public @Nullable GpuBuffer avel$vertices() {
        return this.avel$vertices;
    }

    /** The byte count tells the format apart, as in the OpenGL buffer of Distant Horizons: quad records take less than a full vertex. */
    @Inject(method = "uploadVertexBuffer", at = @At("HEAD"), cancellable = true, remap = false)
    private void avel$uploadVertices(ByteBuffer source, int vertexCount, CallbackInfo ci) {
        if (vertexCount == 0 || source.remaining() != vertexCount * EDhApiTerrainVertexFormat.POS_META_COLOR_MATERIAL_NORMAL_TEXTURE.bytesPerVertex) return;
        avel$closeVertices();
        this.avel$vertices = RenderSystem.getDevice().createBuffer(() -> "distantHorizons:LodVertexBuffer", GpuBuffer.USAGE_VERTEX, source);
        this.vertexCount = vertexCount;
        this.indexCount = vertexCount / VERTICES_PER_QUAD * INDICES_PER_QUAD;
        this.uploaded = true;
        ci.cancel();
    }

    @Inject(method = "close", at = @At("HEAD"), remap = false)
    private void avel$closeWithWrapper(CallbackInfo ci) {
        avel$closeVertices();
    }

    @Unique
    private void avel$closeVertices() {
        if (this.avel$vertices == null) return;
        this.avel$vertices.close();
        this.avel$vertices = null;
    }
}
