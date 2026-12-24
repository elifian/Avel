//#file-if MC >= 1.21.1 && MC < 26.3
package dev.elifian.avel.common.runtime.shadow;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;

public final class AvelSableShadowCasters {
    private static final List<RenderType> OPAQUE_LAYERS = List.of(RenderType.solid(), RenderType.cutoutMipped(), RenderType.cutout());
    private static final List<RenderType> TRANSLUCENT_LAYERS = List.of(RenderType.translucent());

    private static AvelSableDispatcher dispatcher;
    private static Iterable<?> subLevels;
    private static boolean drawsStaticCasters;

    private AvelSableShadowCasters() {
    }

    public static boolean recordDraw(AvelSableDispatcher source, Iterable<?> drawnSubLevels) {
        dispatcher = source;
        subLevels = drawnSubLevels;
        return drawsStaticCasters;
    }

    public static void beginStaticCasters() {
        drawsStaticCasters = true;
    }

    public static void endStaticCasters() {
        drawsStaticCasters = false;
    }

    public static boolean hasSubLevels() {
        return dispatcher != null && subLevels.iterator().hasNext();
    }

    public static void drawShadowCasters(boolean isTranslucentPass, Matrix4fc modelView, Matrix4fc projection, Vec3 camera) {
        Minecraft minecraft = Minecraft.getInstance();
        Matrix4f view = new Matrix4f(modelView);
        Matrix4f viewProjection = new Matrix4f(projection);
        float partialTick = minecraft.getTimer().getGameTimeDeltaPartialTick(false);
        for (RenderType layer : isTranslucentPass ? TRANSLUCENT_LAYERS : OPAQUE_LAYERS) {
            layer.setupRenderState();
            ShaderInstance shader = RenderSystem.getShader();
            shader.setDefaultUniforms(VertexFormat.Mode.QUADS, view, viewProjection, minecraft.getWindow());
            shader.apply();
            dispatcher.avel$renderSectionLayer(subLevels, layer, shader, camera.x, camera.y, camera.z, view, viewProjection, partialTick);
            shader.clear();
            layer.clearRenderState();
        }
    }
}
