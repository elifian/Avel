package dev.elifian.chaoslumen.common.mixin.render.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.elifian.chaoslumen.common.world.terrain.LumenVanillaBlockVertex;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
//#if MC >= 1.21.1
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.chunk.SectionCompiler;
//#endif

//#if MC >= 1.21.1
@Mixin(SectionCompiler.class)
//#else
//$$ @Mixin(targets = "net.minecraft.client.renderer.chunk.ChunkRenderDispatcher$RenderChunk$RebuildTask")
//#endif
abstract class SectionCompilerMixin {
    private static final String RENDER_LIQUID = "Lnet/minecraft/client/renderer/block/BlockRenderDispatcher;"
            + "renderLiquid(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/BlockAndTintGetter;"
            + "Lcom/mojang/blaze3d/vertex/VertexConsumer;Lnet/minecraft/world/level/block/state/BlockState;"
            + "Lnet/minecraft/world/level/material/FluidState;)V";
    private static final String RENDER_BATCHED_PREFIX = "Lnet/minecraft/client/renderer/block/BlockRenderDispatcher;"
            + "renderBatched(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;"
            + "Lnet/minecraft/world/level/BlockAndTintGetter;Lcom/mojang/blaze3d/vertex/PoseStack;"
            + "Lcom/mojang/blaze3d/vertex/VertexConsumer;ZLnet/minecraft/util/RandomSource;";
    private static final String VANILLA_RENDER_BATCHED = RENDER_BATCHED_PREFIX + ")V";
//#if MC >= 1.21.1
    private static final String LOADER_RENDER_BATCHED = RENDER_BATCHED_PREFIX
            + "Lnet/neoforged/neoforge/client/model/data/ModelData;Lnet/minecraft/client/renderer/RenderType;)V";
    private static final String NEW_BUFFER_BUILDER = "Lcom/mojang/blaze3d/vertex/BufferBuilder;<init>("
            + "Lcom/mojang/blaze3d/vertex/ByteBufferBuilder;Lcom/mojang/blaze3d/vertex/VertexFormat$Mode;"
            + "Lcom/mojang/blaze3d/vertex/VertexFormat;)V";
//#else
    //$$ private static final String LOADER_RENDER_BATCHED = RENDER_BATCHED_PREFIX
            //$$ + "Lnet/minecraftforge/client/model/data/ModelData;Lnet/minecraft/client/renderer/RenderType;)V";
//#endif

    @ModifyArg(method = "compile", at = @At(value = "INVOKE", target = RENDER_LIQUID), index = 3, require = 0)
    private BlockState chaosLumen$beginFluidContext(BlockPos pos, BlockAndTintGetter level, VertexConsumer consumer,
            BlockState state, FluidState fluid) {
        LumenVanillaBlockVertex.beginFluidContext(state, fluid, pos);
        return state;
    }

    @ModifyArg(method = "compile", at = @At(value = "INVOKE", target = VANILLA_RENDER_BATCHED), index = 0,
            require = 0)
    private BlockState chaosLumen$recordBlockState(BlockState state) {
        LumenVanillaBlockVertex.recordBlockState(state);
        return state;
    }

    @ModifyArg(method = "compile", at = @At(value = "INVOKE", target = VANILLA_RENDER_BATCHED), index = 1,
            require = 0)
    private BlockPos chaosLumen$recordBlockPos(BlockPos pos) {
        LumenVanillaBlockVertex.recordBlockPos(pos);
        return pos;
    }

    @ModifyArg(method = "compile", at = @At(value = "INVOKE", remap = false, target = LOADER_RENDER_BATCHED),
            index = 0, require = 0)
    private BlockState chaosLumen$recordLoaderBlockState(BlockState state) {
        return chaosLumen$recordBlockState(state);
    }

    @ModifyArg(method = "compile", at = @At(value = "INVOKE", remap = false, target = LOADER_RENDER_BATCHED),
            index = 1, require = 0)
    private BlockPos chaosLumen$recordLoaderBlockPos(BlockPos pos) {
        return chaosLumen$recordBlockPos(pos);
    }

//#if MC >= 1.21.1
    @ModifyArg(method = "getOrBeginLayer", at = @At(value = "INVOKE", target = NEW_BUFFER_BUILDER), index = 2,
            require = 0)
    private VertexFormat chaosLumen$pickTerrainLayerFormat(VertexFormat format) {
        return LumenVanillaBlockVertex.terrainFormat(format);
    }
//#endif
}
