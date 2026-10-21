//#file-if MC >= 26.3
package dev.elifian.avel.common.mixin.entity.client;

import dev.elifian.avel.common.runtime.material.id.AvelDrawIds;
import dev.elifian.avel.common.runtime.material.id.AvelSubmitIds;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(BlockEntityRenderState.class)
abstract class BlockEntityRenderStateMixin implements AvelSubmitIds.Carrier {
    @Unique
    private final AvelDrawIds avel$drawIds = new AvelDrawIds();

    @Override
    public AvelDrawIds avel$drawIds() {
        return this.avel$drawIds;
    }
}
