//#file-if MC < 26.3
package dev.elifian.avel.common.runtime.coreshader;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.api.shader.AvelCoreBlend;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;

public final class AvelCoreShaderRenderType extends RenderType {
    private static final int BUFFER_SIZE = 1536;
    private static final Map<ShaderKey, Optional<ShaderInstance>> SHADERS = new HashMap<>();

    private AvelCoreShaderRenderType(String name, VertexFormat format, boolean sortOnUpload, List<RenderStateShard> states) {
        super(name, format, VertexFormat.Mode.QUADS, BUFFER_SIZE, false, sortOnUpload, () -> states.forEach(RenderStateShard::setupRenderState), () -> states.forEach(RenderStateShard::clearRenderState));
    }

    public static RenderType create(ResourceLocation shader, VertexFormat format, Map<Integer, ResourceLocation> textures, AvelCoreBlend blend, boolean cull) {
        String name = "avsl_" + shader.getNamespace() + "_" + shader.getPath() + "_" + blend.name().toLowerCase(Locale.ROOT) + (cull ? "" : "_no_cull");
        Map<Integer, ResourceLocation> extraTextures = new HashMap<>(textures);
        ResourceLocation texture = extraTextures.remove(0);
        List<RenderStateShard> states = new ArrayList<>();
        states.add(texture == null ? NO_TEXTURE : new TextureStateShard(texture, false, false));
        states.add(new ShaderStateShard(() -> shader(shader, format)));
        if (!extraTextures.isEmpty()) states.add(new TexturingStateShard(name + "_textures", () -> extraTextures.forEach(RenderSystem::setShaderTexture), () -> {}));
        states.add(blend == AvelCoreBlend.TRANSLUCENT ? TRANSLUCENT_TRANSPARENCY : blend == AvelCoreBlend.ADDITIVE ? ADDITIVE_TRANSPARENCY : NO_TRANSPARENCY);
        states.add(LEQUAL_DEPTH_TEST);
        states.add(cull ? CULL : NO_CULL);
        states.add(LIGHTMAP);
        states.add(OVERLAY);
        states.add(blend == AvelCoreBlend.ADDITIVE ? COLOR_WRITE : COLOR_DEPTH_WRITE);
        return new AvelCoreShaderRenderType(name, format, blend == AvelCoreBlend.TRANSLUCENT, List.copyOf(states));
    }

    public static void reload() {
        for (Optional<ShaderInstance> shader : SHADERS.values()) shader.ifPresent(ShaderInstance::close);
        SHADERS.clear();
    }

    private static ShaderInstance shader(ResourceLocation id, VertexFormat format) {
        Optional<ShaderInstance> shader = SHADERS.computeIfAbsent(new ShaderKey(id, format), AvelCoreShaderRenderType::load);
        return shader.orElseGet(GameRenderer::getPositionColorShader);
    }

    private static Optional<ShaderInstance> load(ShaderKey key) {
        try {
            return Optional.of(new ShaderInstance(Minecraft.getInstance().getResourceManager(), key.id().toString(), key.format()));
        } catch (IOException | RuntimeException exception) {
            Avel.LOGGER.error("Core shader {} failed to load, drawing it with position_color", key.id(), exception);
            return Optional.empty();
        }
    }

    private record ShaderKey(ResourceLocation id, VertexFormat format) {
    }
}
