package dev.elifian.avel.common.compat.sable;

//#if MC >= 1.21.1
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.elifian.chaoslib.common.api.render.ChaosRenderSpaces;
import dev.elifian.avel.common.api.chunk.AvelChunkTransform;
import dev.elifian.avel.common.api.chunk.AvelChunkTransforms;
import dev.elifian.avel.common.compat.chaoslib.AvelChaosLib;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.avel.common.runtime.chunk.AvelChunkTransformRegistry;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import org.joml.Matrix4d;
//#endif

public final class AvelSableSingleBlocks {
//#if MC >= 1.21.1
    private static final int INITIAL_BUFFER_BYTES = 4096;

    private static ByteBufferBuilder vertices;
    private static boolean isDrawing;

    private AvelSableSingleBlocks() {
    }

    public static boolean drawSeparately(Object renderData, BlockPos blockPos, RenderType layer,
            Consumer<VertexConsumer> tesselate) {
        AvelRuntimeManager runtime = AvelRuntimeManager.get();
        ClientLevel level = Minecraft.getInstance().level;
        if (isDrawing || blockPos == null || level == null || !runtime.isActive() || !AvelChaosLib.isPresent()) {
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
        AvelChunkTransformRegistry transforms = runtime.chunkTransforms();
        AvelChunkTransform transform = AvelChunkTransform.alreadyMoved(model,
                transforms.previousModel(renderData, model));
        try (AvelChunkTransforms.Scope ignored = transforms.push(transform)) {
            layer.draw(mesh);
        }
        return true;
    }
//#endif
}
