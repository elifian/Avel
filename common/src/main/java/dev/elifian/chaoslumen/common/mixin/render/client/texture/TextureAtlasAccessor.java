package dev.elifian.chaoslumen.common.mixin.render.client.texture;

import java.util.Map;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(TextureAtlas.class)
public interface TextureAtlasAccessor {
    @Accessor("texturesByName")
    Map<ResourceLocation, TextureAtlasSprite> chaoslumen$sprites();

    @Accessor("width")
    int chaoslumen$width();

    @Accessor("height")
    int chaoslumen$height();
}
