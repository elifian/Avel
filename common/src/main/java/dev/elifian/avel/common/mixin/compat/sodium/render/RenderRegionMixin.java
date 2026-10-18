package dev.elifian.avel.common.mixin.compat.sodium.render;

//#if MC >= 26.3
//$$ import com.mojang.renderpearl.api.buffers.GpuBuffer;
//$$ import dev.elifian.avel.common.compat.sodium.AvelSodiumRegion;
//$$ import dev.elifian.avel.common.compat.sodium.AvelSodiumTerrain;
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuVertexInput;
//#endif
import dev.elifian.avel.common.compat.sodium.shadow.AvelShadowRenderRegion;
//#if MC >= 1.21.1
import net.caffeinemc.mods.sodium.client.render.chunk.lists.ChunkRenderList;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
//#else
//$$ import me.jellysquid.mods.sodium.client.render.chunk.lists.ChunkRenderList;
//$$ import me.jellysquid.mods.sodium.client.render.chunk.region.RenderRegion;
//#endif
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
//#if MC >= 26.3
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//#endif

@Mixin(value = RenderRegion.class, remap = false)
//#if MC >= 26.3
//$$ abstract class RenderRegionMixin implements AvelShadowRenderRegion, AvelSodiumRegion {
//#else
abstract class RenderRegionMixin implements AvelShadowRenderRegion {
//#endif
    @Unique
    private ChunkRenderList avel$shadowRenderList;
//#if MC >= 26.3
//$$
    //$$ @Unique
    //$$ private GpuBuffer avel$inputGeometry;
//$$
    //$$ @Unique
    //$$ private ChaosGpuVertexInput avel$vertexInput;
//#endif

    @Override
    public ChunkRenderList avel$getShadowRenderList() {
        if (this.avel$shadowRenderList == null) {
            this.avel$shadowRenderList = new ChunkRenderList((RenderRegion) (Object) this);
        }
        return this.avel$shadowRenderList;
    }
//#if MC >= 26.3
//$$
    //$$ @Override
    //$$ public ChaosGpuVertexInput avel$vertexInput(GpuBuffer geometry) {
        //$$ if (geometry != this.avel$inputGeometry) {
            //$$ avel$closeVertexInput();
            //$$ this.avel$vertexInput = AvelSodiumTerrain.createVertexInput(geometry);
            //$$ this.avel$inputGeometry = geometry;
        //$$ }
        //$$ return this.avel$vertexInput;
    //$$ }
//$$
    //$$ @Inject(method = "delete", at = @At("HEAD"), remap = false)
    //$$ private void avel$closeVertexInputOnDelete(CallbackInfo ci) {
        //$$ avel$closeVertexInput();
    //$$ }
//$$
    //$$ @Unique
    //$$ private void avel$closeVertexInput() {
        //$$ if (this.avel$vertexInput != null) {
            //$$ this.avel$vertexInput.close();
            //$$ this.avel$vertexInput = null;
            //$$ this.avel$inputGeometry = null;
        //$$ }
    //$$ }
//#endif
}
