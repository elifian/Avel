package dev.elifian.chaoslumen.common.runtime.material;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.VertexBuffer;
import dev.elifian.chaoslumen.common.runtime.material.id.LumenDrawIds;
import dev.elifian.chaoslumen.common.runtime.material.id.LumenMaterialIds;
import dev.elifian.chaoslumen.common.world.LumenWorld;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.RenderType;
//#if MC >= 1.21.1
import com.mojang.blaze3d.vertex.MeshData;
//#else
//$$ import com.mojang.blaze3d.vertex.BufferBuilder;
//#endif

public final class LumenTranslucentEntityDraws {
    private static final List<HeldDraw> HELD_DRAWS = new ArrayList<>();
    private static int heldCount;
    private static boolean isCapturing;

    private LumenTranslucentEntityDraws() {
    }

    public static void beginCapture() {
        isCapturing = LumenWorld.isActive() && LumenWorld.separatesEntityDraws();
    }

//#if MC >= 1.21.1
    public static boolean hold(RenderType type, MeshData mesh) {
//#else
    //$$ public static boolean hold(RenderType type, BufferBuilder.RenderedBuffer mesh) {
//#endif
        if (!isCapturing || LumenWorld.runtime().isRenderingShadow()) {
            return false;
        }
        if (heldCount == HELD_DRAWS.size()) {
            HELD_DRAWS.add(new HeldDraw());
        }
        HeldDraw held = HELD_DRAWS.get(heldCount++);
        held.type = type;
        held.ids.copyFrom(LumenMaterialIds.batchIds());
        held.buffer.bind();
        held.buffer.upload(mesh);
        unbind();
        return true;
    }

    public static boolean endCapture() {
        isCapturing = false;
        return heldCount > 0;
    }

    public static void drawHeld() {
        for (int i = 0; i < heldCount; i++) {
            HeldDraw held = HELD_DRAWS.get(i);
            LumenMaterialIds.drawUnder(held.ids, held::draw);
            held.type = null;
        }
        heldCount = 0;
        unbind();
    }

    public static void beginFrame() {
        isCapturing = false;
        heldCount = 0;
        if (!LumenWorld.separatesEntityDraws() && !HELD_DRAWS.isEmpty()) {
            HELD_DRAWS.forEach(held -> held.buffer.close());
            HELD_DRAWS.clear();
        }
    }

    private static void unbind() {
        VertexBuffer.unbind();
        BufferUploader.invalidate();
    }

    private static final class HeldDraw {
        private final VertexBuffer buffer = new VertexBuffer(VertexBuffer.Usage.DYNAMIC);
        private final LumenDrawIds ids = new LumenDrawIds();
        private RenderType type;

        private void draw() {
            this.type.setupRenderState();
            this.buffer.bind();
            this.buffer.drawWithShader(RenderSystem.getModelViewMatrix(), RenderSystem.getProjectionMatrix(),
                    RenderSystem.getShader());
            this.type.clearRenderState();
        }
    }
}
