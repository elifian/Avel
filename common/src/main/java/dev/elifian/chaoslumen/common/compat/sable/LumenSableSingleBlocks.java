package dev.elifian.chaoslumen.common.compat.sable;

//#if MC >= 1.21.1
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.elifian.chaoslib.common.api.render.ChaosRenderSpaces;
import dev.elifian.chaoslumen.common.api.chunk.LumenChunkTransform;
import dev.elifian.chaoslumen.common.api.chunk.LumenChunkTransforms;
import dev.elifian.chaoslumen.common.compat.chaoslib.LumenChaosLib;
import dev.elifian.chaoslumen.common.runtime.LumenRuntimeManager;
import dev.elifian.chaoslumen.common.runtime.chunk.LumenChunkTransformRegistry;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import org.joml.Matrix4d;
//#endif

public final class LumenSableSingleBlocks {
//#if MC >= 1.21.1
    private static final int INITIAL_BUFFER_BYTES = 4096;

    private static ByteBufferBuilder vertices;
    private static boolean isDrawing;

    private LumenSableSingleBlocks() {
    }

    public static boolean drawSeparately(Object renderData, BlockPos blockPos, RenderType layer,
            Consumer<VertexConsumer> tesselate) {
        LumenRuntimeManager runtime = LumenRuntimeManager.get();
        ClientLevel level = Minecraft.getInstance().level;
        if (isDrawing || blockPos == null || level == null || !runtime.isActive() || !LumenChaosLib.isPresent()) {
            return false;
        }
        float partialTick = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
        Matrix4d model = ChaosRenderSpaces.storageToWorld(level, blockPos.getX(), blockPos.getY(), blockPos.getZ(),
                partialTick);
        if (model == null) {
            return false;
        }
        if (vertices == null) {
            vertices = new ByteBufferBuilder(INITIAL_BUFFER_BYTES);
        }
        BufferBuilder builder = new BufferBuilder(vertices, VertexFormat.Mode.QUADS, DefaultVertexFormat.BLOCK);
        isDrawing = true;
        try {
            tesselate.accept(builder);
        } finally {
            isDrawing = false;
        }
        MeshData mesh = builder.build();
        if (mesh == null) {
            return true;
        }
        LumenChunkTransformRegistry transforms = runtime.chunkTransforms();
        LumenChunkTransform transform = LumenChunkTransform.alreadyMoved(model,
                transforms.previousModel(renderData, model));
        try (LumenChunkTransforms.Scope ignored = transforms.push(transform)) {
            layer.draw(mesh);
        }
        return true;
    }
//#endif
}
