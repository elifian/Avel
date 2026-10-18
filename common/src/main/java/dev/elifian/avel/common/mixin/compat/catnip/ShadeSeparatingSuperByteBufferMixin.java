//#file-if MC < 26.3
package dev.elifian.avel.common.mixin.compat.catnip;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.elifian.avel.common.world.AvelWorld;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockAndTintGetter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "net.createmod.catnip.render.ShadeSeparatingSuperByteBuffer", remap = false)
abstract class ShadeSeparatingSuperByteBufferMixin {
    private static final Direction[] AVEL$DIRECTIONS = Direction.values();

    @WrapOperation(method = "lambda$getLight$3", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/LevelRenderer;"
            + "getLightColor(Lnet/minecraft/world/level/BlockAndTintGetter;Lnet/minecraft/core/BlockPos;)I",
            remap = true), require = 0, remap = false)
    private static int avel$lightOutsideSolidBlocks(BlockAndTintGetter level, BlockPos pos,
            Operation<Integer> getLightColor) {
        if (!AvelWorld.isInstalled() || !level.getBlockState(pos).isSolidRender(level, pos)) {
            return getLightColor.call(level, pos);
        }
        int block = 0;
        int sky = 0;
        BlockPos.MutableBlockPos neighbour = new BlockPos.MutableBlockPos();
        for (Direction direction : AVEL$DIRECTIONS) {
            int light = LevelRenderer.getLightColor(level, neighbour.setWithOffset(pos, direction));
            block = Math.max(block, LightTexture.block(light));
            sky = Math.max(sky, LightTexture.sky(light));
        }
        return LightTexture.pack(block, sky);
    }
}
