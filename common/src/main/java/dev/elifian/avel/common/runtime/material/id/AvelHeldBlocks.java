package dev.elifian.avel.common.runtime.material.id;

import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
//#if MC >= 1.21.1
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.BlockItemStateProperties;
//#endif

public final class AvelHeldBlocks {
    private AvelHeldBlocks() {
    }

    public static BlockState placedState(ItemStack stack) {
        if (!(stack.getItem() instanceof BlockItem blockItem)) return null;
        BlockState state = blockItem.getBlock().defaultBlockState();
        return withItemProperties(stack, state);
    }

//#if MC >= 1.21.1
    private static BlockState withItemProperties(ItemStack stack, BlockState state) {
        BlockItemStateProperties properties = stack.get(DataComponents.BLOCK_STATE);
        return properties == null ? state : properties.apply(state);
    }
//#else
    //$$ private static BlockState withItemProperties(ItemStack stack, BlockState state) {
        //$$ return state;
    //$$ }
//#endif
}
