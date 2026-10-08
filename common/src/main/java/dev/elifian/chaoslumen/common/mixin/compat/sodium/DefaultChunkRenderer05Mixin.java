//#if MC < 1.21.1
//$$ package dev.elifian.chaoslumen.common.mixin.compat.sodium;
//$$
//$$ import dev.elifian.chaoslumen.common.compat.sodium.vertex.LumenSodium05ChunkVertex;
//$$ import me.jellysquid.mods.sodium.client.gl.attribute.GlVertexAttributeBinding;
//$$ import me.jellysquid.mods.sodium.client.gl.device.RenderDevice;
//$$ import me.jellysquid.mods.sodium.client.render.chunk.DefaultChunkRenderer;
//$$ import me.jellysquid.mods.sodium.client.render.chunk.ShaderChunkRenderer;
//$$ import me.jellysquid.mods.sodium.client.render.chunk.vertex.format.ChunkVertexType;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.ModifyArg;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//$$
//$$ @Mixin(value = DefaultChunkRenderer.class, remap = false)
//$$ abstract class DefaultChunkRenderer05Mixin extends ShaderChunkRenderer {
    //$$ DefaultChunkRenderer05Mixin(RenderDevice device, ChunkVertexType vertexType) {
        //$$ super(device, vertexType);
    //$$ }
//$$
    //$$ @Inject(method = "getBindingsForType", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    //$$ private void chaosLumen$bindLumenAttributesOnEmbeddium(CallbackInfoReturnable<GlVertexAttributeBinding[]> cir) {
        //$$ if (this.vertexType == LumenSodium05ChunkVertex.INSTANCE) {
            //$$ cir.setReturnValue(LumenSodium05ChunkVertex.embeddiumAttributeBindings());
        //$$ }
    //$$ }
//$$
    //$$ @ModifyArg(method = "createRegionTessellation", at = @At(value = "INVOKE",
            //$$ target = "Lme/jellysquid/mods/sodium/client/gl/tessellation/TessellationBinding;forVertexBuffer(Lme/jellysquid/mods/sodium/client/gl/buffer/GlBuffer;[Lme/jellysquid/mods/sodium/client/gl/attribute/GlVertexAttributeBinding;)Lme/jellysquid/mods/sodium/client/gl/tessellation/TessellationBinding;"),
            //$$ index = 1, require = 0, remap = false)
    //$$ private GlVertexAttributeBinding[] chaosLumen$addTerrainAttributeBindings(GlVertexAttributeBinding[] sodiumBindings) {
        //$$ if (this.vertexType != LumenSodium05ChunkVertex.INSTANCE) {
            //$$ return sodiumBindings;
        //$$ }
        //$$ return LumenSodium05ChunkVertex.withTerrainAttributeBindings(sodiumBindings);
    //$$ }
//$$ }
//#endif
