package dev.elifian.chaoslumen.common.runtime.view;

import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.server.packs.resources.ResourceManager;

final class LumenViewTexture extends AbstractTexture {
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
}
