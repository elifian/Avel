//#file-if MC < 26.3
package dev.elifian.avel.common.runtime.material;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import dev.elifian.avel.common.runtime.host.AvelWorld;
import dev.elifian.avel.common.runtime.material.id.AvelDrawIds;
import dev.elifian.avel.common.runtime.material.id.AvelMaterialIds;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.model.ModelBakery;
//#if MC < 1.21.1
//$$ import com.mojang.blaze3d.vertex.BufferBuilder;
//$$ import com.mojang.blaze3d.vertex.DefaultVertexFormat;
//#endif
//#if MC >= 1.21.1
import com.mojang.blaze3d.vertex.MeshData;
//#endif

public final class AvelTranslucentEntityDraws {
    private static final int GHOST_ALPHA = 0x80;
    private static final List<HeldDraw> HELD_DRAWS = new ArrayList<>();
    private static int heldCount;
    private static boolean isCapturing;

    private AvelTranslucentEntityDraws() {
    }

    public static void beginCapture() {
        isCapturing = AvelWorld.isActive() && AvelWorld.separatesEntityDraws();
    }

//#if MC >= 1.21.1
    public static boolean hold(RenderType type, MeshData mesh) {
//#else
    //$$ public static boolean hold(RenderType type, BufferBuilder.RenderedBuffer mesh) {
//#endif
        // Crack layers sort on upload too, yet they multiply the opaque block under them in the destroy overlay phase.
        if (!isCapturing || AvelWorld.runtime().isRenderingShadow() || ModelBakery.DESTROY_TYPES.contains(type)) return false;
        if (heldCount == HELD_DRAWS.size()) HELD_DRAWS.add(new HeldDraw());
        HeldDraw held = HELD_DRAWS.get(heldCount++);
        held.type = type;
        held.order = isGhost(mesh) ? Order.AFTER_TRANSLUCENT_TERRAIN : Order.AFTER_DEFERRED;
        held.ids.copyFrom(AvelMaterialIds.batchIds());
        held.buffer.bind();
        held.buffer.upload(mesh);
        unbind();
        return true;
    }

    public static void endCapture() {
        isCapturing = false;
    }

    public static boolean holds(Order order) {
        for (int i = 0; i < heldCount; i++) {
            if (HELD_DRAWS.get(i).order == order) return true;
        }
        return false;
    }

    public static void drawHeld(Order order) {
        for (int i = 0; i < heldCount; i++) {
            HeldDraw held = HELD_DRAWS.get(i);
            if (held.order == order) AvelMaterialIds.drawUnder(held.ids, held::draw);
        }
        unbind();
    }

    public static void beginFrame() {
        isCapturing = false;
        for (int i = 0; i < heldCount; i++) HELD_DRAWS.get(i).type = null;
        heldCount = 0;
        if (!AvelWorld.separatesEntityDraws() && !HELD_DRAWS.isEmpty()) {
            HELD_DRAWS.forEach(held -> held.buffer.close());
            HELD_DRAWS.clear();
        }
    }

    private static boolean isBelowGhostAlpha(ByteBuffer vertices, int stride, int alphaOffset, int vertexCount) {
        for (int i = 0; i < vertexCount; i++) {
            if ((vertices.get(i * stride + alphaOffset) & 0xFF) >= GHOST_ALPHA) return false;
        }
        return vertexCount > 0;
    }

    private static void unbind() {
        VertexBuffer.unbind();
        BufferUploader.invalidate();
    }

    public enum Order {
        AFTER_DEFERRED, AFTER_TRANSLUCENT_TERRAIN
    }

    private static final class HeldDraw {
        private final VertexBuffer buffer = new VertexBuffer(VertexBuffer.Usage.DYNAMIC);
        private final AvelDrawIds ids = new AvelDrawIds();
        private RenderType type;
        private Order order;

        private void draw() {
            this.type.setupRenderState();
            this.buffer.bind();
            this.buffer.drawWithShader(RenderSystem.getModelViewMatrix(), RenderSystem.getProjectionMatrix(), RenderSystem.getShader());
            this.type.clearRenderState();
        }
    }

//#if MC >= 1.21.1
    private static boolean isGhost(MeshData mesh) {
        VertexFormat format = mesh.drawState().format();
        if (!format.contains(VertexFormatElement.COLOR)) return false;
        return isBelowGhostAlpha(mesh.vertexBuffer(), format.getVertexSize(), format.getOffset(VertexFormatElement.COLOR) + 3, mesh.drawState().vertexCount());
    }
//#else
    //$$ private static boolean isGhost(BufferBuilder.RenderedBuffer mesh) {
        //$$ VertexFormat format = mesh.drawState().format();
        //$$ int colorOffset = 0;
        //$$ for (VertexFormatElement element : format.getElements()) {
            //$$ if (element == DefaultVertexFormat.ELEMENT_COLOR) {
                //$$ return isBelowGhostAlpha(mesh.vertexBuffer(), format.getVertexSize(), colorOffset + 3, mesh.drawState().vertexCount());
            //$$ }
            //$$ colorOffset += element.getByteSize();
        //$$ }
        //$$ return false;
    //$$ }
//#endif
}
