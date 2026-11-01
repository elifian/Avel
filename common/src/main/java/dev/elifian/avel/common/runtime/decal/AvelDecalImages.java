package dev.elifian.avel.common.runtime.decal;

import com.mojang.blaze3d.platform.NativeImage;
import dev.elifian.avel.common.Avel;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
//#if MC >= 26.3
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpu;
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
//#endif

final class AvelDecalImages {
    static final int SIZE = 2048;
    private static final int TRANSPARENT = 0;

    private final Map<ResourceLocation, Placement> placements = new HashMap<>();
    private DynamicTexture texture;
    private int shelfX;
    private int shelfY;
    private int shelfHeight;
    private boolean isDirty;

    Placement placement(ResourceLocation location) {
        Placement placement = this.placements.get(location);
        if (placement == null) {
            placement = load(location);
            this.placements.put(location, placement);
        }
        return placement;
    }

    void uploadChanges() {
        if (this.isDirty) {
            this.texture.upload();
            this.isDirty = false;
        }
    }

    void clear() {
        this.placements.clear();
        this.shelfX = 0;
        this.shelfY = 0;
        this.shelfHeight = 0;
        if (this.texture != null) {
            this.texture.getPixels().fillRect(0, 0, SIZE, SIZE, TRANSPARENT);
            this.isDirty = true;
        }
    }

    void close() {
        if (this.texture != null) {
            //#if MC >= 26.3
            //$$ Minecraft.getInstance().getTextureManager().release(TEXTURE_LOCATION);
            //#else
            this.texture.close();
            //#endif
            this.texture = null;
        }
        this.placements.clear();
    }

    private Placement load(ResourceLocation location) {
        Optional<Resource> resource = Minecraft.getInstance().getResourceManager().getResource(location);
        if (resource.isEmpty()) {
            Avel.LOGGER.warn("Decal texture {} does not exist", location);
            return Placement.MISSING;
        }
        try (InputStream stream = resource.get().open(); NativeImage image = NativeImage.read(stream)) {
            return place(location, image);
        } catch (IOException exception) {
            Avel.LOGGER.warn("Failed to read decal texture {}", location, exception);
            return Placement.MISSING;
        }
    }

    private Placement place(ResourceLocation location, NativeImage image) {
        int width = image.getWidth();
        int height = image.getHeight();
        if (this.shelfX + width > SIZE) {
            this.shelfY += this.shelfHeight;
            this.shelfX = 0;
            this.shelfHeight = 0;
        }
        if (width > SIZE || this.shelfY + height > SIZE) {
            Avel.LOGGER.warn("Decal texture {} does not fit into the {}x{} decal texture", location, SIZE, SIZE);
            return Placement.MISSING;
        }
        if (this.texture == null) this.texture = createTexture();
        image.copyRect(this.texture.getPixels(), 0, 0, this.shelfX, this.shelfY, width, height, false, false);
        Placement placement = new Placement((float) this.shelfX / SIZE, (float) this.shelfY / SIZE, (float) width / SIZE, (float) height / SIZE);
        this.shelfX += width;
        this.shelfHeight = Math.max(this.shelfHeight, height);
        this.isDirty = true;
        return placement;
    }

    record Placement(float u, float v, float width, float height) {
        static final Placement MISSING = new Placement(0.0f, 0.0f, 0.0f, 0.0f);

        boolean isMissing() {
            return this.width == 0.0f;
        }
    }

    //#if MC >= 26.3
    //$$ private static final ResourceLocation TEXTURE_LOCATION = Avel.id("decal_images");
//$$
    //$$ ChaosGpuTexture gpuTexture() {
        //$$ return this.texture == null ? null : ChaosGpu.executor().minecraftTexture(TEXTURE_LOCATION);
    //$$ }
//$$
    //$$ private static DynamicTexture createTexture() {
        //$$ DynamicTexture texture = new DynamicTexture("avel decal images", SIZE, SIZE, true);
        //$$ Minecraft.getInstance().getTextureManager().register(TEXTURE_LOCATION, texture);
        //$$ return texture;
    //$$ }
    //#else
    private static final int NO_TEXTURE = 0;

    int textureId() {
        return this.texture == null ? NO_TEXTURE : this.texture.getId();
    }

    private static DynamicTexture createTexture() {
        return new DynamicTexture(SIZE, SIZE, true);
    }
    //#endif
}
