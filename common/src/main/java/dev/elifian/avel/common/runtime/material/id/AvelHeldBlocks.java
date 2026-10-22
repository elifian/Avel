package dev.elifian.avel.common.runtime.material.id;

//#if MC >= 1.21.1
import net.minecraft.core.component.DataComponents;
//#endif
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
//#if MC >= 1.21.1
import net.minecraft.world.item.component.BlockItemStateProperties;
//#endif
import net.minecraft.world.level.block.state.BlockState;

public final class AvelHeldBlocks {
    private AvelHeldBlocks() {
    }

    public static BlockState placedState(ItemStack stack) {
        if (!(stack.getItem() instanceof BlockItem blockItem)) return null;
        BlockState state = blockItem.getBlock().defaultBlockState();
        //#if MC >= 1.21.1
        BlockItemStateProperties properties = stack.get(DataComponents.BLOCK_STATE);
        if (properties != null) state = properties.apply(state);
        //#endif
        return state;
    }
}
