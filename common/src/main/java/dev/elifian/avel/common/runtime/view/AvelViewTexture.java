package dev.elifian.avel.common.runtime.view;


import net.minecraft.client.renderer.texture.AbstractTexture;
//#if MC >= 26.3
//$$ import com.mojang.blaze3d.systems.RenderSystem;
//$$ import com.mojang.renderpearl.api.textures.AddressMode;
//$$ import com.mojang.renderpearl.api.textures.FilterMode;
//$$ import com.mojang.renderpearl.api.textures.GpuTextureView;
//#endif
//#if MC < 26.3
import net.minecraft.server.packs.resources.ResourceManager;
//#endif

final class AvelViewTexture extends AbstractTexture {
    //#if MC >= 26.3
    //$$ AvelViewTexture() {
        //$$ this.sampler = RenderSystem.getSamplerCache().getSampler(AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE, FilterMode.LINEAR, FilterMode.LINEAR, false);
    //$$ }
//$$
    //$$ void show(GpuTextureView view) {
        //$$ this.texture = view.texture();
        //$$ this.textureView = view;
    //$$ }
//$$
    //$$ @Override
    //$$ protected void releaseTextures() {
        //$$ this.texture = null;
        //$$ this.textureView = null;
    //$$ }
    //#else
    private static final int NO_TEXTURE = -1;

    void show(int textureId) {
        this.id = textureId;
    }

    @Override
    public void load(ResourceManager resourceManager) {
    }

    @Override
    public void releaseId() {
        this.id = NO_TEXTURE;
    }
    //#endif
}
